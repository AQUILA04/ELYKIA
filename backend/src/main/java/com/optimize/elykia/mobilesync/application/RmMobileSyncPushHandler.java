package com.optimize.elykia.mobilesync.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.carnet.application.RecoveryFieldPlanService;
import com.optimize.elykia.carnet.application.RecoveryManagerService;
import com.optimize.elykia.carnet.web.dto.CloseCreditsRequestDto;
import com.optimize.elykia.carnet.web.dto.CloseCreditsResponseDto;
import com.optimize.elykia.carnet.web.dto.CreditCloseItemDto;
import com.optimize.elykia.carnet.web.dto.CreditCloseResultDto;
import com.optimize.elykia.carnet.web.dto.RmClientContactUpdateDto;
import com.optimize.elykia.client.application.ClientCollectorAssignmentService;
import com.optimize.elykia.client.dto.BulkAssignCollectorsDto;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository;
import com.optimize.elykia.mobilesync.infrastructure.SyncUidResolver;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.MutationItem;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.MutationResult;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.SyncRecord;
import com.optimize.elykia.sale.application.CreditCarnetVerificationService;
import com.optimize.elykia.sale.application.CreditFieldControlService;
import com.optimize.elykia.sale.web.dto.CreateCreditFieldControlDto;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.application.TontineMemberCarnetVerificationService;
import com.optimize.elykia.tontine.application.TontineMemberFieldControlService;
import com.optimize.elykia.tontine.application.TontineSocietyShareAdjustmentService;
import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentSource;
import com.optimize.elykia.tontine.web.dto.AdjustTontineSocietyShareDto;
import com.optimize.elykia.tontine.web.dto.CreateTontineMemberFieldControlDto;
import com.optimize.elykia.tontine.web.dto.CreateTontineMemberFieldControlMonthDto;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lot 5 — Unification des opérations hors ligne du Chef de Recouvrement (RM)
 * sur le push batch idempotent du Mobile Sync Engine v2 ({@code POST /api/v2/mobile/sync/push}).
 *
 * <p>Chaque mutation RM passe par son service métier canonique dans une transaction
 * {@code REQUIRES_NEW} pilotée par {@link MobileSyncPushService}, bénéficie du reçu
 * d'idempotence {@code mobile_mutation_receipt(mutation_id)} et applique strictement les
 * mêmes contrôles d'autorisations que les contrôleurs REST historiques.</p>
 */
@Component
@RequiredArgsConstructor
public class RmMobileSyncPushHandler {

    public static final String RM_COLLECTOR_ASSIGN = "RM_COLLECTOR_ASSIGN";
    public static final String RM_CLIENT_CONTACT = "RM_CLIENT_CONTACT";
    public static final String RM_CREDIT_FIELD_CONTROL = "RM_CREDIT_FIELD_CONTROL";
    public static final String RM_TONTINE_FIELD_CONTROL = "RM_TONTINE_FIELD_CONTROL";
    public static final String RM_TONTINE_CARNET_VERIFICATION = "RM_TONTINE_CARNET_VERIFICATION";
    public static final String RM_CREDIT_CARNET_VERIFICATION = "RM_CREDIT_CARNET_VERIFICATION";
    public static final String RM_SOCIETY_SHARE = "RM_SOCIETY_SHARE";
    public static final String RM_CLOSE_CREDIT = "RM_CLOSE_CREDIT";
    public static final String RM_FIELD_VISIT = "RM_FIELD_VISIT";
    public static final String RM_PAYMENT_PROMISE = "RM_PAYMENT_PROMISE";
    public static final String RM_CASH_REMITTANCE = "RM_CASH_REMITTANCE";
    public static final String RM_TONTINE_ENROL = "RM_TONTINE_ENROL";

    private static final Set<String> SUPPORTED_TYPES = Set.of(
            RM_COLLECTOR_ASSIGN,
            RM_CLIENT_CONTACT,
            RM_CREDIT_FIELD_CONTROL,
            RM_TONTINE_FIELD_CONTROL,
            RM_TONTINE_CARNET_VERIFICATION,
            RM_CREDIT_CARNET_VERIFICATION,
            RM_SOCIETY_SHARE,
            RM_CLOSE_CREDIT,
            RM_FIELD_VISIT,
            RM_PAYMENT_PROMISE,
            RM_CASH_REMITTANCE,
            RM_TONTINE_ENROL
    );

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final EntityManager entityManager;
    private final ObjectMapper objectMapper;
    private final SyncUidResolver uidResolver;
    private final MobileSyncEventRepository eventRepository;

    private final ClientCollectorAssignmentService collectorAssignmentService;
    private final RecoveryFieldPlanService recoveryFieldPlanService;
    private final CreditFieldControlService creditFieldControlService;
    private final TontineMemberFieldControlService tontineMemberFieldControlService;
    private final TontineMemberCarnetVerificationService tontineMemberCarnetVerificationService;
    private final CreditCarnetVerificationService creditCarnetVerificationService;
    private final TontineSocietyShareAdjustmentService societyShareAdjustmentService;
    private final RecoveryManagerService recoveryManagerService;
    private final com.optimize.elykia.carnet.application.RecoveryVisitAndPromiseService recoveryVisitAndPromiseService;
    private final com.optimize.elykia.carnet.application.RecoveryManagerRemittanceService recoveryManagerRemittanceService;
    private final com.optimize.elykia.tontine.application.TontineRmEnrolmentService tontineRmEnrolmentService;

    public boolean supports(String aggregateType) {
        if (aggregateType == null || aggregateType.isBlank()) {
            return false;
        }
        return SUPPORTED_TYPES.contains(normalize(aggregateType));
    }

    public MutationResult handle(MutationItem item, Map<String, Object> payload, String username) {
        String type = normalize(item.aggregateType());
        return switch (type) {
            case RM_COLLECTOR_ASSIGN -> handleCollectorAssign(item, payload);
            case RM_CLIENT_CONTACT -> handleClientContact(item, payload, username);
            case RM_CREDIT_FIELD_CONTROL -> handleCreditFieldControl(item, payload);
            case RM_TONTINE_FIELD_CONTROL -> handleTontineFieldControl(item, payload);
            case RM_TONTINE_CARNET_VERIFICATION -> handleTontineCarnetVerification(item, payload);
            case RM_CREDIT_CARNET_VERIFICATION -> handleCreditCarnetVerification(item, payload);
            case RM_SOCIETY_SHARE -> handleSocietyShare(item, payload);
            case RM_CLOSE_CREDIT -> handleCloseCredit(item, payload, username);
            case RM_FIELD_VISIT -> handleFieldVisit(item, payload, username);
            case RM_PAYMENT_PROMISE -> handlePaymentPromise(item, payload, username);
            case RM_CASH_REMITTANCE -> handleCashRemittance(item, payload);
            case RM_TONTINE_ENROL -> handleTontineEnrol(item, payload);
            default -> throw new CustomValidationException("Type de mutation RM non supporté : " + type);
        };
    }

    private MutationResult handleCollectorAssign(MutationItem item, Map<String, Object> payload) {
        requireAnyAuthority(UserPermissionConstant.ASSIGN_CLIENT_COLLECTOR, UserPermissionConstant.ADMIN);

        List<Long> clientIds = resolveClientIds(payload);
        if (clientIds.isEmpty()) {
            throw new CustomValidationException("La liste des clients à transférer est obligatoire.");
        }

        BulkAssignCollectorsDto dto = new BulkAssignCollectorsDto();
        dto.setClientIds(clientIds);
        dto.setCollector(trimToNull(str(payload, "collector")));
        dto.setTontineCollector(trimToNull(str(payload, "tontineCollector")));
        dto.setTransferInProgressCredits(Boolean.TRUE.equals(bool(payload, "transferInProgressCredits")));

        collectorAssignmentService.bulkAssignCollectors(dto);
        entityManager.flush();

        long seq = eventRepository.getSafeLatestCursor();
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("assigned", true);
        responsePayload.put("clientIds", clientIds);
        responsePayload.put("collector", dto.getCollector());
        responsePayload.put("tontineCollector", dto.getTontineCollector());
        responsePayload.put("transferInProgressCredits", dto.isTransferInProgressCredits());

        return applied(item, RM_COLLECTOR_ASSIGN, clientIds.get(0), seq, responsePayload);
    }

    private MutationResult handleClientContact(MutationItem item, Map<String, Object> payload, String username) {
        requireAnyAuthority(UserPermissionConstant.RECOVERY_MANAGER, UserPermissionConstant.ADMIN);

        Long clientId = resolveTargetId(payload, "clientId", "clientUid", SyncEntityType.CLIENT, "clientId est obligatoire.");
        RmClientContactUpdateDto dto = new RmClientContactUpdateDto();
        dto.setPhone(str(payload, "phone"));
        dto.setLatitude(dbl(payload, "latitude"));
        dto.setLongitude(dbl(payload, "longitude"));
        dto.setMll(str(payload, "mll"));
        dto.setReference(str(payload, "reference"));

        Object updated = recoveryFieldPlanService.updateClientContact(clientId, dto, username);
        entityManager.flush();

        long seq = uidResolver.latestSeqForEntity(SyncEntityType.CLIENT, clientId);
        return applied(item, RM_CLIENT_CONTACT, clientId, seq, toPayloadMap(updated));
    }

    private MutationResult handleCreditFieldControl(MutationItem item, Map<String, Object> payload) {
        requireAnyAuthority(
                UserPermissionConstant.RECOVERY_MANAGER,
                UserPermissionConstant.MANAGER,
                UserPermissionConstant.ADMIN
        );

        Long creditId = resolveTargetId(payload, "creditId", "creditUid", SyncEntityType.DISTRIBUTION, "creditId est obligatoire.");
        CreateCreditFieldControlDto dto = new CreateCreditFieldControlDto();
        dto.setReference(requireStr(payload, "reference"));
        dto.setNotebookTotalAmount(requireDouble(payload, "notebookTotalAmount"));
        dto.setNote(str(payload, "note"));
        dto.setObservedAt(parseLocalDateTime(str(payload, "observedAt")));

        Object created = creditFieldControlService.create(creditId, dto);
        entityManager.flush();

        long seq = eventRepository.getSafeLatestCursor();
        return applied(item, RM_CREDIT_FIELD_CONTROL, creditId, seq, toPayloadMap(created));
    }

    private MutationResult handleTontineFieldControl(MutationItem item, Map<String, Object> payload) {
        requireAnyAuthority(
                UserPermissionConstant.RECOVERY_MANAGER,
                UserPermissionConstant.TONTINE_CARNET_VERIFY,
                UserPermissionConstant.MANAGER,
                UserPermissionConstant.ADMIN
        );

        Long memberId = resolveTargetId(
                payload, "tontineMemberId", "tontineMemberUid", SyncEntityType.TONTINE_MEMBER, "tontineMemberId est obligatoire."
        );
        CreateTontineMemberFieldControlDto dto = new CreateTontineMemberFieldControlDto();
        dto.setReference(requireStr(payload, "reference"));
        dto.setNote(str(payload, "note"));
        dto.setObservedAt(parseLocalDateTime(str(payload, "observedAt")));

        Object rawMonths = payload.get("months");
        if (!(rawMonths instanceof List<?> rawList) || rawList.isEmpty()) {
            throw new CustomValidationException("Au moins un mois de contrôle est obligatoire.");
        }
        List<CreateTontineMemberFieldControlMonthDto> months = new ArrayList<>(rawList.size());
        for (Object entry : rawList) {
            if (!(entry instanceof Map<?, ?> rawMap)) {
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) rawMap;
            CreateTontineMemberFieldControlMonthDto monthDto = new CreateTontineMemberFieldControlMonthDto();
            monthDto.setYear(integer(m, "year"));
            monthDto.setMonth(integer(m, "month"));
            monthDto.setCommercialUsername(str(m, "commercialUsername"));
            monthDto.setNotebookAmount(dbl(m, "notebookAmount"));
            Double declaredDaily = dbl(m, "declaredDailyAmount");
            if (declaredDaily != null && declaredDaily > 0) {
                monthDto.setDeclaredDailyAmount(declaredDaily);
            }
            months.add(monthDto);
        }
        dto.setMonths(months);

        Object created = tontineMemberFieldControlService.create(memberId, dto);
        entityManager.flush();

        long seq = eventRepository.getSafeLatestCursor();
        return applied(item, RM_TONTINE_FIELD_CONTROL, memberId, seq, toPayloadMap(created));
    }

    private MutationResult handleTontineCarnetVerification(MutationItem item, Map<String, Object> payload) {
        requireAnyAuthority(UserPermissionConstant.TONTINE_CARNET_VERIFY, UserPermissionConstant.ADMIN);

        Long memberId = resolveTargetId(
                payload, "tontineMemberId", "tontineMemberUid", SyncEntityType.TONTINE_MEMBER, "tontineMemberId est obligatoire."
        );
        Boolean verified = bool(payload, "verified");
        if (verified == null) {
            throw new CustomValidationException("Le champ verified est obligatoire.");
        }

        Object result = tontineMemberCarnetVerificationService.setVerified(memberId, verified);
        entityManager.flush();

        long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_MEMBER, memberId);
        return applied(item, RM_TONTINE_CARNET_VERIFICATION, memberId, seq, toPayloadMap(result));
    }

    private MutationResult handleCreditCarnetVerification(MutationItem item, Map<String, Object> payload) {
        requireAnyAuthority(UserPermissionConstant.CREDIT_CARNET_VERIFY, UserPermissionConstant.ADMIN);

        Long creditId = resolveTargetId(
                payload, "creditId", "creditUid", SyncEntityType.DISTRIBUTION, "creditId est obligatoire."
        );
        Boolean verified = bool(payload, "verified");
        if (verified == null) {
            throw new CustomValidationException("Le champ verified est obligatoire.");
        }

        Object result = creditCarnetVerificationService.setVerified(creditId, verified);
        entityManager.flush();

        long seq = uidResolver.latestSeqForEntity(SyncEntityType.DISTRIBUTION, creditId);
        return applied(item, RM_CREDIT_CARNET_VERIFICATION, creditId, seq, toPayloadMap(result));
    }

    private MutationResult handleSocietyShare(MutationItem item, Map<String, Object> payload) {
        requireAnyAuthority(
                UserPermissionConstant.EDIT_TONTINE,
                UserPermissionConstant.RECOVERY_MANAGER,
                UserPermissionConstant.TONTINE_CARNET_VERIFY,
                UserPermissionConstant.ADMIN
        );

        Long memberId = resolveTargetId(
                payload, "tontineMemberId", "tontineMemberUid", SyncEntityType.TONTINE_MEMBER, "tontineMemberId est obligatoire."
        );
        AdjustTontineSocietyShareDto dto = new AdjustTontineSocietyShareDto();
        dto.setReference(requireStr(payload, "reference"));
        dto.setDeclaredSocietyShare(requireDouble(payload, "declaredSocietyShare"));
        dto.setComment(str(payload, "comment"));
        dto.setSource(TontineSocietyShareAdjustmentSource.RM_CONTROL);

        Object adjusted = societyShareAdjustmentService.adjust(memberId, dto);
        entityManager.flush();

        long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_MEMBER, memberId);
        return applied(item, RM_SOCIETY_SHARE, memberId, seq, toPayloadMap(adjusted));
    }

    private MutationResult handleCloseCredit(MutationItem item, Map<String, Object> payload, String username) {
        requireAnyAuthority(UserPermissionConstant.RECOVERY_MANAGER, UserPermissionConstant.ADMIN);

        Long creditId = resolveTargetId(
                payload, "creditId", "creditUid", SyncEntityType.DISTRIBUTION, "creditId est obligatoire."
        );
        CreditCloseItemDto closeItem = new CreditCloseItemDto();
        closeItem.setCreditId(creditId);
        closeItem.setAmount(requireDouble(payload, "amount"));
        closeItem.setIsPartial(Boolean.TRUE.equals(bool(payload, "isPartial")));
        closeItem.setReference(str(payload, "reference"));
        closeItem.setAuthenticityCode(str(payload, "authenticityCode"));

        CloseCreditsRequestDto dto = new CloseCreditsRequestDto();
        dto.setItems(List.of(closeItem));

        CloseCreditsResponseDto response = recoveryManagerService.closeCredits(dto, username);
        if (response != null && response.getFailures() != null && !response.getFailures().isEmpty()) {
            CreditCloseResultDto failure = response.getFailures().stream()
                    .filter(f -> creditId.equals(f.getCreditId()))
                    .findFirst()
                    .orElse(response.getFailures().get(0));
            throw new CustomValidationException(
                    failure.getErrorMessage() != null && !failure.getErrorMessage().isBlank()
                            ? failure.getErrorMessage()
                            : "Clôture refusée par le serveur."
            );
        }

        entityManager.flush();
        long seq = uidResolver.latestSeqForEntity(SyncEntityType.DISTRIBUTION, creditId);
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("creditId", creditId);
        responsePayload.put("closed", true);
        if (response != null && response.getSuccesses() != null && !response.getSuccesses().isEmpty()) {
            CreditCloseResultDto success = response.getSuccesses().get(0);
            responsePayload.put("creditReference", success.getCreditReference());
            responsePayload.put("clientName", success.getClientName());
            if (success.getOperation() != null) {
                responsePayload.put("operationId", success.getOperation().getId());
                responsePayload.put("receiptNumber", success.getOperation().getReceiptNumber());
                responsePayload.put("authenticityCode", success.getOperation().getAuthenticityCode());
            }
        }
        return applied(item, RM_CLOSE_CREDIT, creditId, seq, responsePayload);
    }

    private MutationResult handleFieldVisit(MutationItem item, Map<String, Object> payload, String username) {
        requireAnyAuthority(UserPermissionConstant.RECOVERY_MANAGER, UserPermissionConstant.ADMIN);
        Long creditId = longVal(payload, "creditId");
        if (creditId == null) {
            throw new CustomValidationException("creditId est obligatoire pour une visite terrain RM.");
        }
        String channelRaw = payload.get("channel") != null ? payload.get("channel").toString().trim() : "FIELD_VISIT";
        String outcomeRaw = payload.get("outcome") != null ? payload.get("outcome").toString().trim() : "OTHER";
        LocalDate visitDate = payload.get("visitDate") != null && !payload.get("visitDate").toString().isBlank()
                ? LocalDate.parse(payload.get("visitDate").toString().trim().substring(0, 10))
                : null;
        java.math.BigDecimal promisedAmount = dbl(payload, "promisedAmount") != null
                ? java.math.BigDecimal.valueOf(dbl(payload, "promisedAmount"))
                : null;
        LocalDate promiseDueDate = payload.get("promiseDueDate") != null && !payload.get("promiseDueDate").toString().isBlank()
                ? LocalDate.parse(payload.get("promiseDueDate").toString().trim().substring(0, 10))
                : null;
        var req = new com.optimize.elykia.carnet.web.dto.RecoveryCrmDtos.CreateVisitRequest(
                item.aggregateUid(),
                creditId,
                visitDate,
                com.optimize.elykia.carnet.domain.RecoveryVisitChannel.valueOf(channelRaw.toUpperCase(Locale.ROOT)),
                com.optimize.elykia.carnet.domain.RecoveryVisitOutcome.valueOf(outcomeRaw.toUpperCase(Locale.ROOT)),
                payload.get("note") != null ? payload.get("note").toString() : null,
                dbl(payload, "latitude"),
                dbl(payload, "longitude"),
                payload.get("photoObjectKey") != null ? payload.get("photoObjectKey").toString() : null,
                promisedAmount,
                promiseDueDate
        );
        var saved = recoveryVisitAndPromiseService.recordVisit(req, username);
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("visitId", saved.id());
        responsePayload.put("creditId", saved.creditId());
        responsePayload.put("outcome", saved.outcome().name());
        responsePayload.put("createdPromiseId", saved.createdPromiseId());
        return applied(item, RM_FIELD_VISIT, saved.id(), 0L, responsePayload);
    }

    private MutationResult handlePaymentPromise(MutationItem item, Map<String, Object> payload, String username) {
        requireAnyAuthority(UserPermissionConstant.RECOVERY_MANAGER, UserPermissionConstant.ADMIN);
        Long creditId = longVal(payload, "creditId");
        Double amount = requireDouble(payload, "promisedAmount");
        if (creditId == null || payload.get("dueDate") == null) {
            throw new CustomValidationException("creditId et dueDate sont obligatoires pour une promesse de paiement.");
        }
        LocalDate dueDate = LocalDate.parse(payload.get("dueDate").toString().trim().substring(0, 10));
        var req = new com.optimize.elykia.carnet.web.dto.RecoveryCrmDtos.CreatePromiseRequest(
                item.aggregateUid(),
                creditId,
                longVal(payload, "visitId"),
                java.math.BigDecimal.valueOf(amount),
                dueDate,
                payload.get("note") != null ? payload.get("note").toString() : null
        );
        var saved = recoveryVisitAndPromiseService.createPromise(req, username);
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("promiseId", saved.id());
        responsePayload.put("creditId", saved.creditId());
        responsePayload.put("status", saved.status().name());
        return applied(item, RM_PAYMENT_PROMISE, saved.id(), 0L, responsePayload);
    }

    private MutationResult handleCashRemittance(MutationItem item, Map<String, Object> payload) {
        requireAnyAuthority(UserPermissionConstant.RECOVERY_MANAGER, UserPermissionConstant.ADMIN);
        Double declared = requireDouble(payload, "declaredAmount");
        var request = new com.optimize.elykia.carnet.web.dto.RecoveryRemittanceDtos.SubmitRemittanceRequest(
                java.math.BigDecimal.valueOf(declared),
                payload.get("ticketingJson") != null ? payload.get("ticketingJson").toString() : null,
                payload.get("note") != null ? payload.get("note").toString() : null);
        var saved = recoveryManagerRemittanceService.submitRemittance(request);
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("remittanceId", saved.id());
        responsePayload.put("reference", saved.reference());
        responsePayload.put("authenticityCode", saved.authenticityCode());
        responsePayload.put("status", saved.status().name());
        return applied(item, RM_CASH_REMITTANCE, saved.id(), 0L, responsePayload);
    }

    private MutationResult handleTontineEnrol(MutationItem item, Map<String, Object> payload) {
        requireAnyAuthority("ROLE_TONTINE_RM_ENROL", UserPermissionConstant.ADMIN);
        Long clientId = longVal(payload, "clientId");
        Double dailyStake = requireDouble(payload, "dailyStake");
        if (clientId == null) {
            throw new CustomValidationException("clientId est obligatoire pour une inscription tontine RM.");
        }
        com.optimize.elykia.tontine.web.dto.TontineMemberDto member = new com.optimize.elykia.tontine.web.dto.TontineMemberDto();
        member.setClientId(clientId);
        member.setAmount(dailyStake);
        if (payload.get("note") != null) {
            member.setNotes(payload.get("note").toString());
        }
        if (payload.get("sessionId") != null) {
            member.setSessionId(longVal(payload, "sessionId"));
        }
        if (payload.get("packOfferId") != null) {
            member.setTontinePackId(longVal(payload, "packOfferId"));
        }
        var saved = tontineRmEnrolmentService.enrol(
                new com.optimize.elykia.tontine.web.dto.RmEnrolmentDtos.EnrolRequest(member, null));
        Map<String, Object> responsePayload = new LinkedHashMap<>();
        responsePayload.put("memberId", saved.id());
        responsePayload.put("clientId", clientId);
        return applied(item, RM_TONTINE_ENROL, saved.id(), 0L, responsePayload);
    }

    private MutationResult applied(
            MutationItem item,
            String aggregateType,
            Long serverId,
            long seq,
            Map<String, Object> payload
    ) {
        SyncRecord record = new SyncRecord(aggregateType, item.aggregateUid(), serverId, seq, payload);
        return MutationResult.applied(
                item.mutationId(), item.aggregateUid(), serverId, seq, record, List.of(), List.of()
        );
    }

    private void requireAnyAuthority(String... allowedAuthorities) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getAuthorities() == null) {
            throw new AccessDeniedException("Autorisation insuffisante pour cette opération RM.");
        }
        Collection<? extends GrantedAuthority> granted = auth.getAuthorities();
        for (GrantedAuthority authority : granted) {
            String grantedName = authority.getAuthority();
            if (grantedName == null) {
                continue;
            }
            for (String allowed : allowedAuthorities) {
                if (grantedName.equals(allowed)
                        || grantedName.equals("ROLE_" + allowed)
                        || ("ROLE_" + grantedName).equals(allowed)) {
                    return;
                }
            }
        }
        throw new AccessDeniedException("Autorisation insuffisante pour cette opération RM.");
    }

    private List<Long> resolveClientIds(Map<String, Object> payload) {
        List<Long> ids = new ArrayList<>();
        Object rawIds = payload.get("clientIds");
        if (rawIds instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Number n) {
                    ids.add(n.longValue());
                } else if (entry != null && !entry.toString().isBlank()) {
                    String s = entry.toString().trim();
                    if (s.matches("^\\d+$")) {
                        ids.add(Long.parseLong(s));
                    } else {
                        uidResolver.resolveServerId(SyncEntityType.CLIENT, UUID.fromString(s)).ifPresent(ids::add);
                    }
                }
            }
        }
        return ids;
    }

    private Long resolveTargetId(
            Map<String, Object> payload,
            String idKey,
            String uidKey,
            SyncEntityType entityType,
            String missingMessage
    ) {
        Long directId = longVal(payload, idKey);
        if (directId != null && directId > 0) {
            return directId;
        }
        String rawUid = str(payload, uidKey);
        if (rawUid != null && !rawUid.isBlank()) {
            return uidResolver.resolveServerId(entityType, UUID.fromString(rawUid.trim()))
                    .orElseThrow(() -> new CustomValidationException("Entité introuvable pour sync_uid=" + rawUid));
        }
        throw new CustomValidationException(missingMessage);
    }

    private Map<String, Object> toPayloadMap(Object dto) {
        if (dto == null) {
            return Map.of();
        }
        if (dto instanceof Map<?, ?> m) {
            Map<String, Object> copy = new LinkedHashMap<>();
            m.forEach((k, v) -> copy.put(String.valueOf(k), v));
            return copy;
        }
        return objectMapper.convertValue(dto, MAP_TYPE);
    }

    private static String normalize(String raw) {
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    private static String str(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v != null ? v.toString() : null;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String requireStr(Map<String, Object> map, String key) {
        String value = trimToNull(str(map, key));
        if (value == null) {
            throw new CustomValidationException("Champ obligatoire manquant : " + key);
        }
        return value;
    }

    private static Double dbl(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : Double.parseDouble(s);
    }

    private static Double requireDouble(Map<String, Object> map, String key) {
        Double value = dbl(map, key);
        if (value == null) {
            throw new CustomValidationException("Champ numérique obligatoire manquant : " + key);
        }
        return value;
    }

    private static Integer integer(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.intValue();
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : Integer.parseInt(s);
    }

    private static Long longVal(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof Number n) {
            return n.longValue();
        }
        String s = v.toString().trim();
        return s.isEmpty() ? null : Long.parseLong(s);
    }

    private static Boolean bool(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) {
            return null;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        return Boolean.parseBoolean(v.toString().trim());
    }

    private static LocalDateTime parseLocalDateTime(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String clean = raw.trim();
        if (clean.endsWith("Z")) {
            return LocalDateTime.ofInstant(Instant.parse(clean), ZoneOffset.UTC);
        }
        return clean.length() == 10 ? LocalDate.parse(clean).atStartOfDay() : LocalDateTime.parse(clean);
    }
}
