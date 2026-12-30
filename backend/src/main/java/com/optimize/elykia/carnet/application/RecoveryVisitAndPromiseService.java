package com.optimize.elykia.carnet.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.carnet.domain.RecoveryCaseStage;
import com.optimize.elykia.carnet.domain.RecoveryCaseStatus;
import com.optimize.elykia.carnet.domain.RecoveryFieldVisit;
import com.optimize.elykia.carnet.domain.RecoveryPaymentPromise;
import com.optimize.elykia.carnet.domain.RecoveryPromiseStatus;
import com.optimize.elykia.carnet.domain.RecoveryVisitOutcome;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryCaseStatusRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryFieldVisitRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryPaymentPromiseRepository;
import com.optimize.elykia.carnet.web.dto.RecoveryCrmDtos.*;
import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.shared.security.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
@Slf4j
@RequiredArgsConstructor
public class RecoveryVisitAndPromiseService {

    private final RecoveryFieldVisitRepository visitRepository;
    private final RecoveryPaymentPromiseRepository promiseRepository;
    private final RecoveryCaseStatusRepository caseStatusRepository;
    private final CreditRepository creditRepository;
    private final UserService userService;
    private final AppNotificationFacade notificationFacade;
    private final Clock clock;

    public VisitView recordVisit(CreateVisitRequest request, String actorUsername) {
        if (request == null || request.creditId() == null) {
            throw new CustomValidationException("Le crédit est obligatoire pour enregistrer une visite.");
        }
        UUID syncUid = request.syncUid() != null ? request.syncUid() : UUID.randomUUID();
        Optional<RecoveryFieldVisit> existing = visitRepository.findBySyncUid(syncUid);
        if (existing.isPresent()) {
            return toVisitView(existing.get(), null);
        }

        Credit credit = creditRepository.findById(request.creditId())
                .orElseThrow(() -> new ResourceNotFoundException("Crédit introuvable : " + request.creditId()));
        assertCreditInAgency(credit);

        String rmUsername = StringUtils.hasText(actorUsername) ? actorUsername : currentUsername();
        Long agencyId = credit.getAgencyId() != null ? credit.getAgencyId() : AgencyContext.getCurrentAgencyId();

        RecoveryFieldVisit visit = new RecoveryFieldVisit();
        visit.setSyncUid(syncUid);
        visit.setAgencyId(agencyId);
        visit.setCreditId(credit.getId());
        visit.setClientId(credit.getClientId());
        visit.setRecoveryManagerUsername(rmUsername);
        visit.setCommercialUsername(credit.getCollector());
        visit.setVisitDate(request.visitDate() != null ? request.visitDate() : LocalDate.now(clock));
        visit.setChannel(request.channel());
        visit.setOutcome(request.outcome());
        visit.setNote(trimToNull(request.note()));
        visit.setLatitude(request.latitude());
        visit.setLongitude(request.longitude());
        visit.setPhotoObjectKey(trimToNull(request.photoObjectKey()));
        visit = visitRepository.save(visit);

        Long createdPromiseId = null;
        if (request.outcome() == RecoveryVisitOutcome.PROMISE_TO_PAY
                && request.promisedAmount() != null
                && request.promisedAmount().compareTo(BigDecimal.ZERO) > 0
                && request.promiseDueDate() != null) {
            PromiseView promise = createPromiseInternal(
                    credit,
                    UUID.randomUUID(),
                    visit.getId(),
                    rmUsername,
                    request.promisedAmount(),
                    request.promiseDueDate(),
                    request.note());
            createdPromiseId = promise.id();
        } else {
            syncCaseStageFromOutcome(credit, request.outcome(), rmUsername);
        }

        return toVisitView(visit, createdPromiseId);
    }

    public PromiseView createPromise(CreatePromiseRequest request, String actorUsername) {
        if (request == null || request.creditId() == null) {
            throw new CustomValidationException("Le crédit est obligatoire pour créer une promesse.");
        }
        if (request.promisedAmount() == null || request.promisedAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new CustomValidationException("Le montant promis doit être strictement positif.");
        }
        if (request.dueDate() == null) {
            throw new CustomValidationException("La date d'échéance de la promesse est obligatoire.");
        }
        UUID syncUid = request.syncUid() != null ? request.syncUid() : UUID.randomUUID();
        Optional<RecoveryPaymentPromise> existing = promiseRepository.findBySyncUid(syncUid);
        if (existing.isPresent()) {
            return toPromiseView(existing.get());
        }
        Credit credit = creditRepository.findById(request.creditId())
                .orElseThrow(() -> new ResourceNotFoundException("Crédit introuvable : " + request.creditId()));
        assertCreditInAgency(credit);
        String rmUsername = StringUtils.hasText(actorUsername) ? actorUsername : currentUsername();
        return createPromiseInternal(
                credit, syncUid, request.visitId(), rmUsername,
                request.promisedAmount(), request.dueDate(), request.note());
    }

    private PromiseView createPromiseInternal(
            Credit credit,
            UUID syncUid,
            Long visitId,
            String rmUsername,
            BigDecimal promisedAmount,
            LocalDate dueDate,
            String note) {
        Long agencyId = credit.getAgencyId() != null ? credit.getAgencyId() : AgencyContext.getCurrentAgencyId();
        RecoveryPaymentPromise promise = new RecoveryPaymentPromise();
        promise.setSyncUid(syncUid);
        promise.setAgencyId(agencyId);
        promise.setCreditId(credit.getId());
        promise.setClientId(credit.getClientId());
        promise.setVisitId(visitId);
        promise.setRecoveryManagerUsername(rmUsername);
        promise.setCommercialUsername(credit.getCollector());
        promise.setClientName(credit.getClient() != null ? credit.getClient().getFullName() : null);
        promise.setCreditReference(credit.getReference());
        promise.setPromisedAmount(promisedAmount);
        promise.setDueDate(dueDate);
        promise.setStatus(RecoveryPromiseStatus.PENDING);
        promise.setAmountRealized(BigDecimal.ZERO);
        promise.setNote(trimToNull(note));
        promise = promiseRepository.save(promise);

        upsertCaseStage(credit, RecoveryCaseStage.PROMISE_ACTIVE, rmUsername, null, false);
        return toPromiseView(promise);
    }

    public PromiseView cancelPromise(Long promiseId, String note) {
        RecoveryPaymentPromise promise = promiseRepository.findById(promiseId)
                .orElseThrow(() -> new ResourceNotFoundException("Promesse introuvable : " + promiseId));
        assertAgency(promise.getAgencyId());
        if (isRecoveryManagerOnly() && !currentUsername().equalsIgnoreCase(promise.getRecoveryManagerUsername())) {
            throw new ResourceNotFoundException("Promesse introuvable : " + promiseId);
        }
        if (promise.getStatus() != RecoveryPromiseStatus.PENDING) {
            throw new CustomValidationException("Seule une promesse en attente peut être annulée.");
        }
        promise.setStatus(RecoveryPromiseStatus.CANCELLED);
        promise.setResolvedAt(LocalDateTime.now(clock));
        if (StringUtils.hasText(note)) {
            promise.setNote(note.trim());
        }
        return toPromiseView(promiseRepository.save(promise));
    }

    /**
     * Rapproche automatiquement les promesses PENDING d'un crédit lors d'un encaissement.
     */
    public void reconcilePromisesOnPayment(Long creditId, double amountCollected) {
        if (creditId == null || amountCollected <= 0) {
            return;
        }
        List<RecoveryPaymentPromise> pending = promiseRepository
                .findByCreditIdAndStatusOrderByDueDateAsc(creditId, RecoveryPromiseStatus.PENDING);
        if (pending.isEmpty()) {
            return;
        }
        BigDecimal remainingPayment = BigDecimal.valueOf(amountCollected);
        LocalDateTime now = LocalDateTime.now(clock);
        for (RecoveryPaymentPromise promise : pending) {
            if (remainingPayment.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }
            BigDecimal currentRealized = promise.getAmountRealized() != null ? promise.getAmountRealized() : BigDecimal.ZERO;
            BigDecimal needed = promise.getPromisedAmount().subtract(currentRealized);
            if (needed.compareTo(BigDecimal.ZERO) <= 0) {
                promise.setStatus(RecoveryPromiseStatus.KEPT);
                promise.setResolvedAt(now);
                promiseRepository.save(promise);
                continue;
            }
            BigDecimal applied = remainingPayment.min(needed);
            BigDecimal newRealized = currentRealized.add(applied);
            promise.setAmountRealized(newRealized);
            if (newRealized.compareTo(promise.getPromisedAmount()) >= 0) {
                promise.setStatus(RecoveryPromiseStatus.KEPT);
                promise.setResolvedAt(now);
            } else {
                promise.setStatus(RecoveryPromiseStatus.PARTIALLY_KEPT);
                promise.setResolvedAt(now);
            }
            promiseRepository.save(promise);
            remainingPayment = remainingPayment.subtract(applied);
        }
    }

    /**
     * Marque comme BROKEN toutes les promesses PENDING dont la date d'échéance est dépassée.
     */
    public int markOverduePromisesBroken() {
        LocalDate today = LocalDate.now(clock);
        List<RecoveryPaymentPromise> overdue = promiseRepository
                .findByStatusAndDueDateBefore(RecoveryPromiseStatus.PENDING, today);
        if (overdue.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        for (RecoveryPaymentPromise promise : overdue) {
            promise.setStatus(RecoveryPromiseStatus.BROKEN);
            promise.setResolvedAt(now);
            promiseRepository.save(promise);
            try {
                notificationFacade.notifyStaffAlert(
                        promise.getId(),
                        "Promesse de paiement non tenue",
                        String.format("Crédit %s (%s) — promesse de %s FCFA échue le %s (RM: %s).",
                                safe(promise.getCreditReference()),
                                safe(promise.getClientName()),
                                promise.getPromisedAmount().toPlainString(),
                                promise.getDueDate(),
                                promise.getRecoveryManagerUsername()),
                        "/recovery/promises");
            } catch (Exception ex) {
                log.warn("Notification promesse cassée échouée pour id={}: {}", promise.getId(), ex.getMessage());
            }
        }
        return overdue.size();
    }

    public CaseStatusView updateCaseStage(Long creditId, UpdateCaseStageRequest request) {
        if (request == null || request.stage() == null) {
            throw new CustomValidationException("Le stade du dossier est obligatoire.");
        }
        Credit credit = creditRepository.findById(creditId)
                .orElseThrow(() -> new ResourceNotFoundException("Crédit introuvable : " + creditId));
        assertCreditInAgency(credit);
        String actor = currentUsername();
        boolean isEscalation = request.stage() == RecoveryCaseStage.LITIGATION
                || request.stage() == RecoveryCaseStage.WRITE_OFF_PROPOSED
                || request.stage() == RecoveryCaseStage.DISPUTED;
        RecoveryCaseStatus saved = upsertCaseStage(
                credit, request.stage(),
                StringUtils.hasText(request.assignedRmUsername()) ? request.assignedRmUsername().trim() : actor,
                request.reason(),
                isEscalation);
        if (isEscalation) {
            try {
                notificationFacade.notifyStaffAlert(
                        credit.getId(),
                        "Escalade dossier recouvrement (" + request.stage().name() + ")",
                        String.format("Crédit %s (%s) escaladé par %s : %s",
                                safe(saved.getCreditReference()),
                                safe(saved.getClientName()),
                                actor,
                                safe(saved.getEscalationReason())),
                        "/recovery/cases");
            } catch (Exception ex) {
                log.warn("Notification escalade échouée pour creditId={}: {}", creditId, ex.getMessage());
            }
        }
        return toCaseStatusView(saved);
    }

    public CaseStatusView decideCase(Long creditId, DecideCaseRequest request) {
        if (request == null || request.stage() == null) {
            throw new CustomValidationException("Le stade de décision est obligatoire.");
        }
        RecoveryCaseStatus entity = caseStatusRepository.findById(creditId)
                .orElseThrow(() -> new ResourceNotFoundException("Dossier de recouvrement introuvable : " + creditId));
        assertAgency(entity.getAgencyId());
        entity.setStage(request.stage());
        entity.setManagerDecision(trimToNull(request.decisionNote()));
        entity.setManagerDecidedBy(currentUsername());
        entity.setManagerDecidedAt(LocalDateTime.now(clock));
        return toCaseStatusView(caseStatusRepository.save(entity));
    }

    @Transactional(readOnly = true)
    public Page<VisitView> searchVisits(Long creditId, String rmUsername, LocalDate startDate, LocalDate endDate, Pageable pageable) {
        String scopedRm = resolveRmScope(rmUsername);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return visitRepository.search(agencyId, scopedRm, creditId, startDate, endDate, pageable)
                .map(v -> toVisitView(v, null));
    }

    @Transactional(readOnly = true)
    public List<VisitView> listVisitsForCredit(Long creditId) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return visitRepository.findByCreditIdOrderByVisitDateDescIdDesc(creditId).stream()
                .filter(v -> agencyId == null || (v.getAgencyId() != null && agencyId.equals(v.getAgencyId())))
                .filter(v -> !isRecoveryManagerOnly() || currentUsername().equalsIgnoreCase(v.getRecoveryManagerUsername()))
                .map(v -> toVisitView(v, null))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<PromiseView> searchPromises(String rmUsername, String commercialUsername,
                                            RecoveryPromiseStatus status,
                                            LocalDate dueFrom, LocalDate dueTo,
                                            Pageable pageable) {
        String scopedRm = resolveRmScope(rmUsername);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return promiseRepository.search(agencyId, scopedRm, trimToNull(commercialUsername), status, dueFrom, dueTo, pageable)
                .map(this::toPromiseView);
    }

    @Transactional(readOnly = true)
    public List<PromiseView> listPromisesForCredit(Long creditId) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return promiseRepository.findByCreditIdOrderByDueDateDescIdDesc(creditId).stream()
                .filter(p -> agencyId == null || (p.getAgencyId() != null && agencyId.equals(p.getAgencyId())))
                .filter(p -> !isRecoveryManagerOnly() || currentUsername().equalsIgnoreCase(p.getRecoveryManagerUsername()))
                .map(this::toPromiseView)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<CaseStatusView> searchCases(RecoveryCaseStage stage, String rmUsername,
                                            String commercialUsername, Pageable pageable) {
        String scopedRm = resolveRmScope(rmUsername);
        Long agencyId = AgencyContext.getCurrentAgencyId();
        return caseStatusRepository.search(agencyId, stage, scopedRm, trimToNull(commercialUsername), pageable)
                .map(this::toCaseStatusView);
    }

    @Transactional(readOnly = true)
    public Optional<CaseStatusView> getCaseForCredit(Long creditId) {
        return caseStatusRepository.findById(creditId)
                .filter(c -> {
                    Long agencyId = AgencyContext.getCurrentAgencyId();
                    return agencyId == null || (c.getAgencyId() != null && agencyId.equals(c.getAgencyId()));
                })
                .filter(c -> !isRecoveryManagerOnly()
                        || !StringUtils.hasText(c.getAssignedRmUsername())
                        || currentUsername().equalsIgnoreCase(c.getAssignedRmUsername()))
                .map(this::toCaseStatusView);
    }

    private void syncCaseStageFromOutcome(Credit credit, RecoveryVisitOutcome outcome, String rmUsername) {
        if (outcome == null) {
            return;
        }
        RecoveryCaseStage target = switch (outcome) {
            case UNREACHABLE, MOVED -> RecoveryCaseStage.UNREACHABLE;
            case DISPUTE -> RecoveryCaseStage.DISPUTED;
            case REFUSAL -> RecoveryCaseStage.WATCHLIST;
            case PAID -> RecoveryCaseStage.NORMAL;
            default -> null;
        };
        if (target != null) {
            upsertCaseStage(credit, target, rmUsername, null, false);
        }
    }

    private RecoveryCaseStatus upsertCaseStage(Credit credit, RecoveryCaseStage stage,
                                               String rmUsername, String reason, boolean escalation) {
        RecoveryCaseStatus entity = caseStatusRepository.findById(credit.getId())
                .orElseGet(() -> {
                    RecoveryCaseStatus created = new RecoveryCaseStatus();
                    created.setCreditId(credit.getId());
                    created.setAgencyId(credit.getAgencyId() != null ? credit.getAgencyId() : AgencyContext.getCurrentAgencyId());
                    created.setClientId(credit.getClientId());
                    created.setClientName(credit.getClient() != null ? credit.getClient().getFullName() : null);
                    created.setCreditReference(credit.getReference());
                    created.setCommercialUsername(credit.getCollector());
                    return created;
                });
        entity.setStage(stage);
        if (StringUtils.hasText(rmUsername)) {
            entity.setAssignedRmUsername(rmUsername);
        }
        if (escalation) {
            entity.setEscalatedAt(LocalDateTime.now(clock));
            entity.setEscalatedBy(currentUsername());
            entity.setEscalationReason(trimToNull(reason));
        }
        return caseStatusRepository.save(entity);
    }

    private void assertCreditInAgency(Credit credit) {
        assertAgency(credit.getAgencyId());
    }

    private void assertAgency(Long entityAgencyId) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null && (entityAgencyId == null || !current.equals(entityAgencyId))) {
            throw new ResourceNotFoundException("Dossier introuvable dans cette agence.");
        }
    }

    private boolean isRecoveryManagerOnly() {
        User user = userService.getCurrentUser();
        return user != null
                && user.is(UserProfilConstant.RECOVERY_MANAGER)
                && !user.is(UserProfilConstant.ADMIN)
                && !user.is(UserProfilConstant.GESTIONNAIRE)
                && !user.is(UserProfilConstant.SU);
    }

    private String resolveRmScope(String requestedRm) {
        User user = userService.getCurrentUser();
        if (user != null && user.is(UserProfilConstant.RECOVERY_MANAGER)
                && !user.is(UserProfilConstant.ADMIN)
                && !user.is(UserProfilConstant.GESTIONNAIRE)
                && !user.is(UserProfilConstant.SU)) {
            return user.getUsername();
        }
        return trimToNull(requestedRm);
    }

    private String currentUsername() {
        User user = userService.getCurrentUser();
        return user != null ? user.getUsername() : "system";
    }

    private static String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String safe(String value) {
        return value != null ? value : "";
    }

    private VisitView toVisitView(RecoveryFieldVisit v, Long createdPromiseId) {
        return new VisitView(
                v.getId(), v.getSyncUid(), v.getAgencyId(), v.getCreditId(), v.getClientId(),
                v.getRecoveryManagerUsername(), v.getCommercialUsername(),
                v.getVisitDate(), v.getChannel(), v.getOutcome(), v.getNote(),
                v.getLatitude(), v.getLongitude(), v.getPhotoObjectKey(), createdPromiseId);
    }

    private PromiseView toPromiseView(RecoveryPaymentPromise p) {
        return new PromiseView(
                p.getId(), p.getSyncUid(), p.getAgencyId(), p.getCreditId(), p.getClientId(), p.getVisitId(),
                p.getRecoveryManagerUsername(), p.getCommercialUsername(), p.getClientName(), p.getCreditReference(),
                p.getPromisedAmount(), p.getDueDate(), p.getStatus(), p.getResolvedAt(),
                p.getAmountRealized(), p.getNote());
    }

    private CaseStatusView toCaseStatusView(RecoveryCaseStatus c) {
        return new CaseStatusView(
                c.getCreditId(), c.getAgencyId(), c.getClientId(), c.getClientName(), c.getCreditReference(),
                c.getCommercialUsername(), c.getStage(), c.getAssignedRmUsername(),
                c.getEscalatedAt(), c.getEscalatedBy(), c.getEscalationReason(),
                c.getManagerDecision(), c.getManagerDecidedBy(), c.getManagerDecidedAt());
    }
}
