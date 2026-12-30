package com.optimize.elykia.carnet.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.carnet.domain.RecoveryManagerOperation;
import com.optimize.elykia.carnet.domain.RecoveryManagerOperationStatus;
import com.optimize.elykia.carnet.domain.RecoveryManagerRemittance;
import com.optimize.elykia.carnet.domain.RecoveryOperationCancelRequest;
import com.optimize.elykia.carnet.domain.RmCancelRequestStatus;
import com.optimize.elykia.carnet.domain.RmRemittanceStatus;
import com.optimize.elykia.carnet.event.RecoveryManagerCollectionEvent;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerOperationRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerRemittanceRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryOperationCancelRequestRepository;
import com.optimize.elykia.carnet.web.dto.RecoveryRemittanceDtos.*;
import com.optimize.elykia.finance.api.RmCashRemittanceCommand;
import com.optimize.elykia.finance.api.RmCashRemittancePort;
import com.optimize.elykia.finance.domain.FinanceAuthenticityCodes;
import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.elykia.shared.security.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
@Slf4j
@RequiredArgsConstructor
public class RecoveryManagerRemittanceService {

    private static final DateTimeFormatter REF_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final TypeReference<List<CommercialBreakdownItem>> BREAKDOWN_TYPE = new TypeReference<>() {};

    private final RecoveryManagerOperationRepository operationRepository;
    private final RecoveryManagerRemittanceRepository remittanceRepository;
    private final RecoveryOperationCancelRequestRepository cancelRequestRepository;
    private final UserService userService;
    private final CreditRecoveryUseCase creditRecoveryUseCase;
    private final AppNotificationFacade notificationFacade;
    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final RmCashRemittancePort rmCashRemittancePort;
    private final RecoveryReportAccess recoveryReportAccess;

    @Transactional(readOnly = true)
    public PendingBalanceView getPendingBalance(String requestedRmUsername) {
        String rmUsername = resolveTargetRm(requestedRmUsername);
        Long agencyId = requireAgencyId();
        List<RecoveryManagerOperation> pendingOps = operationRepository.findPendingForRemittance(agencyId, rmUsername);
        return toPendingBalance(rmUsername, agencyId, pendingOps);
    }

    public RemittanceView submitRemittance(SubmitRemittanceRequest request) {
        String rmUsername = currentUsername();
        Long agencyId = requireAgencyId();
        if (request == null || request.declaredAmount() == null || request.declaredAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new CustomValidationException("Le montant déclaré doit être strictement positif.");
        }
        List<RecoveryManagerOperation> pendingOps = operationRepository.lockPendingForRemittance(agencyId, rmUsername);
        if (pendingOps.isEmpty()) {
            throw new CustomValidationException("Aucun encaissement terrain en attente de remise.");
        }

        PendingBalanceView pending = toPendingBalance(rmUsername, agencyId, pendingOps);
        LocalDate today = LocalDate.now(clock);

        RecoveryManagerRemittance remittance = new RecoveryManagerRemittance();
        remittance.setAgencyId(agencyId);
        remittance.setReference(generateRemittanceReference(today));
        remittance.setAuthenticityCode(generateUniqueCode());
        remittance.setRecoveryManagerUsername(rmUsername);
        remittance.setBusinessDate(today);
        remittance.setOperationsCount(pendingOps.size());
        remittance.setExpectedAmount(pending.totalCashInHand());
        remittance.setDeclaredAmount(request.declaredAmount().setScale(2, RoundingMode.HALF_UP));
        remittance.setTicketingJson(trimToNull(request.ticketingJson()));
        remittance.setCommercialBreakdownJson(serializeBreakdown(pending.byCommercial()));
        remittance.setStatus(RmRemittanceStatus.SUBMITTED);
        remittance.setNote(trimToNull(request.note()));
        remittance = remittanceRepository.save(remittance);

        for (RecoveryManagerOperation op : pendingOps) {
            op.setRemittanceId(remittance.getId());
            operationRepository.save(op);
        }

        try {
            notificationFacade.notifyStaffAlert(
                    remittance.getId(),
                    "Nouveau bordereau de remise RM",
                    String.format("%s a soumis une remise de %s FCFA (%d opérations, réf. %s).",
                            rmUsername,
                            remittance.getDeclaredAmount().toPlainString(),
                            remittance.getOperationsCount(),
                            remittance.getReference()),
                    "/recovery/remittances");
        } catch (Exception ex) {
            log.warn("Notification soumission remise RM échouée: {}", ex.getMessage());
        }

        return toRemittanceView(remittance);
    }

    public RemittanceView validateRemittance(Long remittanceId, ValidateRemittanceRequest request) {
        RecoveryManagerRemittance remittance = remittanceRepository.lockById(remittanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Bordereau de remise introuvable : " + remittanceId));
        assertAgency(remittance.getAgencyId());
        if (remittance.getStatus() != RmRemittanceStatus.SUBMITTED) {
            throw new CustomValidationException("Seul un bordereau SUBMITTED peut être validé.");
        }
        if (request == null || request.receivedAmount() == null || request.receivedAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new CustomValidationException("Le montant reçu doit être strictement positif.");
        }
        BigDecimal received = request.receivedAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal gap = received.subtract(remittance.getExpectedAmount()).setScale(2, RoundingMode.HALF_UP);
        if (gap.compareTo(BigDecimal.ZERO) != 0 && !StringUtils.hasText(request.note())) {
            throw new CustomValidationException("Indiquez une note lorsque le montant reçu diffère du montant attendu.");
        }

        List<RecoveryManagerOperation> linkedOps = operationRepository.findByRemittanceId(remittanceId);
        List<RmCashRemittanceCommand.CommercialShare> shares = new ArrayList<>();
        for (RecoveryManagerOperation op : linkedOps) {
            if (op.getStatus() != RecoveryManagerOperationStatus.ACTIVE) {
                continue;
            }
            shares.add(new RmCashRemittanceCommand.CommercialShare(
                    op.getCommercialUsername(),
                    op.getOperationDate(),
                    money(op.getAmountCollected())));
        }
        rmCashRemittancePort.receive(new RmCashRemittanceCommand(
                remittance.getId(),
                remittance.getAgencyId(),
                remittance.getReference(),
                remittance.getBusinessDate(),
                received,
                currentUsername(),
                shares));

        remittance.setReceivedAmount(received);
        remittance.setGapAmount(gap);
        remittance.setStatus(RmRemittanceStatus.VALIDATED);
        remittance.setReceivedBy(currentUsername());
        remittance.setReceivedAt(LocalDateTime.now(clock));
        if (StringUtils.hasText(request.note())) {
            remittance.setNote(request.note().trim());
        }
        remittance = remittanceRepository.save(remittance);
        return toRemittanceView(remittance);
    }

    public RemittanceView rejectRemittance(Long remittanceId, RejectRemittanceRequest request) {
        RecoveryManagerRemittance remittance = remittanceRepository.lockById(remittanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Bordereau de remise introuvable : " + remittanceId));
        assertAgency(remittance.getAgencyId());
        if (remittance.getStatus() != RmRemittanceStatus.SUBMITTED) {
            throw new CustomValidationException("Seul un bordereau SUBMITTED peut être rejeté.");
        }
        remittance.setStatus(RmRemittanceStatus.REJECTED);
        remittance.setRejectionReason(request.reason().trim());
        remittance.setReceivedBy(currentUsername());
        remittance.setReceivedAt(LocalDateTime.now(clock));
        remittance = remittanceRepository.save(remittance);

        List<RecoveryManagerOperation> linkedOps = operationRepository.findByRemittanceId(remittanceId);
        for (RecoveryManagerOperation op : linkedOps) {
            op.setRemittanceId(null);
            operationRepository.save(op);
        }
        return toRemittanceView(remittance);
    }

    @Transactional(readOnly = true)
    public Page<RemittanceView> searchRemittances(String rmUsername, RmRemittanceStatus status,
                                                  LocalDate startDate, LocalDate endDate, Pageable pageable) {
        String scopedRm = isRecoveryManagerOnly() ? currentUsername() : trimToNull(rmUsername);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return remittanceRepository.search(agencyId, scopedRm, status, startDate, endDate, pageable)
                .map(this::toRemittanceView);
    }

    public CancelRequestView requestCancellation(Long operationId, CreateCancelRequest request) {
        RecoveryManagerOperation op = operationRepository.lockById(operationId)
                .orElseThrow(() -> new ResourceNotFoundException("Opération RM introuvable : " + operationId));
        assertCanSeeOperation(op);
        if (op.getStatus() == RecoveryManagerOperationStatus.CANCELLED) {
            throw new CustomValidationException("Cette opération est déjà annulée.");
        }
        if (isRecoveryManagerOnly() && !currentUsername().equalsIgnoreCase(op.getRecoveryManagerUsername())) {
            throw new CustomValidationException("Vous ne pouvez demander l'annulation que de vos propres opérations.");
        }
        if (op.getRemittanceId() != null) {
            RecoveryManagerRemittance rem = remittanceRepository.findById(op.getRemittanceId()).orElse(null);
            if (rem != null && rem.getStatus() == RmRemittanceStatus.VALIDATED) {
                throw new CustomValidationException("Impossible d'annuler une opération déjà incluse dans une remise validée en caisse.");
            }
        }
        if (cancelRequestRepository.existsByOperationIdAndStatus(operationId, RmCancelRequestStatus.PENDING)) {
            throw new CustomValidationException("Une demande d'annulation est déjà en attente pour cette opération.");
        }

        RecoveryOperationCancelRequest req = new RecoveryOperationCancelRequest();
        req.setAgencyId(op.getAgencyId() != null ? op.getAgencyId() : AgencyContext.getCurrentAgencyId());
        req.setOperationId(op.getId());
        req.setCreditId(op.getCreditId());
        req.setCreditReference(op.getCreditReference());
        req.setClientName(op.getClientName());
        req.setAmountCollected(money(op.getAmountCollected()));
        req.setRequestedBy(currentUsername());
        req.setRequestedAt(LocalDateTime.now(clock));
        req.setReason(request.reason().trim());
        req.setStatus(RmCancelRequestStatus.PENDING);
        req = cancelRequestRepository.save(req);

        try {
            notificationFacade.notifyStaffAlert(
                    req.getId(),
                    "Demande d'annulation opération RM",
                    String.format("%s demande l'annulation de %s (%s FCFA) : %s",
                            req.getRequestedBy(),
                            op.getReference(),
                            req.getAmountCollected().toPlainString(),
                            req.getReason()),
                    "/recovery/remittances");
        } catch (Exception ex) {
            log.warn("Notification demande annulation RM échouée: {}", ex.getMessage());
        }

        return toCancelRequestView(req);
    }

    public CancelRequestView approveCancellation(Long requestId, DecideCancelRequest decision) {
        RecoveryOperationCancelRequest req = cancelRequestRepository.lockById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande d'annulation introuvable : " + requestId));
        assertAgency(req.getAgencyId());
        if (req.getStatus() != RmCancelRequestStatus.PENDING) {
            throw new CustomValidationException("Cette demande d'annulation a déjà été traitée.");
        }
        Long targetOpId = req.getOperationId();
        RecoveryManagerOperation op = operationRepository.lockById(targetOpId)
                .orElseThrow(() -> new ResourceNotFoundException("Opération RM introuvable : " + targetOpId));
        if (op.getCreditTimelineId() == null) {
            throw new CustomValidationException("Cette opération n'a pas d'écriture de crédit à extourner.");
        }
        if (op.getRemittanceId() != null) {
            RecoveryManagerRemittance rem = remittanceRepository.lockById(op.getRemittanceId()).orElse(null);
            if (rem != null && rem.getStatus() == RmRemittanceStatus.VALIDATED) {
                throw new CustomValidationException("Opération liée à une remise déjà validée : annulation impossible.");
            }
            op.setRemittanceId(null);
            operationRepository.save(op);
            if (rem != null && rem.getStatus() == RmRemittanceStatus.SUBMITTED) {
                recalculateSubmittedRemittance(rem);
            }
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentUsername();
        creditRecoveryUseCase.cancelRecovery(op.getCreditTimelineId());
        op.setStatus(RecoveryManagerOperationStatus.CANCELLED);
        op.setCancelledAt(now);
        op.setCancelledBy(actor);
        op.setCancellationReason(req.getReason());
        operationRepository.save(op);

        req.setStatus(RmCancelRequestStatus.APPROVED);
        req.setDecidedBy(actor);
        req.setDecidedAt(now);
        req.setDecisionNote(decision != null ? trimToNull(decision.decisionNote()) : null);
        req = cancelRequestRepository.save(req);

        if (op.getAmountCollected() != null && op.getAmountCollected() > 0) {
            eventPublisher.publishEvent(new RecoveryManagerCollectionEvent(
                    this, op.getCommercialUsername(), -op.getAmountCollected(), op.getOperationDate()));
        }

        return toCancelRequestView(req);
    }

    public CancelRequestView rejectCancellation(Long requestId, DecideCancelRequest decision) {
        RecoveryOperationCancelRequest req = cancelRequestRepository.lockById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande d'annulation introuvable : " + requestId));
        assertAgency(req.getAgencyId());
        if (req.getStatus() != RmCancelRequestStatus.PENDING) {
            throw new CustomValidationException("Cette demande d'annulation a déjà été traitée.");
        }
        req.setStatus(RmCancelRequestStatus.REJECTED);
        req.setDecidedBy(currentUsername());
        req.setDecidedAt(LocalDateTime.now(clock));
        req.setDecisionNote(decision != null ? trimToNull(decision.decisionNote()) : null);
        return toCancelRequestView(cancelRequestRepository.save(req));
    }

    @Transactional(readOnly = true)
    public Page<CancelRequestView> searchCancelRequests(RmCancelRequestStatus status, Pageable pageable) {
        String scopedRequester = isRecoveryManagerOnly() ? currentUsername() : null;
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return cancelRequestRepository.search(agencyId, scopedRequester, status, pageable)
                .map(this::toCancelRequestView);
    }

    @Transactional(readOnly = true)
    public ReceiptVerificationView verifyAuthenticityCode(String rawCode) {
        ReceiptVerificationView unknown = new ReceiptVerificationView(
                false, null, null, rawCode, null, null, null, null, "NOT_FOUND");
        if (!FinanceAuthenticityCodes.matches(rawCode)) {
            return new ReceiptVerificationView(false, null, null, rawCode, null, null, null, null, "INVALID");
        }
        String normalized = FinanceAuthenticityCodes.normalize(rawCode);
        var opOpt = operationRepository.findByAuthenticityCode(normalized);
        if (opOpt.isPresent()) {
            RecoveryManagerOperation op = opOpt.get();
            if (!canSeeOperation(op)) {
                return unknown;
            }
            return new ReceiptVerificationView(
                    op.getStatus() == RecoveryManagerOperationStatus.ACTIVE,
                    "RECOVERY_OPERATION_RECEIPT",
                    op.getReceiptNumber() != null ? op.getReceiptNumber() : op.getReference(),
                    op.getAuthenticityCode(),
                    op.getOperationDate(),
                    op.getRecoveryManagerUsername(),
                    op.getClientName(),
                    money(op.getAmountCollected()),
                    op.getStatus().name());
        }
        var remOpt = remittanceRepository.findByAuthenticityCode(normalized);
        if (remOpt.isPresent()) {
            RecoveryManagerRemittance rem = remOpt.get();
            if (!canSeeRemittance(rem)) {
                return unknown;
            }
            return new ReceiptVerificationView(
                    rem.getStatus() == RmRemittanceStatus.VALIDATED,
                    "RM_CASH_REMITTANCE",
                    rem.getReference(),
                    rem.getAuthenticityCode(),
                    rem.getBusinessDate(),
                    rem.getRecoveryManagerUsername(),
                    null,
                    rem.getReceivedAmount() != null ? rem.getReceivedAmount() : rem.getDeclaredAmount(),
                    rem.getStatus().name());
        }
        return unknown;
    }

    public RecoveryManagerOperation requireVisibleOperation(Long operationId) {
        RecoveryManagerOperation op = operationRepository.findById(operationId)
                .orElseThrow(() -> new ResourceNotFoundException("Opération RM introuvable : " + operationId));
        assertCanSeeOperation(op);
        return op;
    }

    public RecoveryManagerRemittance requireVisibleRemittance(Long remittanceId) {
        RecoveryManagerRemittance rem = remittanceRepository.findById(remittanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Bordereau de remise introuvable : " + remittanceId));
        if (!canSeeRemittance(rem)) {
            throw new ResourceNotFoundException("Bordereau de remise introuvable : " + remittanceId);
        }
        return rem;
    }

    private void recalculateSubmittedRemittance(RecoveryManagerRemittance remittance) {
        List<RecoveryManagerOperation> remaining = operationRepository.findByRemittanceId(remittance.getId()).stream()
                .filter(op -> op.getStatus() == RecoveryManagerOperationStatus.ACTIVE)
                .toList();
        PendingBalanceView pending = toPendingBalance(
                remittance.getRecoveryManagerUsername(), remittance.getAgencyId(), remaining);
        remittance.setOperationsCount(remaining.size());
        remittance.setExpectedAmount(pending.totalCashInHand());
        remittance.setCommercialBreakdownJson(serializeBreakdown(pending.byCommercial()));
        if (remaining.isEmpty()) {
            remittance.setStatus(RmRemittanceStatus.REJECTED);
            remittance.setRejectionReason("Toutes les opérations du bordereau ont été annulées.");
        }
        remittanceRepository.save(remittance);
    }

    private PendingBalanceView toPendingBalance(String rmUsername, Long agencyId, List<RecoveryManagerOperation> pendingOps) {
        BigDecimal total = BigDecimal.ZERO;
        Map<String, List<RecoveryManagerOperation>> byCommercial = new LinkedHashMap<>();
        List<PendingOperationItem> opItems = new ArrayList<>();

        for (RecoveryManagerOperation op : pendingOps) {
            BigDecimal amount = money(op.getAmountCollected());
            total = total.add(amount);
            String commercial = op.getCommercialUsername() != null ? op.getCommercialUsername() : "Inconnu";
            byCommercial.computeIfAbsent(commercial, k -> new ArrayList<>()).add(op);
            opItems.add(new PendingOperationItem(
                    op.getId(),
                    op.getReference(),
                    op.getReceiptNumber(),
                    op.getAuthenticityCode(),
                    op.getOperationDate(),
                    op.getCreditId(),
                    op.getCreditReference(),
                    op.getClientName(),
                    op.getCommercialUsername(),
                    amount,
                    Boolean.TRUE.equals(op.getIsPartial())
            ));
        }

        List<CommercialBreakdownItem> breakdown = byCommercial.entrySet().stream()
                .map(entry -> new CommercialBreakdownItem(
                        entry.getKey(),
                        entry.getValue().size(),
                        entry.getValue().stream()
                                .map(o -> money(o.getAmountCollected()))
                                .reduce(BigDecimal.ZERO, BigDecimal::add)
                ))
                .toList();

        return new PendingBalanceView(rmUsername, agencyId, pendingOps.size(), total, breakdown, opItems);
    }

    private String resolveTargetRm(String requestedRm) {
        if (isRecoveryManagerOnly() || !StringUtils.hasText(requestedRm)) {
            return currentUsername();
        }
        return requestedRm.trim();
    }

    private boolean isRecoveryManagerOnly() {
        User user = userService.getCurrentUser();
        return user != null
                && user.is(UserProfilConstant.RECOVERY_MANAGER)
                && !user.is(UserProfilConstant.ADMIN)
                && !user.is(UserProfilConstant.GESTIONNAIRE)
                && !user.is(UserProfilConstant.SU);
    }

    private String currentUsername() {
        User user = userService.getCurrentUser();
        return user != null ? user.getUsername() : "system";
    }

    private Long requireAgencyId() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Choisissez l'agence avant de soumettre la remise.");
        }
        return agencyId;
    }

    private void assertAgency(Long entityAgencyId) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null && (entityAgencyId == null || !current.equals(entityAgencyId))) {
            throw new ResourceNotFoundException("Pièce introuvable dans cette agence.");
        }
    }

    private void assertCanSeeOperation(RecoveryManagerOperation op) {
        if (!canSeeOperation(op)) {
            throw new ResourceNotFoundException("Opération RM introuvable : " + op.getId());
        }
    }

    private boolean canSeeOperation(RecoveryManagerOperation op) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null && (op.getAgencyId() == null || !current.equals(op.getAgencyId()))) {
            return false;
        }
        if (isRecoveryManagerOnly() && !currentUsername().equalsIgnoreCase(op.getRecoveryManagerUsername())) {
            return false;
        }
        return recoveryReportAccess.canReadCash() || recoveryReportAccess.canWork();
    }

    private boolean canSeeRemittance(RecoveryManagerRemittance rem) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null && (rem.getAgencyId() == null || !current.equals(rem.getAgencyId()))) {
            return false;
        }
        if (isRecoveryManagerOnly() && !currentUsername().equalsIgnoreCase(rem.getRecoveryManagerUsername())) {
            return false;
        }
        return recoveryReportAccess.canReadCash() || recoveryReportAccess.canWork();
    }

    private String generateRemittanceReference(LocalDate date) {
        for (int attempt = 0; attempt < 8; attempt++) {
            String candidate = String.format("REM-RM-%s-%s", date.format(REF_DATE),
                    Long.toString(Math.abs(java.util.UUID.randomUUID().getMostSignificantBits()), 36).toUpperCase());
            if (candidate.length() > 50) {
                candidate = candidate.substring(0, 50);
            }
            if (!remittanceRepository.existsByReference(candidate)) {
                return candidate;
            }
        }
        return "REM-RM-" + date.format(REF_DATE) + "-" + System.nanoTime();
    }

    private String generateUniqueCode() {
        for (int i = 0; i < 10; i++) {
            String code = FinanceAuthenticityCodes.generate();
            if (!remittanceRepository.existsByAuthenticityCode(code) && !operationRepository.existsByAuthenticityCode(code)) {
                return code;
            }
        }
        return FinanceAuthenticityCodes.generate();
    }

    private String serializeBreakdown(List<CommercialBreakdownItem> items) {
        try {
            return objectMapper.writeValueAsString(items);
        } catch (Exception ex) {
            return "[]";
        }
    }

    private List<CommercialBreakdownItem> deserializeBreakdown(String json) {
        if (!StringUtils.hasText(json)) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, BREAKDOWN_TYPE);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private RemittanceView toRemittanceView(RecoveryManagerRemittance r) {
        return new RemittanceView(
                r.getId(), r.getAgencyId(), r.getReference(), r.getAuthenticityCode(),
                r.getRecoveryManagerUsername(), r.getBusinessDate(),
                r.getOperationsCount() != null ? r.getOperationsCount() : 0,
                r.getExpectedAmount(), r.getDeclaredAmount(), r.getReceivedAmount(), r.getGapAmount(),
                r.getTicketingJson(), deserializeBreakdown(r.getCommercialBreakdownJson()),
                r.getStatus(), r.getReceivedBy(), r.getReceivedAt(), r.getRejectionReason(), r.getNote());
    }

    private CancelRequestView toCancelRequestView(RecoveryOperationCancelRequest r) {
        return new CancelRequestView(
                r.getId(), r.getAgencyId(), r.getOperationId(), r.getCreditId(),
                r.getCreditReference(), r.getClientName(), r.getAmountCollected(),
                r.getRequestedBy(), r.getRequestedAt(), r.getReason(),
                r.getStatus(), r.getDecidedBy(), r.getDecidedAt(), r.getDecisionNote());
    }

    private static BigDecimal money(Double val) {
        return BigDecimal.valueOf(val != null ? val : 0.0).setScale(2, RoundingMode.HALF_UP);
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
