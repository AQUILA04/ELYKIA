package com.optimize.elykia.tontine.web;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import com.optimize.elykia.tontine.application.*;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.web.dto.AdjustTontineSocietyShareDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionRespDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

/**
 * API v2 du module Tontine : membres paginés + summary + dormants, solde sans livraison,
 * validation de part société, collectes deux dates, reçu PDF, demandes d'annulation (COM -> ADM)
 * et journal en lecture seule des synchronisations rejetées.
 */
@RestController
@RequestMapping("/api/v2/tontine")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Tontine v2 — Membres, collectes, part société et rejets")
@CrossOrigin
public class TontineV2MemberAndCollectionController {

    private static final SortWhitelist MEMBER_SORT = SortWhitelist.of("id", "registrationDate", "totalContribution", "availableContribution", "deliveryStatus");
    private static final SortWhitelist COLLECTION_SORT = SortWhitelist.of("id", "collectionDate", "cotisationDate", "receivedOn", "amount");
    private static final SortWhitelist CANCEL_SORT = SortWhitelist.of("requestedAt", "status", "amount", "id");
    private static final SortWhitelist REJECTION_SORT = SortWhitelist.of("rejectedAt", "httpStatus", "itemType", "id");

    private final TontineMemberRepository memberRepository;
    private final TontineCollectionRepository collectionRepository;
    private final TontineService tontineService;
    private final TontineMemberSettlementService settlementService;
    private final TontineSocietyShareAdjustmentService societyShareAdjustmentService;
    private final TontineCollectionCancelRequestService cancelRequestService;
    private final TontineCollectionReceiptPdfService collectionReceiptPdfService;
    private final TontineSyncRejectionService syncRejectionService;
    private final TontineSettings settings;
    private final UserService userService;
    private final Clock clock;

    @GetMapping("/members")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Liste paginée des membres tontine filtrable par session, commercial, état, dormants et recherche")
    public ResponseEntity<PageResponse<MemberRowView>> listMembers(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) TontineMemberDeliveryStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean dormant,
            @RequestParam(required = false) Boolean carnetVerified,
            @RequestParam(required = false) String search,
            Pageable pageable) {
        Pageable safe = MEMBER_SORT.apply(pageable);
        List<MemberRowView> filtered = loadFilteredMembers(null, sessionId, commercial, status, dormant, carnetVerified, search);
        int start = (int) safe.getOffset();
        int end = Math.min(start + safe.getPageSize(), filtered.size());
        List<MemberRowView> slice = start >= filtered.size() ? List.of() : filtered.subList(start, end);
        Page<MemberRowView> page = new PageImpl<>(slice, safe, filtered.size());
        return ResponseEntity.ok(PageResponse.of(page));
    }

    @GetMapping("/members/{id}")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Un membre tontine de l'agence courante")
    public ResponseEntity<MemberRowView> getMember(@PathVariable Long id) {
        return loadFilteredMembers(id, null, null, null, false, null, null).stream()
                .findFirst()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/members/summary")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Totaux des membres pour les filtres courants")
    public ResponseEntity<MembersSummaryView> membersSummary(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) TontineMemberDeliveryStatus status,
            @RequestParam(required = false, defaultValue = "false") boolean dormant,
            @RequestParam(required = false) Boolean carnetVerified,
            @RequestParam(required = false) String search) {
        List<MemberRowView> rows = loadFilteredMembers(null, sessionId, commercial, status, dormant, carnetVerified, search);
        BigDecimal totalGross = TontineMoney.ZERO;
        BigDecimal totalShare = TontineMoney.ZERO;
        BigDecimal totalAvailable = TontineMoney.ZERO;
        long dormantCount = 0;
        long carnetCount = 0;
        for (MemberRowView r : rows) {
            totalGross = TontineMoney.add(totalGross, r.totalContribution());
            totalShare = TontineMoney.add(totalShare, r.societyShare());
            totalAvailable = TontineMoney.add(totalAvailable, r.availableContribution());
            if (r.dormant()) dormantCount++;
            if (r.carnetVerified()) carnetCount++;
        }
        return ResponseEntity.ok(new MembersSummaryView(
                rows.size(), totalGross, totalShare, totalAvailable, dormantCount, carnetCount));
    }

    @PostMapping("/members/{id}/settle-without-delivery")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SETTLE_MEMBER + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Solder un membre sans livraison (part société retenue, solde net crédité au compte client, motif obligatoire)")
    public ResponseEntity<TontineMemberSettlement> settleWithoutDelivery(
            @PathVariable Long id,
            @RequestBody @Valid SettleMemberRequest body) {
        return ResponseEntity.ok(settlementService.settleWithoutDelivery(id, body.reason()));
    }

    @PostMapping("/members/{id}/society-share/validate")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.RECOVERY_MANAGER + "', '" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Valider la part société V3 calculée pour un membre")
    public ResponseEntity<Object> validateSocietyShare(
            @PathVariable Long id,
            @RequestBody(required = false) ValidateSocietyShareRequest body) {
        TontineMember member = memberRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine introuvable."));
        AdjustTontineSocietyShareDto dto = new AdjustTontineSocietyShareDto();
        dto.setDeclaredSocietyShare(body != null && body.declaredSocietyShare() != null
                ? TontineMoney.toDouble(body.declaredSocietyShare())
                : (TontineMoney.toDouble(member.getSocietyShare())));
        dto.setComment(body != null && StringUtils.hasText(body.comment())
                ? body.comment()
                : "Validation de la part société V3");
        return ResponseEntity.ok(societyShareAdjustmentService.adjust(id, dto));
    }

    @PostMapping("/society-share/validate-batch")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.RECOVERY_MANAGER + "', '" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Valider en masse la part société calculée de plusieurs membres")
    public ResponseEntity<Map<String, Integer>> validateSocietyShareBatch(
            @RequestBody @Valid BatchSocietyShareRequest body) {
        int validated = 0;
        for (Long memberId : body.memberIds()) {
            TontineMember member = memberRepository.findById(memberId)
                    .orElseThrow(() -> new ResourceNotFoundException("Membre #" + memberId + " introuvable."));
            AdjustTontineSocietyShareDto dto = new AdjustTontineSocietyShareDto();
            dto.setDeclaredSocietyShare(TontineMoney.toNullableDouble(member.getSocietyShare()));
            dto.setComment(StringUtils.hasText(body.comment()) ? body.comment() : "Validation en masse part société V3");
            societyShareAdjustmentService.adjust(memberId, dto);
            validated++;
        }
        return ResponseEntity.ok(Map.of("validatedCount", validated));
    }

    @GetMapping("/collections")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Registre paginé des collectes tontine avec deux dates (jour de cotisation / jour d'encaissement)")
    public ResponseEntity<PageResponse<CollectionRowView>> listCollections(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false, defaultValue = "false") boolean catchupOnly,
            @RequestParam(required = false, defaultValue = "false") boolean includeCancelled,
            Pageable pageable) {
        Pageable safe = COLLECTION_SORT.apply(pageable);
        List<CollectionRowView> filtered = loadFilteredCollections(
                sessionId, memberId, commercial, dateFrom, dateTo, catchupOnly, includeCancelled);
        int start = (int) safe.getOffset();
        int end = Math.min(start + safe.getPageSize(), filtered.size());
        List<CollectionRowView> slice = start >= filtered.size() ? List.of() : filtered.subList(start, end);
        return ResponseEntity.ok(PageResponse.of(new PageImpl<>(slice, safe, filtered.size())));
    }

    @GetMapping("/collections/summary")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Totaux des collectes pour les filtres courants")
    public ResponseEntity<CollectionsSummaryView> collectionsSummary(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false, defaultValue = "false") boolean catchupOnly) {
        List<CollectionRowView> rows = loadFilteredCollections(
                sessionId, memberId, commercial, dateFrom, dateTo, catchupOnly, false);
        BigDecimal totalAmount = TontineMoney.ZERO;
        BigDecimal totalShare = TontineMoney.ZERO;
        BigDecimal catchupAmount = TontineMoney.ZERO;
        long catchupCount = 0;
        for (CollectionRowView row : rows) {
            totalAmount = TontineMoney.add(totalAmount, row.amount());
            totalShare = TontineMoney.add(totalShare, row.societyShareAmount());
            if (row.catchup()) {
                catchupCount++;
                catchupAmount = TontineMoney.add(catchupAmount, row.amount());
            }
        }
        return ResponseEntity.ok(new CollectionsSummaryView(
                rows.size(), totalAmount, totalShare, catchupCount, catchupAmount));
    }

    @PostMapping("/collections")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Enregistrer une collecte tontine (journalise les rejets de synchronisation)")
    public ResponseEntity<TontineCollectionRespDto> recordCollection(@RequestBody @Valid TontineCollectionDto dto) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(tontineService.recordCollection(dto));
        } catch (CustomValidationException ex) {
            User current = userService.getCurrentUser();
            syncRejectionService.recordRejection(
                    AgencyContext.getCurrentAgencyId(),
                    current != null ? current.getUsername() : "inconnu",
                    TontineSyncItemType.COLLECTION,
                    dto.getReference(),
                    dto.getMemberId(),
                    null,
                    HttpStatus.BAD_REQUEST.value(),
                    "VALIDATION_ERROR",
                    ex.getMessage(),
                    "member=" + dto.getMemberId() + ", amount=" + dto.getAmount());
            throw ex;
        }
    }

    @GetMapping("/collections/{id}/receipt")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Télécharger le reçu PDF de cotisation à la demande (code d'authenticité ELY-XXXX-XXXX)")
    public ResponseEntity<byte[]> collectionReceipt(@PathVariable Long id) {
        byte[] pdf = collectionReceiptPdfService.generate(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=recu-cotisation-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/collections/verify")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Vérifier le code d'authenticité d'un reçu de cotisation tontine")
    public ResponseEntity<TontineCollectionReceiptPdfService.CollectionReceiptVerification> verifyCollectionReceipt(
            @RequestParam String code) {
        return ResponseEntity.ok(collectionReceiptPdfService.verify(code));
    }

    @PostMapping("/collections/{id}/cancel-requests")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_COLLECTION_CANCEL_REQUEST + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Demander l'annulation d'une collecte (commercial, motif obligatoire)")
    public ResponseEntity<TontineCollectionCancelRequest> requestCollectionCancel(
            @PathVariable Long id,
            @RequestBody @Valid CancelCollectionRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(cancelRequestService.requestCancellation(id, body.reason(), body.attachmentUrl()));
    }

    @GetMapping("/collection-cancel-requests")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECTION_CANCEL + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Consulter les demandes d'annulation de collecte (lecture GES/CR/SEC, décision ADM)")
    public ResponseEntity<PageResponse<TontineCollectionCancelRequest>> listCancelRequests(
            @RequestParam(required = false) TontineRequestStatus status,
            @RequestParam(required = false) String commercial,
            Pageable pageable) {
        Pageable safe = CANCEL_SORT.apply(pageable);
        return ResponseEntity.ok(PageResponse.of(cancelRequestService.search(null, status, commercial, safe)));
    }

    @PostMapping("/collection-cancel-requests/{id}/decision")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_COLLECTION_CANCEL + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Approuver ou refuser une demande d'annulation de collecte (ADM uniquement)")
    public ResponseEntity<TontineCollectionCancelRequest> decideCancelRequest(
            @PathVariable Long id,
            @RequestBody @Valid DecisionRequest body) {
        return ResponseEntity.ok(cancelRequestService.decide(id, body.approve(), body.decisionNote()));
    }

    @GetMapping("/sync-rejections")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.DEL_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Journal en lecture seule des synchronisations tontine rejetées (400/409/500)")
    public ResponseEntity<PageResponse<TontineSyncRejection>> listSyncRejections(
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) TontineSyncItemType itemType,
            @RequestParam(required = false, defaultValue = "false") boolean unresolvedOnly,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            Pageable pageable) {
        Pageable safe = REJECTION_SORT.apply(pageable);
        LocalDateTime from = dateFrom != null ? dateFrom.atStartOfDay() : null;
        LocalDateTime to = dateTo != null ? dateTo.atTime(LocalTime.MAX) : null;
        User caller = userService.getCurrentUser();
        String commercialFilter = commercial;
        if (com.optimize.elykia.shared.security.CollectorAudienceSecurity.isPromoterOnly(caller)
                && caller != null && StringUtils.hasText(caller.getUsername())) {
            commercialFilter = caller.getUsername();
        }
        return ResponseEntity.ok(PageResponse.of(
                syncRejectionService.search(null, commercialFilter, itemType, unresolvedOnly, from, to, safe)));
    }

    private List<MemberRowView> loadFilteredMembers(
            Long memberId, Long sessionId, String commercial, TontineMemberDeliveryStatus status,
            boolean dormantOnly, Boolean carnetVerified, String search) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        LocalDate today = LocalDate.now(clock);
        LocalDate dormantCutoff = today.minusDays(settings.dormantDays());

        List<TontineMember> all;
        if (memberId != null) {
            all = memberRepository.findById(memberId).stream().filter(m -> State.ENABLED.equals(m.getState())).toList();
        } else if (sessionId != null) {
            all = memberRepository.findByTontineSessionIdAndState(sessionId, State.ENABLED);
        } else {
            all = memberRepository.findAll().stream().filter(m -> State.ENABLED.equals(m.getState())).toList();
        }

        Map<Long, LocalDate> lastCotisationByMember = new HashMap<>();
        if (sessionId != null) {
            for (Object[] row : collectionRepository.findLastCotisationDateByMemberForSession(sessionId, State.ENABLED)) {
                if (row[0] instanceof Number idNum && row[1] instanceof LocalDate dt) {
                    lastCotisationByMember.put(idNum.longValue(), dt);
                }
            }
        }

        String commercialNorm = StringUtils.hasText(commercial) ? commercial.trim().toLowerCase(Locale.ROOT) : null;
        String searchNorm = StringUtils.hasText(search) ? search.trim().toLowerCase(Locale.ROOT) : null;

        List<MemberRowView> result = new ArrayList<>();
        for (TontineMember m : all) {
            TontineSession s = m.getTontineSession();
            if (agencyId != null && s != null && s.getAgencyId() != null && !agencyId.equals(s.getAgencyId())) {
                continue;
            }
            if (status != null && m.getDeliveryStatus() != status) {
                continue;
            }
            if (carnetVerified != null && !carnetVerified.equals(Boolean.TRUE.equals(m.getCarnetVerified()))) {
                continue;
            }
            String collector = m.getClient() != null
                    ? (StringUtils.hasText(m.getClient().getTontineCollector()) ? m.getClient().getTontineCollector() : m.getClient().getCollector())
                    : null;
            if (commercialNorm != null && (collector == null || !collector.toLowerCase(Locale.ROOT).equals(commercialNorm))) {
                continue;
            }
            String clientName = m.getClient() != null ? m.getClient().getFullName() : "";
            String clientPhone = m.getClient() != null ? m.getClient().getPhone() : "";
            if (searchNorm != null
                    && !clientName.toLowerCase(Locale.ROOT).contains(searchNorm)
                    && (clientPhone == null || !clientPhone.toLowerCase(Locale.ROOT).contains(searchNorm))
                    && (collector == null || !collector.toLowerCase(Locale.ROOT).contains(searchNorm))) {
                continue;
            }

            LocalDate lastDate = lastCotisationByMember.get(m.getId());
            LocalDate refDate = lastDate != null
                    ? lastDate
                    : (m.getRegistrationDate() != null ? m.getRegistrationDate().toLocalDate() : today);
            boolean isDormant = m.getDeliveryStatus() == TontineMemberDeliveryStatus.SESSION_INPROGRESS
                    && refDate.isBefore(dormantCutoff);
            if (dormantOnly && !isDormant) {
                continue;
            }

            result.add(new MemberRowView(
                    m.getId(),
                    s != null ? s.getId() : null,
                    s != null ? s.getName() : null,
                    m.getClient() != null ? m.getClient().getId() : null,
                    clientName,
                    clientPhone,
                    collector,
                    m.getFrequency() != null ? m.getFrequency().name() : null,
                    TontineMoney.of(m.getAmount()),
                    TontineMoney.of(m.getTotalContribution()),
                    TontineMoney.of(m.getSocietyShare()),
                    TontineMoney.of(m.getAvailableContribution()),
                    m.getDeliveryStatus() != null ? m.getDeliveryStatus().name() : null,
                    m.getSocietyShareStatus() != null ? m.getSocietyShareStatus().name() : "AUTO",
                    Boolean.TRUE.equals(m.getCarnetVerified()),
                    isDormant,
                    lastDate,
                    m.getRegistrationDate(),
                    m.getPackNames()));
        }
        result.sort(Comparator.comparing(MemberRowView::id).reversed());
        return result;
    }

    private List<CollectionRowView> loadFilteredCollections(
            Long sessionId, Long memberId, String commercial,
            LocalDate dateFrom, LocalDate dateTo, boolean catchupOnly, boolean includeCancelled) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        String commercialNorm = StringUtils.hasText(commercial) ? commercial.trim().toLowerCase(Locale.ROOT) : null;

        List<TontineCollection> raw = (memberId != null && !includeCancelled)
                ? collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(memberId, State.ENABLED)
                : collectionRepository.findAll();

        List<CollectionRowView> result = new ArrayList<>();
        for (TontineCollection c : raw) {
            if (!includeCancelled && !State.ENABLED.equals(c.getState())) {
                continue;
            }
            if (memberId != null && (c.getTontineMember() == null || !memberId.equals(c.getTontineMember().getId()))) {
                continue;
            }
            TontineMember m = c.getTontineMember();
            TontineSession s = m != null ? m.getTontineSession() : null;
            if (agencyId != null && s != null && s.getAgencyId() != null && !agencyId.equals(s.getAgencyId())) {
                continue;
            }
            if (sessionId != null && (s == null || !sessionId.equals(s.getId()))) {
                continue;
            }
            if (commercialNorm != null && (c.getCommercialUsername() == null
                    || !c.getCommercialUsername().toLowerCase(Locale.ROOT).equals(commercialNorm))) {
                continue;
            }
            LocalDate cotisationDate = c.getCotisationDate() != null
                    ? c.getCotisationDate()
                    : (c.getCollectionDate() != null ? c.getCollectionDate().toLocalDate() : null);
            LocalDate receivedOn = c.getReceivedOn() != null
                    ? c.getReceivedOn()
                    : (c.getOperationDate() != null ? c.getOperationDate().toLocalDate() : cotisationDate);
            if (dateFrom != null && receivedOn != null && receivedOn.isBefore(dateFrom)) {
                continue;
            }
            if (dateTo != null && receivedOn != null && receivedOn.isAfter(dateTo)) {
                continue;
            }
            boolean isCatchup = cotisationDate != null && receivedOn != null && cotisationDate.isBefore(receivedOn);
            if (catchupOnly && !isCatchup) {
                continue;
            }
            result.add(new CollectionRowView(
                    c.getId(),
                    m != null ? m.getId() : null,
                    m != null && m.getClient() != null ? m.getClient().getFullName() : "—",
                    s != null ? s.getId() : null,
                    s != null ? s.getName() : null,
                    c.getCommercialUsername(),
                    c.getReference(),
                    c.getAuthenticityCode(),
                    TontineMoney.of(c.getAmount()),
                    TontineMoney.of(c.getSocietyShareAmount()),
                    cotisationDate,
                    receivedOn,
                    isCatchup,
                    Boolean.TRUE.equals(c.getBalanceTopUp()),
                    c.getState() != null ? c.getState().name() : "ENABLED",
                    c.getNotes()));
        }
        result.sort(Comparator.comparing(CollectionRowView::id).reversed());
        return result;
    }

    public record SettleMemberRequest(@NotBlank String reason) {}
    public record ValidateSocietyShareRequest(BigDecimal declaredSocietyShare, String comment) {}
    public record BatchSocietyShareRequest(@NotEmpty List<Long> memberIds, String comment) {}
    public record CancelCollectionRequest(@NotBlank String reason, String attachmentUrl) {}
    public record DecisionRequest(boolean approve, String decisionNote) {}

    public record MemberRowView(
            Long id,
            Long sessionId,
            String sessionName,
            Long clientId,
            String clientName,
            String clientPhone,
            String commercialUsername,
            String frequency,
            BigDecimal dailyStake,
            BigDecimal totalContribution,
            BigDecimal societyShare,
            BigDecimal availableContribution,
            String deliveryStatus,
            String societyShareStatus,
            boolean carnetVerified,
            boolean dormant,
            LocalDate lastCotisationDate,
            LocalDateTime registrationDate,
            String packName) {}

    public record MembersSummaryView(
            long totalMembers,
            BigDecimal totalGrossContribution,
            BigDecimal totalSocietyShare,
            BigDecimal totalAvailableContribution,
            long dormantMembersCount,
            long carnetVerifiedCount) {}

    public record CollectionRowView(
            Long id,
            Long memberId,
            String clientName,
            Long sessionId,
            String sessionName,
            String commercialUsername,
            String reference,
            String authenticityCode,
            BigDecimal amount,
            BigDecimal societyShareAmount,
            LocalDate cotisationDate,
            LocalDate receivedOn,
            boolean catchup,
            boolean balanceTopUp,
            String state,
            String notes) {}

    public record CollectionsSummaryView(
            long count,
            BigDecimal totalAmount,
            BigDecimal totalSocietyShare,
            long catchupCount,
            BigDecimal catchupAmount) {}
}
