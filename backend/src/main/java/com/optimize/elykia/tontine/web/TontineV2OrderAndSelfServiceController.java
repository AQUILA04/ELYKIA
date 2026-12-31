package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.BulkCountResult;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import com.optimize.elykia.tontine.application.*;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.web.dto.CreateDeliveryDto;
import com.optimize.elykia.tontine.web.dto.TontineDeliveryDto;
import com.optimize.elykia.tontine.web.dto.ValidateTontineDeliveriesDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * API v2 du module Tontine : pipeline des commandes ({@code ORDER_AWAITING -> VALIDATED -> READY}),
 * remises transactionnelles au client par le commercial ({@code /handovers}), et libre-service
 * espace client ({@code /self-service/statement}, {@code /self-service/membership-requests}).
 */
@RestController
@RequestMapping("/api/v2/tontine")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Tontine v2 — Commandes, remises et espace client")
@CrossOrigin
public class TontineV2OrderAndSelfServiceController {

    private static final SortWhitelist ORDER_SORT = SortWhitelist.of("id", "requestDate", "plannedDeliveryDate", "totalAmount");
    private static final SortWhitelist MEMBERSHIP_SORT = SortWhitelist.of("requestedAt", "status", "id");

    private final TontineDeliveryRepository deliveryRepository;
    private final TontineDeliveryService deliveryService;
    private final TontineSyncRejectionService syncRejectionService;
    private final TontineMembershipRequestService membershipRequestService;
    private final TontineMembershipFeeService membershipFeeService;
    private final UserService userService;
    private final org.springframework.beans.factory.ObjectProvider<com.optimize.elykia.tontine.api.TontineSelfServiceClientPort> selfServiceClientPort;

    @GetMapping("/orders")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_ORDER_CREATE + "', '" + UserPermissionConstant.TONTINE_ORDER_VALIDATE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Pipeline paginé des commandes tontine (ORDER_AWAITING -> VALIDATED -> READY -> DELIVERED)")
    public ResponseEntity<PageResponse<OrderRowView>> listOrders(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) TontineMemberDeliveryStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedDate,
            @RequestParam(defaultValue = "false") boolean plannedMissing,
            @RequestParam(required = false) String search,
            Pageable pageable) {
        Pageable safe = ORDER_SORT.apply(pageable);
        List<OrderRowView> filtered = loadOrders(sessionId, commercial, status, plannedDate, plannedMissing, search);
        int start = (int) safe.getOffset();
        int end = Math.min(start + safe.getPageSize(), filtered.size());
        List<OrderRowView> slice = start >= filtered.size() ? List.of() : filtered.subList(start, end);
        return ResponseEntity.ok(PageResponse.of(new PageImpl<>(slice, safe, filtered.size())));
    }

    @GetMapping("/orders/summary")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_ORDER_VALIDATE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Totaux du pipeline des commandes")
    public ResponseEntity<OrdersSummaryView> ordersSummary(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) String commercial) {
        List<OrderRowView> all = loadOrders(sessionId, commercial, null, null, false, null);
        long awaiting = 0, validated = 0, ready = 0, delivered = 0;
        BigDecimal totalAmount = TontineMoney.ZERO;
        BigDecimal totalReliquat = TontineMoney.ZERO;
        for (OrderRowView o : all) {
            totalAmount = TontineMoney.add(totalAmount, o.totalAmount());
            totalReliquat = TontineMoney.add(totalReliquat, o.remainingBalance());
            switch (o.status()) {
                case "ORDER_AWAITING", "PENDING" -> awaiting++;
                case "VALIDATED" -> validated++;
                case "READY" -> ready++;
                case "DELIVERED" -> delivered++;
                default -> {}
            }
        }
        return ResponseEntity.ok(new OrdersSummaryView(all.size(), awaiting, validated, ready, delivered, totalAmount, totalReliquat));
    }

    @PostMapping("/orders")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_ORDER_CREATE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Saisir une commande tontine (journalise tout rejet 400/409)")
    public ResponseEntity<TontineDeliveryDto> createOrder(@RequestBody @Valid CreateDeliveryDto dto) {
        try {
            TontineDeliveryDto created = deliveryService.createDelivery(dto);
            if (StringUtils.hasText(dto.getReference())) {
                syncRejectionService.markResolved(dto.getReference(), TontineSyncItemType.ORDER, created.getId());
            }
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (TontineDeliveryDuplicateException dup) {
            recordOrderRejection(dto, HttpStatus.CONFLICT.value(), dup.getReason().name(), dup.getMessage());
            throw dup;
        } catch (CustomValidationException ex) {
            recordOrderRejection(dto, HttpStatus.BAD_REQUEST.value(), "VALIDATION_ERROR", ex.getMessage());
            throw ex;
        }
    }

    @PostMapping("/orders/validate-batch")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_ORDER_VALIDATE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Valider un lot de commandes en attente")
    public ResponseEntity<BulkCountResult> validateBatch(@RequestBody @Valid ValidateTontineDeliveriesDto dto) {
        return ResponseEntity.ok(new BulkCountResult(deliveryService.validateSelected(dto.getDeliveryIds())));
    }

    @PostMapping("/orders/{id}/ready")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.STOREKEEPER_MANAGER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Marquer une commande validée comme prête (préparée par le magasinier pour remise au commercial)")
    public ResponseEntity<TontineDeliveryDto> markOrderReady(
            @PathVariable Long id,
            @RequestBody(required = false) MarkReadyRequest body) {
        return ResponseEntity.ok(deliveryService.markReady(id, body != null ? body.stockRequestId() : null));
    }

    @GetMapping("/handovers")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_DELIVER + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Calendrier et liste paginée des remises tontine")
    public ResponseEntity<PageResponse<OrderRowView>> listHandovers(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate plannedDate,
            @RequestParam(required = false) TontineMemberDeliveryStatus status,
            Pageable pageable) {
        Pageable safe = ORDER_SORT.apply(pageable);
        List<OrderRowView> all = loadOrders(sessionId, commercial, status, plannedDate, false, null).stream()
                .filter(o -> status != null || List.of("VALIDATED", "READY", "DELIVERED").contains(o.status()))
                .toList();
        int start = (int) safe.getOffset();
        int end = Math.min(start + safe.getPageSize(), all.size());
        List<OrderRowView> slice = start >= all.size() ? List.of() : all.subList(start, end);
        return ResponseEntity.ok(PageResponse.of(new PageImpl<>(slice, safe, all.size())));
    }

    @PostMapping("/handovers/{deliveryId}/deliver")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_DELIVER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Remettre la marchandise au client (commercial uniquement, transaction unique stock continu + vente + reliquat)")
    public ResponseEntity<TontineDeliveryDto> deliverToClient(@PathVariable Long deliveryId) {
        try {
            return ResponseEntity.ok(deliveryService.deliverDelivery(deliveryId));
        } catch (TontineDeliveryDuplicateException dup) {
            User current = userService.getCurrentUser();
            syncRejectionService.recordRejection(
                    AgencyContext.getCurrentAgencyId(),
                    current != null ? current.getUsername() : "inconnu",
                    TontineSyncItemType.DELIVERY,
                    "DEL-" + deliveryId,
                    null,
                    null,
                    HttpStatus.CONFLICT.value(),
                    dup.getReason().name(),
                    dup.getMessage(),
                    "deliveryId=" + deliveryId);
            throw dup;
        } catch (CustomValidationException ex) {
            User current = userService.getCurrentUser();
            syncRejectionService.recordRejection(
                    AgencyContext.getCurrentAgencyId(),
                    current != null ? current.getUsername() : "inconnu",
                    TontineSyncItemType.DELIVERY,
                    "DEL-" + deliveryId,
                    null,
                    null,
                    HttpStatus.BAD_REQUEST.value(),
                    "HANDOVER_ERROR",
                    ex.getMessage(),
                    "deliveryId=" + deliveryId);
            throw ex;
        }
    }

    // --- Lot 10 (§5.11) : Espace client — relevé et libre-service d'enregistrement ---

    @GetMapping("/self-service/statement")
    @PreAuthorize("hasAnyAuthority('ROLE_CLIENT', '" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Relevé complet tontine d'un client (collectes deux dates, part société, solde, plafond, commande)")
    public ResponseEntity<TontineMembershipRequestService.ClientTontineStatement> clientStatement(
            @RequestParam(required = false) Long clientId,
            @RequestParam(required = false) Long sessionId) {
        return ResponseEntity.ok(membershipRequestService.getClientStatement(resolveSelfServiceClientId(clientId), sessionId));
    }

    @PostMapping("/self-service/membership-requests")
    @PreAuthorize("hasAnyAuthority('ROLE_CLIENT', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Demander son adhésion en libre-service à une session tontine ouverte")
    public ResponseEntity<TontineMembershipRequest> submitMembershipRequest(
            @RequestBody @Valid SubmitMembershipRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(membershipRequestService.submit(
                resolveSelfServiceClientId(body.clientId()), body.sessionId(), body.frequency(),
                body.proposedAmount(), body.notes(), body.tontinePackId(), null, body.packChoices()));
    }

    @GetMapping("/membership-requests")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Lister les demandes d'adhésion issues de l'espace client")
    public ResponseEntity<PageResponse<TontineMembershipRequestService.MembershipRequestView>> listMembershipRequests(
            @RequestParam(required = false) TontineRequestStatus status,
            @RequestParam(required = false) Long sessionId,
            Pageable pageable) {
        Pageable safe = MEMBERSHIP_SORT.apply(pageable);
        return ResponseEntity.ok(PageResponse.of(membershipRequestService.searchViews(null, status, sessionId, safe)));
    }

    @PostMapping("/membership-requests/{id}/decision")
    @PreAuthorize("hasAnyAuthority('ROLE_TONTINE_MEMBERSHIP_VALIDATE', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Valider (en attribuant le commercial initiateur) ou refuser une demande d'adhésion")
    public ResponseEntity<TontineMembershipRequest> decideMembershipRequest(
            @PathVariable Long id,
            @RequestBody @Valid MembershipDecisionRequest body) {
        return ResponseEntity.ok(membershipRequestService.decide(
                id, body.approve(), body.assignedCommercialUsername(), body.decisionNote()));
    }

    @PostMapping("/membership-fee-payments/{id}/settle")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Régulariser un droit d'entrée reçu après refus ou expiration")
    public ResponseEntity<com.optimize.elykia.tontine.domain.TontineMembershipFeePayment> settleMembershipFee(
            @PathVariable Long id,
            @RequestBody MembershipFeeSettleRequest body) {
        var user = userService.getCurrentUser();
        return ResponseEntity.ok(membershipFeeService.settleRefund(
                id,
                body != null && body.refunded(),
                body != null ? body.note() : null,
                user != null ? user.getUsername() : "system"));
    }

    public record MembershipFeeSettleRequest(boolean refunded, String note) {}

    /**
     * Un client final n'agit que pour lui-même : l'identifiant vient de sa session, jamais de la requête.
     * Le personnel (consultation / édition tontine, administrateur) peut viser un client explicite.
     */
    private Long resolveSelfServiceClientId(Long requestedClientId) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        boolean staff = auth != null && auth.getAuthorities().stream()
                .map(org.springframework.security.core.GrantedAuthority::getAuthority)
                .anyMatch(a -> UserPermissionConstant.CONSULT_TONTINE.equals(a)
                        || UserPermissionConstant.EDIT_TONTINE.equals(a)
                        || UserPermissionConstant.ADMIN.equals(a));
        if (staff) {
            if (requestedClientId == null) {
                throw new com.optimize.common.entities.exception.CustomValidationException("Indiquez le client.");
            }
            return requestedClientId;
        }
        com.optimize.elykia.tontine.api.TontineSelfServiceClientPort port = selfServiceClientPort.getIfAvailable();
        if (port == null) {
            throw new org.springframework.security.access.AccessDeniedException("Espace client indisponible.");
        }
        Long ownClientId = port.currentClientId();
        if (requestedClientId != null && !requestedClientId.equals(ownClientId)) {
            throw new org.springframework.security.access.AccessDeniedException("Accès non autorisé à ce client.");
        }
        return ownClientId;
    }

    private void recordOrderRejection(CreateDeliveryDto dto, int status, String code, String message) {
        User current = userService.getCurrentUser();
        syncRejectionService.recordRejection(
                AgencyContext.getCurrentAgencyId(),
                current != null ? current.getUsername() : "inconnu",
                TontineSyncItemType.ORDER,
                dto.getReference(),
                dto.getTontineMemberId(),
                null,
                status,
                code,
                message,
                "member=" + dto.getTontineMemberId());
    }

    private List<OrderRowView> loadOrders(
            Long sessionId, String commercial, TontineMemberDeliveryStatus status,
            LocalDate plannedDate, boolean plannedMissing, String search) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        String commercialNorm = StringUtils.hasText(commercial) ? commercial.trim().toLowerCase(Locale.ROOT) : null;
        String searchNorm = StringUtils.hasText(search) ? search.trim().toLowerCase(Locale.ROOT) : null;

        List<OrderRowView> result = new ArrayList<>();
        for (TontineDelivery d : deliveryRepository.findAll()) {
            if (!State.ENABLED.equals(d.getState())) {
                continue;
            }
            TontineMember m = d.getTontineMember();
            TontineSession s = m != null ? m.getTontineSession() : null;
            if (agencyId != null && s != null && s.getAgencyId() != null && !agencyId.equals(s.getAgencyId())) {
                continue;
            }
            if (sessionId != null && (s == null || !sessionId.equals(s.getId()))) {
                continue;
            }
            if (status != null && (m == null || m.getDeliveryStatus() != status)) {
                continue;
            }
            if (d.getOrderStatus() == com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus.CANCELLED) {
                continue;
            }
            if (plannedMissing && d.getPlannedDeliveryDate() != null) {
                continue;
            }
            if (!plannedMissing && plannedDate != null && !plannedDate.equals(d.getPlannedDeliveryDate())) {
                continue;
            }
            if (commercialNorm != null && (d.getCommercialUsername() == null
                    || !d.getCommercialUsername().toLowerCase(Locale.ROOT).equals(commercialNorm))) {
                continue;
            }
            String clientName = m != null && m.getClient() != null ? m.getClient().getFullName() : "—";
            if (searchNorm != null
                    && !clientName.toLowerCase(Locale.ROOT).contains(searchNorm)
                    && (d.getReference() == null || !d.getReference().toLowerCase(Locale.ROOT).contains(searchNorm))
                    && (d.getAuthenticityCode() == null || !d.getAuthenticityCode().toLowerCase(Locale.ROOT).contains(searchNorm))) {
                continue;
            }
            TontineOrderBalance balance = TontineOrderBalance.of(d);
            result.add(new OrderRowView(
                    d.getId(),
                    m != null ? m.getId() : null,
                    s != null ? s.getId() : null,
                    s != null ? s.getName() : null,
                    clientName,
                    d.getCommercialUsername(),
                    d.getReference(),
                    d.getAuthenticityCode(),
                    m != null && m.getDeliveryStatus() != null ? m.getDeliveryStatus().name() : "ORDER_AWAITING",
                    TontineMoney.of(d.getTotalAmount()),
                    balance.netContributionExact(),
                    balance.amountDueExact(),
                    balance.refundableBalanceExact(),
                    TontineMoney.of(d.getRemainingBalance()),
                    d.getRequestDate(),
                    d.getPlannedDeliveryDate(),
                    d.getReadyAt(),
                    d.getReadyBy(),
                    d.getDeliveryDate(),
                    d.getStockRequestId(),
                    d.getItems() != null ? d.getItems().size() : 0,
                    m != null ? m.getPackNames() : null));
        }
        result.sort(Comparator.comparing(OrderRowView::id).reversed());
        return result;
    }

    public record MarkReadyRequest(Long stockRequestId) {}
    public record SubmitMembershipRequest(
            Long clientId,
            @NotNull Long sessionId,
            TontineMemberFrequency frequency,
            @NotNull BigDecimal proposedAmount,
            String notes,
            Long tontinePackId,
            java.util.List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.PackChoiceRequest> packChoices) {}
    public record MembershipDecisionRequest(
            boolean approve,
            String assignedCommercialUsername,
            String decisionNote) {}

    public record OrderRowView(
            Long id,
            Long memberId,
            Long sessionId,
            String sessionName,
            String clientName,
            String commercialUsername,
            String reference,
            String authenticityCode,
            String status,
            BigDecimal totalAmount,
            BigDecimal netContribution,
            BigDecimal amountDue,
            BigDecimal refundableBalance,
            BigDecimal remainingBalance,
            LocalDateTime requestDate,
            LocalDate plannedDeliveryDate,
            LocalDateTime readyAt,
            String readyBy,
            LocalDateTime deliveryDate,
            Long stockRequestId,
            int itemCount,
            String packName) {}

    public record OrdersSummaryView(
            long totalCount,
            long awaitingValidationCount,
            long validatedCount,
            long readyCount,
            long deliveredCount,
            BigDecimal totalAmount,
            BigDecimal totalReliquat) {}
}
