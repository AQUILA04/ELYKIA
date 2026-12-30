package com.optimize.elykia.carnet.application;

import com.optimize.elykia.shared.carnet.CarnetEcartRules;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.carnet.web.dto.CarnetEcartBulkResultDto;
import com.optimize.elykia.carnet.web.dto.CarnetEcartItemDto;
import com.optimize.elykia.carnet.web.dto.CarnetEcartMonthDto;
import com.optimize.elykia.carnet.web.dto.CarnetEcartOutcomeDto;
import com.optimize.elykia.carnet.domain.CarnetEcartCreditAlignment;
import com.optimize.elykia.carnet.domain.CarnetEcartDecision;
import com.optimize.elykia.sale.domain.DebtDocument;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditFieldControl;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberFieldControl;
import com.optimize.elykia.tontine.domain.TontineMemberFieldControlLine;
import com.optimize.elykia.sale.domain.CarnetEcartAlignmentAction;
import com.optimize.elykia.shared.carnet.CarnetEcartDirection;
import com.optimize.elykia.shared.carnet.CarnetEcartDomain;
import com.optimize.elykia.shared.carnet.CarnetEcartStatus;
import com.optimize.elykia.carnet.infrastructure.persistence.CarnetEcartCreditAlignmentRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.CarnetEcartDecisionRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditFieldControlRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberFieldControlRepository;
import com.optimize.elykia.sale.application.DebtService;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.sale.api.FieldControlCreditPosting;
import com.optimize.elykia.sale.api.FieldControlRecoveryCommand;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.elykia.tontine.application.TontineService.FieldControlTontinePosting;
import com.optimize.elykia.shared.security.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CarnetEcartDecisionService {

    public static final int BULK_LIMIT = 200;

    private static final DateTimeFormatter FR_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE);

    private final CarnetEcartDecisionRepository decisionRepository;
    private final CarnetEcartCreditAlignmentRepository alignmentRepository;
    private final CreditFieldControlRepository creditFieldControlRepository;
    private final TontineMemberFieldControlRepository tontineFieldControlRepository;
    private final CreditRecoveryUseCase creditRecoveryUseCase;
    private final TontineService tontineService;
    private final DebtService debtService;
    private final UserService userService;
    private final PlatformTransactionManager transactionManager;
    private final java.time.Clock clock;

    @Transactional(readOnly = true)
    public List<CarnetEcartItemDto> list(String queue, CarnetEcartDomain domain, String commercial) {
        User user = currentUser();
        assertCanAccess(user);
        boolean isRecoveryManager = isRecoveryManagerOnly(user);
        String scoped = isRecoveryManager ? blankToNull(commercial) : scopeCommercial(user, commercial);
        List<CarnetEcartItemDto> items = new ArrayList<>();
        if (domain == null || domain == CarnetEcartDomain.CREDIT) {
            items.addAll(listCredits(scoped));
        }
        if (domain == null || domain == CarnetEcartDomain.TONTINE) {
            items.addAll(listTontines(scoped));
        }
        if (isRecoveryManager) {
            String rmUsername = user.getUsername();
            items = items.stream()
                    .filter(item -> rmUsername != null && rmUsername.equalsIgnoreCase(item.getObservedBy()))
                    .toList();
        }
        String normalizedQueue = queue == null ? "PENDING" : queue.trim().toUpperCase();
        List<CarnetEcartItemDto> filtered = items.stream()
                .filter(item -> matchesQueue(item, normalizedQueue))
                .sorted(Comparator.comparing(CarnetEcartItemDto::getObservedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        if (filtered.size() > 1000) {
            return filtered.subList(0, 1000);
        }
        return filtered;
    }

    /**
     * Écarts en attente de décision du commercial (crédit et tontine), sans contrôle d'accès :
     * réservé aux services qui filtrent eux-mêmes (board de recouvrement).
     */
    @Transactional(readOnly = true)
    public List<CarnetEcartItemDto> listPendingForBoard(String commercial) {
        String scoped = blankToNull(commercial);
        List<CarnetEcartItemDto> items = new ArrayList<>(listCredits(scoped));
        items.addAll(listTontines(scoped));
        return items.stream()
                .filter(item -> item.getStatus() == CarnetEcartStatus.PENDING)
                .toList();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public CarnetEcartBulkResultDto accept(List<String> keys) {
        return runBulk(keys, true, null);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public CarnetEcartBulkResultDto reject(List<String> keys, String note) {
        if (!StringUtils.hasText(note)) {
            throw new CustomValidationException("Un motif est obligatoire pour rejeter un écart.");
        }
        return runBulk(keys, false, note.trim());
    }

    private CarnetEcartBulkResultDto runBulk(List<String> keys, boolean accept, String note) {
        if (keys == null || keys.isEmpty()) {
            throw new CustomValidationException("Sélectionnez au moins un écart.");
        }
        if (keys.size() > BULK_LIMIT) {
            throw new CustomValidationException("Le traitement en lot est limité à " + BULK_LIMIT + " écarts.");
        }
        currentUser();
        CarnetEcartBulkResultDto result = new CarnetEcartBulkResultDto();
        TransactionTemplate template = newTransaction();
        for (String rawKey : keys) {
            String key = rawKey == null ? "" : rawKey.trim();
            try {
                CarnetEcartOutcomeDto outcome = template.execute(status ->
                        accept ? acceptOne(key) : rejectOne(key, note));
                if (outcome != null && outcome.getMessage() != null
                        && outcome.getMessage().startsWith("IGNORÉ")) {
                    result.getIgnored().add(outcome);
                } else if (outcome != null) {
                    result.getSucceeded().add(outcome);
                }
            } catch (RuntimeException ex) {
                result.getErrors().add(CarnetEcartOutcomeDto.builder()
                        .key(key)
                        .message(rootMessage(ex))
                        .build());
            }
        }
        return result;
    }

    private CarnetEcartOutcomeDto acceptOne(String key) {
        ParsedKey parsed = parse(key);
        assertCanAccess(currentUser());
        if (parsed.domain == CarnetEcartDomain.CREDIT) {
            return acceptCredit(parsed.controlId);
        }
        return acceptTontine(parsed.controlId, parsed.commercial);
    }

    private CarnetEcartOutcomeDto rejectOne(String key, String note) {
        ParsedKey parsed = parse(key);
        assertCanAccess(currentUser());
        if (parsed.domain == CarnetEcartDomain.CREDIT) {
            return rejectCredit(parsed.controlId, note);
        }
        return rejectTontine(parsed.controlId, parsed.commercial, note);
    }

    private CarnetEcartOutcomeDto acceptCredit(Long controlId) {
        CreditFieldControl control = loadLatestCredit(controlId);
        String commercial = control.getCredit() != null ? control.getCredit().getCollector() : null;
        assertCommercialKnown(commercial);
        assertCanDecide(currentUser(), commercial);
        CarnetEcartDecision existing = decisionRepository.findByCreditFieldControlId(controlId).orElse(null);
        if (existing != null && existing.getStatus() == CarnetEcartStatus.ACCEPTED) {
            return success(creditKey(controlId), "Déjà accepté", existing.getDifferenceAmount());
        }
        if (existing != null && existing.getStatus() == CarnetEcartStatus.REJECTED) {
            throw new CustomValidationException("Cet écart a déjà été rejeté.");
        }
        double difference = safe(control.getDifferenceAmount());
        if (CarnetEcartRules.isNegative(difference)) {
            return acceptCreditInverse(control, commercial, existing);
        }
        if (!CarnetEcartRules.isPositive(difference)) {
            return ignored(creditKey(controlId),
                    "IGNORÉ — le carnet n'est pas supérieur au système. Vous pouvez rejeter cet écart.");
        }
        String reference = "FC-CREDIT-" + controlId;
        FieldControlCreditPosting posting = creditRecoveryUseCase.recordFieldControlRecovery(
                new FieldControlRecoveryCommand(control.getCredit().getId(), difference, reference));
        CarnetEcartDecision decision = existing != null ? existing : baseDecision(
                CarnetEcartDomain.CREDIT,
                commercial,
                safe(control.getSystemTotalAmountPaid()),
                safe(control.getNotebookTotalAmount()),
                difference,
                CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM,
                CarnetEcartStatus.ACCEPTED,
                null);
        decision.setDomain(CarnetEcartDomain.CREDIT);
        decision.setCommercialUsername(commercial.trim());
        decision.setSystemAmount(safe(control.getSystemTotalAmountPaid()));
        decision.setNotebookAmount(safe(control.getNotebookTotalAmount()));
        decision.setDifferenceAmount(difference);
        decision.setDirection(CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM);
        decision.setStatus(CarnetEcartStatus.ACCEPTED);
        decision.setRejectionNote(null);
        decision.setDecidedBy(currentUser().getUsername());
        decision.setDecidedAt(LocalDateTime.now(clock));
        decision.setCreditFieldControlId(controlId);
        decision.setMiseReference(posting.reference());
        decision.setOperationDate(LocalDate.now(clock));
        decision.setDebtDocumentId(null);
        decision = decisionRepository.save(decision);
        if (!posting.alreadyExisted()) {
            DebtDocument debt = debtService.createFieldControlShortage(
                    commercial,
                    LocalDate.now(clock),
                    posting.cash(),
                    "CREDIT",
                    decision.getId(),
                    "Manquant carnet vente " + nullToEmpty(posting.creditReference()));
            decision.setDebtDocumentId(debt.getId());
            decisionRepository.save(decision);
            creditRecoveryUseCase.publishFieldControlCash(posting);
        }
        return success(creditKey(controlId), "Mise et manquant enregistrés", posting.cash());
    }

    private CarnetEcartOutcomeDto acceptCreditInverse(
            CreditFieldControl control, String commercial, CarnetEcartDecision existing) {
        Long controlId = control.getId();
        Credit credit = control.getCredit();
        if (credit == null || credit.getId() == null) {
            throw new CustomValidationException("La vente liée à ce contrôle est introuvable.");
        }
        double excess = Math.abs(safe(control.getDifferenceAmount()));
        List<CreditTimeline> active = creditRecoveryUseCase.listActiveRecoveriesNewestFirst(credit.getId());
        List<CarnetEcartRules.CreditRecoverySlice> slices = new ArrayList<>();
        for (CreditTimeline timeline : active) {
            slices.add(new CarnetEcartRules.CreditRecoverySlice(
                    timeline.getId(),
                    safe(timeline.getAmount()),
                    CreditRecoveryUseCase.resolveTimelineOperationDate(timeline)));
        }
        CarnetEcartRules.CreditInversePlan plan = CarnetEcartRules.planCreditInverse(slices, excess);

        CarnetEcartDecision decision = existing != null ? existing : baseDecision(
                CarnetEcartDomain.CREDIT,
                commercial,
                safe(control.getSystemTotalAmountPaid()),
                safe(control.getNotebookTotalAmount()),
                safe(control.getDifferenceAmount()),
                CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK,
                CarnetEcartStatus.ACCEPTED,
                null);
        decision.setDomain(CarnetEcartDomain.CREDIT);
        decision.setCommercialUsername(commercial.trim());
        decision.setSystemAmount(safe(control.getSystemTotalAmountPaid()));
        decision.setNotebookAmount(safe(control.getNotebookTotalAmount()));
        decision.setDifferenceAmount(safe(control.getDifferenceAmount()));
        decision.setDirection(CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK);
        decision.setStatus(CarnetEcartStatus.ACCEPTED);
        decision.setRejectionNote(null);
        decision.setDecidedBy(currentUser().getUsername());
        decision.setDecidedAt(LocalDateTime.now(clock));
        decision.setCreditFieldControlId(controlId);
        decision.setDebtDocumentId(null);
        decision.setOperationDate(LocalDate.now(clock));
        decision.setMiseReference(null);
        decision = decisionRepository.save(decision);

        Map<Long, CreditTimeline> byId = new HashMap<>();
        for (CreditTimeline timeline : active) {
            byId.put(timeline.getId(), timeline);
        }
        for (Long timelineId : plan.cancelIds()) {
            CreditTimeline before = byId.get(timelineId);
            creditRecoveryUseCase.cancelRecovery(timelineId);
            saveAlignmentRow(
                    decision.getId(),
                    credit.getId(),
                    timelineId,
                    CarnetEcartAlignmentAction.CANCELLED,
                    before != null ? safe(before.getAmount()) : 0d,
                    before != null ? before.getReference() : null,
                    before != null ? CreditRecoveryUseCase.resolveTimelineOperationDate(before) : LocalDate.now(clock),
                    commercial,
                    before != null ? safe(before.getReliquatGeneratedAmount()) : 0d,
                    before != null ? safe(before.getReliquatUsedAmount()) : 0d);
        }

        if (plan.recordedAmount() > CarnetEcartRules.MONEY_EPSILON) {
            String reference = "FC-ALIGN-" + controlId;
            CreditTimeline recorded = creditRecoveryUseCase.recordAlignmentRecovery(
                    credit.getId(), plan.recordedAmount(), reference, plan.recordedOn());
            decision.setMiseReference(recorded.getReference());
            decision.setOperationDate(plan.recordedOn() != null ? plan.recordedOn() : LocalDate.now(clock));
            decisionRepository.save(decision);
            saveAlignmentRow(
                    decision.getId(),
                    credit.getId(),
                    recorded.getId(),
                    CarnetEcartAlignmentAction.RECORDED,
                    plan.recordedAmount(),
                    recorded.getReference(),
                    plan.recordedOn() != null ? plan.recordedOn() : LocalDate.now(clock),
                    commercial,
                    0d,
                    0d);
        }

        String message;
        if (plan.cancelIds().size() == 1 && plan.recordedAmount() <= CarnetEcartRules.MONEY_EPSILON) {
            message = "Dernier recouvrement annulé pour coller au carnet";
        } else if (plan.recordedAmount() > CarnetEcartRules.MONEY_EPSILON) {
            message = "Recouvrements annulés et montant réenregistré pour coller au carnet";
        } else {
            message = "Recouvrements annulés pour coller au carnet";
        }
        return success(creditKey(controlId), message, excess);
    }

    private CarnetEcartOutcomeDto rejectCredit(Long controlId, String note) {
        CreditFieldControl control = loadLatestCredit(controlId);
        String commercial = control.getCredit() != null ? control.getCredit().getCollector() : null;
        assertCommercialKnown(commercial);
        assertCanDecide(currentUser(), commercial);
        CarnetEcartDecision existing = decisionRepository.findByCreditFieldControlId(controlId).orElse(null);
        if (existing != null && existing.getStatus() == CarnetEcartStatus.REJECTED) {
            return success(creditKey(controlId), "Déjà rejeté", existing.getDifferenceAmount());
        }
        if (existing != null && existing.getStatus() == CarnetEcartStatus.ACCEPTED) {
            throw new CustomValidationException("Cet écart a déjà été accepté.");
        }
        double difference = safe(control.getDifferenceAmount());
        if (!CarnetEcartRules.isMaterial(difference)) {
            throw new CustomValidationException("Cet écart n'est pas à traiter.");
        }
        CarnetEcartDecision decision = existing != null ? existing : baseDecision(
                CarnetEcartDomain.CREDIT,
                commercial,
                safe(control.getSystemTotalAmountPaid()),
                safe(control.getNotebookTotalAmount()),
                difference,
                difference > 0 ? CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM
                        : CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK,
                CarnetEcartStatus.REJECTED,
                note);
        decision.setDomain(CarnetEcartDomain.CREDIT);
        decision.setCommercialUsername(commercial.trim());
        decision.setSystemAmount(safe(control.getSystemTotalAmountPaid()));
        decision.setNotebookAmount(safe(control.getNotebookTotalAmount()));
        decision.setDifferenceAmount(difference);
        decision.setDirection(difference > 0 ? CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM
                : CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK);
        decision.setStatus(CarnetEcartStatus.REJECTED);
        decision.setRejectionNote(note);
        decision.setDecidedBy(currentUser().getUsername());
        decision.setDecidedAt(LocalDateTime.now(clock));
        decision.setCreditFieldControlId(controlId);
        decision.setMiseReference(null);
        decision.setDebtDocumentId(null);
        decisionRepository.save(decision);
        return success(creditKey(controlId), "Écart rejeté", difference);
    }

    /**
     * Annule un alignement vente (système &gt; carnet) accepté. Réservé à l'administrateur.
     */
    @Transactional
    public CarnetEcartOutcomeDto escalate(Long decisionId, String note) {
        User user = currentUser();
        if (!canManageAll(user) && !user.is(UserProfilConstant.RECOVERY_MANAGER)) {
            throw new CustomValidationException(
                    "Escalade réservée au chef de recouvrement, au gestionnaire ou à l'administrateur.");
        }
        CarnetEcartDecision decision = decisionRepository.findById(decisionId)
                .orElseThrow(() -> new ResourceNotFoundException("Décision d'écart introuvable : " + decisionId));
        if (decision.getStatus() != CarnetEcartStatus.REJECTED) {
            throw new CustomValidationException("Seul un écart rejeté peut être escaladé au gestionnaire.");
        }
        if (isRecoveryManagerOnly(user)) {
            String observedBy = resolveDecisionObserver(decision);
            if (observedBy == null || !observedBy.equalsIgnoreCase(user.getUsername())) {
                throw new CustomValidationException("Vous ne pouvez escalader que vos propres constats d'écart.");
            }
        }
        decision.setEscalated(true);
        decision.setEscalatedAt(LocalDateTime.now(clock));
        decision.setEscalatedBy(user.getUsername());
        decision.setEscalationNote(StringUtils.hasText(note) ? note.trim() : null);
        decisionRepository.save(decision);
        String key = decision.getDomain() == CarnetEcartDomain.CREDIT
                ? creditKey(decision.getCreditFieldControlId())
                : tontineKey(decision.getTontineFieldControlId(), decision.getCommercialUsername());
        return CarnetEcartOutcomeDto.builder()
                .key(key)
                .amount(decision.getDifferenceAmount())
                .message("Écart escaladé au gestionnaire.")
                .build();
    }

    private String resolveDecisionObserver(CarnetEcartDecision decision) {
        if (decision.getDomain() == CarnetEcartDomain.CREDIT && decision.getCreditFieldControlId() != null) {
            return creditFieldControlRepository.findById(decision.getCreditFieldControlId())
                    .map(CreditFieldControl::getObservedBy)
                    .orElse(null);
        }
        if (decision.getDomain() == CarnetEcartDomain.TONTINE && decision.getTontineFieldControlId() != null) {
            return tontineFieldControlRepository.findById(decision.getTontineFieldControlId())
                    .map(TontineMemberFieldControl::getObservedBy)
                    .orElse(null);
        }
        return null;
    }

    @Transactional
    public CarnetEcartOutcomeDto revert(Long decisionId) {
        User user = currentUser();
        assertCanRevert(user);
        CarnetEcartDecision decision = decisionRepository.findById(decisionId)
                .orElseThrow(() -> new ResourceNotFoundException("Décision introuvable."));
        if (decision.getStatus() == CarnetEcartStatus.REVERTED) {
            return success(creditKey(decision.getCreditFieldControlId()), "Déjà revenu en arrière",
                    decision.getDifferenceAmount());
        }
        if (decision.getStatus() != CarnetEcartStatus.ACCEPTED
                || decision.getDirection() != CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK
                || decision.getDomain() != CarnetEcartDomain.CREDIT) {
            throw new CustomValidationException(
                    "Seul un alignement vente accepté (système supérieur au carnet) peut être annulé.");
        }
        List<CarnetEcartCreditAlignment> rows =
                alignmentRepository.findByDecisionIdAndRevertedAtIsNullOrderByIdAsc(decisionId);
        if (rows.isEmpty()) {
            throw new CustomValidationException("Aucun historique d'alignement actif pour cette décision.");
        }
        Long creditId = rows.get(0).getCreditId();
        assertNoNewerRecovery(creditId, decision.getDecidedAt(), rows);

        for (CarnetEcartCreditAlignment row : rows) {
            if (row.getAction() == CarnetEcartAlignmentAction.RECORDED) {
                creditRecoveryUseCase.cancelRecovery(row.getTimelineId());
            }
        }
        for (int i = rows.size() - 1; i >= 0; i--) {
            CarnetEcartCreditAlignment row = rows.get(i);
            if (row.getAction() == CarnetEcartAlignmentAction.CANCELLED) {
                creditRecoveryUseCase.restoreRecovery(row.getTimelineId());
            }
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String username = user.getUsername();
        for (CarnetEcartCreditAlignment row : rows) {
            row.setRevertedAt(now);
            row.setRevertedBy(username);
            alignmentRepository.save(row);
        }
        decision.setStatus(CarnetEcartStatus.REVERTED);
        decisionRepository.save(decision);
        return success(creditKey(decision.getCreditFieldControlId()),
                "Alignement annulé : les recouvrements ont été rétablis",
                Math.abs(safe(decision.getDifferenceAmount())));
    }

    private void assertNoNewerRecovery(
            Long creditId, LocalDateTime decidedAt, List<CarnetEcartCreditAlignment> rows) {
        java.util.Set<Long> alignmentTimelineIds = new java.util.HashSet<>();
        for (CarnetEcartCreditAlignment row : rows) {
            alignmentTimelineIds.add(row.getTimelineId());
        }
        List<CreditTimeline> active = creditRecoveryUseCase.listActiveRecoveriesNewestFirst(creditId);
        for (CreditTimeline timeline : active) {
            if (alignmentTimelineIds.contains(timeline.getId())) {
                continue;
            }
            LocalDateTime created = timeline.getCreatedDate();
            if (created != null && decidedAt != null && created.isAfter(decidedAt)) {
                throw new CustomValidationException(
                        "Un recouvrement a été saisi après l'alignement. Annulez-le d'abord.");
            }
        }
    }

    private void saveAlignmentRow(
            Long decisionId,
            Long creditId,
            Long timelineId,
            CarnetEcartAlignmentAction action,
            double amount,
            String reference,
            LocalDate operationDate,
            String commercial,
            double generated,
            double used) {
        CarnetEcartCreditAlignment row = new CarnetEcartCreditAlignment();
        row.setDecisionId(decisionId);
        row.setCreditId(creditId);
        row.setTimelineId(timelineId);
        row.setAction(action);
        row.setAmount(amount);
        row.setReference(reference);
        row.setOperationDate(operationDate);
        row.setCommercialUsername(commercial.trim());
        row.setReliquatGeneratedAmount(generated);
        row.setReliquatUsedAmount(used);
        alignmentRepository.save(row);
    }

    private void assertCanRevert(User user) {
        if (user.is(UserProfilConstant.ADMIN) || user.is(UserProfilConstant.SU)) {
            return;
        }
        throw new CustomValidationException("Seul un administrateur peut revenir en arrière sur un alignement.");
    }

    private CarnetEcartOutcomeDto acceptTontine(Long controlId, String commercial) {
        TontineMemberFieldControl control = loadLatestTontine(controlId);
        List<TontineMemberFieldControlLine> lines = linesFor(control, commercial);
        if (!StringUtils.hasText(commercial)) {
            throw new CustomValidationException(
                    "Le commercial de ces lignes n'est pas identifié. L'écart ne peut pas être accepté.");
        }
        assertCanDecide(currentUser(), commercial);
        List<TontineMemberFieldControlLine> positive = new ArrayList<>();
        List<TontineMemberFieldControlLine> negative = new ArrayList<>();
        boolean already = false;
        for (TontineMemberFieldControlLine line : lines) {
            double difference = safe(line.getDifferenceAmount());
            CarnetEcartDecision existing = decisionRepository.findByTontineLineId(line.getId()).orElse(null);
            if (existing != null) {
                if (existing.getStatus() == CarnetEcartStatus.ACCEPTED) {
                    already = true;
                }
                continue;
            }
            if (CarnetEcartRules.isPositive(difference)) {
                positive.add(line);
            } else if (CarnetEcartRules.isNegative(difference)) {
                negative.add(line);
            }
        }
        if (positive.isEmpty() && negative.isEmpty()) {
            if (already) {
                return success(tontineKey(controlId, commercial), "Déjà accepté", null);
            }
            throw new CustomValidationException("Aucune ligne à accepter pour ce commercial.");
        }
        Long memberId = control.getTontineMember().getId();
        String acceptanceNote = prepareFieldControlAdjustments(control.getTontineMember(), memberId, positive, negative);
        for (TontineMemberFieldControlLine line : negative) {
            double excess = -safe(line.getDifferenceAmount());
            tontineService.reduceFieldControlExcess(
                    memberId, commercial, line.getYear(), line.getMonth(), excess, snapshotAt(control));
            CarnetEcartDecision decision = baseDecision(
                    CarnetEcartDomain.TONTINE,
                    commercial,
                    safe(line.getSystemAmount()),
                    safe(line.getNotebookAmount()),
                    safe(line.getDifferenceAmount()),
                    CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK,
                    CarnetEcartStatus.ACCEPTED,
                    null);
            decision.setTontineFieldControlId(controlId);
            decision.setTontineLineId(line.getId());
            decision.setMiseReference("ANNULE-" + line.getId());
            decision.setOperationDate(CarnetEcartRules.tontineOperationDate(
                    line.getYear(), line.getMonth(), LocalDate.now(clock)));
            decisionRepository.save(decision);
        }
        double added = 0d;
        List<FieldControlTontinePosting> toPublish = new ArrayList<>();
        for (TontineMemberFieldControlLine line : positive) {
            LocalDate operationDate = CarnetEcartRules.tontineOperationDate(
                    line.getYear(), line.getMonth(), LocalDate.now(clock));
            String reference = "FC-TONTINE-" + line.getId();
            double difference = safe(line.getDifferenceAmount());
            FieldControlTontinePosting posting = tontineService.recordFieldControlCollection(
                    memberId, difference, operationDate, commercial, reference);
            CarnetEcartDecision decision = baseDecision(
                    CarnetEcartDomain.TONTINE,
                    commercial,
                    safe(line.getSystemAmount()),
                    safe(line.getNotebookAmount()),
                    difference,
                    CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM,
                    CarnetEcartStatus.ACCEPTED,
                    null);
            decision.setTontineFieldControlId(controlId);
            decision.setTontineLineId(line.getId());
            decision.setMiseReference(posting.reference());
            decision.setOperationDate(posting.operationDate());
            decision = decisionRepository.save(decision);
            if (!posting.alreadyExisted()) {
                DebtDocument debt = debtService.createFieldControlShortage(
                        commercial,
                        posting.operationDate(),
                        posting.amount(),
                        "TONTINE",
                        decision.getId(),
                        "Manquant carnet tontine " + line.getMonth() + "/" + line.getYear());
                decision.setDebtDocumentId(debt.getId());
                decisionRepository.save(decision);
                toPublish.add(posting);
                added += posting.amount();
            }
        }
        for (FieldControlTontinePosting posting : toPublish) {
            tontineService.publishFieldControlCollection(posting);
        }
        String message;
        if (!positive.isEmpty() && !negative.isEmpty()) {
            message = "Carnet recalé : mois en trop annulés, mises manquantes enregistrées";
        } else if (!positive.isEmpty()) {
            message = "Mises et manquants enregistrés";
        } else {
            message = "Mois en trop annulés";
        }
        if (StringUtils.hasText(acceptanceNote)) {
            message = message + acceptanceNote;
        }
        return success(tontineKey(controlId, commercial), message, added);
    }

    /**
     * Recule l'adhésion si un mois positif est antérieur à la participation, puis
     * pose les mises déclarées du plus ancien au plus récent. Même transaction que l'acceptation.
     */
    private String prepareFieldControlAdjustments(
            TontineMember member,
            Long memberId,
            List<TontineMemberFieldControlLine> positive,
            List<TontineMemberFieldControlLine> negative) {
        if (positive.isEmpty() && negative.isEmpty()) {
            return "";
        }
        List<TontineMemberFieldControlLine> ordered = positive.stream()
                .sorted(Comparator.comparing(TontineMemberFieldControlLine::getYear)
                        .thenComparing(TontineMemberFieldControlLine::getMonth))
                .toList();
        LocalDate today = LocalDate.now(clock);
        List<YearMonth> months = ordered.stream()
                .map(line -> YearMonth.of(line.getYear(), line.getMonth()))
                .toList();
        LocalDate sessionStart = member != null && member.getTontineSession() != null
                ? member.getTontineSession().getStartDate()
                : null;
        LocalDate moveTo = positive.isEmpty() ? null : CarnetEcartRules.fieldControlAdhesionMove(
                tontineService.participationStart(member), months, today, sessionStart);
        StringBuilder note = new StringBuilder();
        if (moveTo != null) {
            tontineService.alignAdhesionForFieldControl(memberId, moveTo);
            note.append(" Adhésion reculée au ").append(FR_DATE.format(moveTo)).append('.');
        }
        List<String> stakes = new ArrayList<>();
        List<TontineMemberFieldControlLine> stakeLines = java.util.stream.Stream.concat(positive.stream(), negative.stream())
                .sorted(Comparator.comparing(TontineMemberFieldControlLine::getYear)
                        .thenComparing(TontineMemberFieldControlLine::getMonth))
                .toList();
        for (TontineMemberFieldControlLine line : stakeLines) {
            Double declared = line.getDeclaredDailyAmount();
            if (declared == null || declared <= 0d) {
                continue;
            }
            tontineService.correctFieldControlMonthStake(
                    memberId, LocalDate.of(line.getYear(), line.getMonth(), 1), declared);
            stakes.add(line.getMonth() + "/" + line.getYear());
        }
        if (!stakes.isEmpty()) {
            note.append(" Mise enregistrée pour ").append(String.join(", ", stakes)).append('.');
        }
        return note.toString();
    }

    private CarnetEcartOutcomeDto rejectTontine(Long controlId, String commercial, String note) {
        TontineMemberFieldControl control = loadLatestTontine(controlId);
        List<TontineMemberFieldControlLine> lines = linesFor(control, commercial);
        if (StringUtils.hasText(commercial)) {
            assertCanDecide(currentUser(), commercial);
        } else if (!canManageAll(currentUser())) {
            throw new CustomValidationException("Le commercial de ces lignes n'est pas identifié.");
        }
        int rejected = 0;
        for (TontineMemberFieldControlLine line : lines) {
            double difference = safe(line.getDifferenceAmount());
            if (!CarnetEcartRules.isMaterial(difference)) {
                continue;
            }
            CarnetEcartDecision existing = decisionRepository.findByTontineLineId(line.getId()).orElse(null);
            if (existing != null) {
                continue;
            }
            String lineCommercial = StringUtils.hasText(line.getCommercialUsername())
                    ? line.getCommercialUsername().trim()
                    : "";
            CarnetEcartDecision decision = baseDecision(
                    CarnetEcartDomain.TONTINE,
                    StringUtils.hasText(lineCommercial) ? lineCommercial : "inconnu",
                    safe(line.getSystemAmount()),
                    safe(line.getNotebookAmount()),
                    difference,
                    difference > 0 ? CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM
                            : CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK,
                    CarnetEcartStatus.REJECTED,
                    note);
            decision.setTontineFieldControlId(controlId);
            decision.setTontineLineId(line.getId());
            decisionRepository.save(decision);
            rejected++;
        }
        if (rejected == 0) {
            return success(tontineKey(controlId, commercial), "Déjà traité", null);
        }
        return success(tontineKey(controlId, commercial), "Écart rejeté", null);
    }

    private List<CarnetEcartItemDto> listCredits(String commercial) {
        List<CreditFieldControl> controls = dedupeCredits(
                creditFieldControlRepository.findLatestEcarts(blankToNull(commercial)));
        if (controls.isEmpty()) {
            return List.of();
        }
        Map<Long, CarnetEcartDecision> decisions = new HashMap<>();
        decisionRepository.findByCreditFieldControlIdIn(controls.stream().map(CreditFieldControl::getId).toList())
                .forEach(decision -> decisions.put(decision.getCreditFieldControlId(), decision));
        List<CarnetEcartItemDto> items = new ArrayList<>();
        for (CreditFieldControl control : controls) {
            double difference = safe(control.getDifferenceAmount());
            if (!CarnetEcartRules.isMaterial(difference)) {
                continue;
            }
            Credit credit = control.getCredit();
            String collector = credit != null ? credit.getCollector() : null;
            CarnetEcartDecision decision = decisions.get(control.getId());
            CarnetEcartStatus status = effectiveStatus(decision);
            boolean positive = CarnetEcartRules.isPositive(difference);
            double acceptable = status == CarnetEcartStatus.PENDING && positive ? difference : 0d;
            double inverse = status == CarnetEcartStatus.PENDING && !positive ? Math.abs(difference) : 0d;
            String clientName = credit != null && credit.getClient() != null
                    ? credit.getClient().getFullName() : null;
            items.add(CarnetEcartItemDto.builder()
                    .key(creditKey(control.getId()))
                    .domain(CarnetEcartDomain.CREDIT)
                    .controlId(control.getId())
                    .decisionId(decision != null && status != CarnetEcartStatus.PENDING ? decision.getId() : null)
                    .commercialUsername(collector)
                    .clientName(clientName)
                    .subjectReference(credit != null ? credit.getReference() : null)
                    .observedAt(control.getObservedAt())
                    .observedBy(control.getObservedBy())
                    .systemAmount(safe(control.getSystemTotalAmountPaid()))
                    .notebookAmount(safe(control.getNotebookTotalAmount()))
                    .differenceAmount(difference)
                    .direction(positive
                            ? CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM
                            : CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK)
                    .status(status)
                    .acceptableAmount(acceptable)
                    .pendingInverseAmount(inverse)
                    .commercialKnown(StringUtils.hasText(collector))
                    .months(List.of())
                    .rejectionNote(decision != null ? decision.getRejectionNote() : null)
                    .escalated(decision != null && decision.isEscalated())
                    .escalatedAt(decision != null ? decision.getEscalatedAt() : null)
                    .escalatedBy(decision != null ? decision.getEscalatedBy() : null)
                    .escalationNote(decision != null ? decision.getEscalationNote() : null)
                    .build());
        }
        return items;
    }

    private static CarnetEcartStatus effectiveStatus(CarnetEcartDecision decision) {
        if (decision == null || decision.getStatus() == CarnetEcartStatus.REVERTED) {
            return CarnetEcartStatus.PENDING;
        }
        return decision.getStatus();
    }

    private List<CarnetEcartItemDto> listTontines(String commercial) {
        List<TontineMemberFieldControl> controls = dedupeTontines(tontineFieldControlRepository.findLatestEcarts());
        List<Long> lineIds = controls.stream()
                .flatMap(control -> control.getLines().stream())
                .map(TontineMemberFieldControlLine::getId)
                .filter(Objects::nonNull)
                .toList();
        Map<Long, CarnetEcartDecision> decisions = new HashMap<>();
        if (!lineIds.isEmpty()) {
            decisionRepository.findByTontineLineIdIn(lineIds)
                    .forEach(decision -> decisions.put(decision.getTontineLineId(), decision));
        }
        List<CarnetEcartItemDto> items = new ArrayList<>();
        for (TontineMemberFieldControl control : controls) {
            Map<String, List<TontineMemberFieldControlLine>> byCommercial = new LinkedHashMap<>();
            for (TontineMemberFieldControlLine line : control.getLines()) {
                if (!CarnetEcartRules.isMaterial(safe(line.getDifferenceAmount()))) {
                    continue;
                }
                String key = line.getCommercialUsername() == null ? "" : line.getCommercialUsername().trim();
                byCommercial.computeIfAbsent(key, ignored -> new ArrayList<>()).add(line);
            }
            TontineMember member = control.getTontineMember();
            String clientName = member != null && member.getClient() != null
                    ? member.getClient().getFullName() : null;
            for (Map.Entry<String, List<TontineMemberFieldControlLine>> entry : byCommercial.entrySet()) {
                if (commercial != null && !entry.getKey().equalsIgnoreCase(commercial)) {
                    continue;
                }
                items.add(toTontineItem(control, entry.getKey(), entry.getValue(), decisions, clientName));
            }
        }
        return items;
    }

    private CarnetEcartItemDto toTontineItem(
            TontineMemberFieldControl control,
            String commercial,
            List<TontineMemberFieldControlLine> lines,
            Map<Long, CarnetEcartDecision> decisions,
            String clientName) {
        double system = 0d;
        double notebook = 0d;
        double acceptable = 0d;
        double inverse = 0d;
        boolean anyAccepted = false;
        boolean anyRejected = false;
        List<CarnetEcartMonthDto> months = new ArrayList<>();
        for (TontineMemberFieldControlLine line : lines) {
            double difference = safe(line.getDifferenceAmount());
            system += safe(line.getSystemAmount());
            notebook += safe(line.getNotebookAmount());
            CarnetEcartDecision decision = decisions.get(line.getId());
            CarnetEcartStatus lineStatus = effectiveStatus(decision);
            if (lineStatus == CarnetEcartStatus.PENDING && CarnetEcartRules.isPositive(difference)) {
                acceptable += difference;
            } else if (lineStatus == CarnetEcartStatus.PENDING && CarnetEcartRules.isNegative(difference)) {
                inverse += Math.abs(difference);
            } else if (lineStatus == CarnetEcartStatus.ACCEPTED) {
                anyAccepted = true;
            } else if (lineStatus == CarnetEcartStatus.REJECTED) {
                anyRejected = true;
            }
            months.add(CarnetEcartMonthDto.builder()
                    .lineId(line.getId())
                    .year(line.getYear())
                    .month(line.getMonth())
                    .systemAmount(safe(line.getSystemAmount()))
                    .notebookAmount(safe(line.getNotebookAmount()))
                    .differenceAmount(difference)
                    .status(lineStatus)
                    .declaredDailyAmount(line.getDeclaredDailyAmount())
                    .build());
        }
        LocalDate adhesionWillMoveTo = previewAdhesionMove(control.getTontineMember(), lines, decisions);
        CarnetEcartStatus status;
        CarnetEcartDirection direction;
        if (acceptable > 0d && inverse > 0d) {
            status = CarnetEcartStatus.PENDING;
            direction = CarnetEcartDirection.MIXED;
        } else if (acceptable > 0d) {
            status = CarnetEcartStatus.PENDING;
            direction = CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM;
        } else if (inverse > 0d) {
            status = CarnetEcartStatus.PENDING;
            direction = CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK;
        } else if (anyAccepted) {
            status = CarnetEcartStatus.ACCEPTED;
            direction = CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM;
        } else if (anyRejected) {
            status = CarnetEcartStatus.REJECTED;
            direction = CarnetEcartDirection.SYSTEM_ABOVE_NOTEBOOK;
        } else {
            status = CarnetEcartStatus.PENDING;
            direction = CarnetEcartDirection.NOTEBOOK_ABOVE_SYSTEM;
        }
        CarnetEcartDecision representativeDecision = null;
        for (TontineMemberFieldControlLine line : lines) {
            CarnetEcartDecision decision = decisions.get(line.getId());
            if (decision != null && effectiveStatus(decision) != CarnetEcartStatus.PENDING) {
                representativeDecision = decision;
                break;
            }
        }
        Long decisionId = representativeDecision != null ? representativeDecision.getId() : null;
        return CarnetEcartItemDto.builder()
                .key(tontineKey(control.getId(), commercial))
                .domain(CarnetEcartDomain.TONTINE)
                .controlId(control.getId())
                .decisionId(decisionId)
                .commercialUsername(StringUtils.hasText(commercial) ? commercial : null)
                .clientName(clientName)
                .subjectReference(control.getTontineMember() != null
                        ? "Membre " + control.getTontineMember().getId() : null)
                .observedAt(control.getObservedAt())
                .observedBy(control.getObservedBy())
                .systemAmount(system)
                .notebookAmount(notebook)
                .differenceAmount(notebook - system)
                .direction(direction)
                .status(status)
                .acceptableAmount(acceptable)
                .pendingInverseAmount(inverse)
                .commercialKnown(StringUtils.hasText(commercial))
                .months(months)
                .adhesionWillMoveTo(adhesionWillMoveTo)
                .rejectionNote(representativeDecision != null ? representativeDecision.getRejectionNote() : null)
                .escalated(representativeDecision != null && representativeDecision.isEscalated())
                .escalatedAt(representativeDecision != null ? representativeDecision.getEscalatedAt() : null)
                .escalatedBy(representativeDecision != null ? representativeDecision.getEscalatedBy() : null)
                .escalationNote(representativeDecision != null ? representativeDecision.getEscalationNote() : null)
                .build();
    }

    private LocalDate previewAdhesionMove(
            TontineMember member,
            List<TontineMemberFieldControlLine> lines,
            Map<Long, CarnetEcartDecision> decisions) {
        List<YearMonth> pending = new ArrayList<>();
        for (TontineMemberFieldControlLine line : lines) {
            CarnetEcartDecision decision = decisions.get(line.getId());
            if (decision != null || !CarnetEcartRules.isPositive(safe(line.getDifferenceAmount()))) {
                continue;
            }
            if (line.getYear() == null || line.getMonth() == null) {
                continue;
            }
            pending.add(YearMonth.of(line.getYear(), line.getMonth()));
        }
        if (pending.isEmpty() || member == null) {
            return null;
        }
        LocalDate sessionStart = member.getTontineSession() != null
                ? member.getTontineSession().getStartDate()
                : null;
        try {
            return CarnetEcartRules.fieldControlAdhesionMove(
                    tontineService.participationStart(member), pending, LocalDate.now(clock), sessionStart);
        } catch (CustomValidationException ex) {
            return null;
        }
    }

    private CreditFieldControl loadLatestCredit(Long controlId) {
        CreditFieldControl control = creditFieldControlRepository.findById(controlId)
                .orElseThrow(() -> new ResourceNotFoundException("credit.field.control.not.found"));
        Long creditId = control.getCredit() != null ? control.getCredit().getId() : null;
        CreditFieldControl latest = creditFieldControlRepository
                .findFirstByCredit_idAndStateOrderByObservedAtDesc(
                        creditId, com.optimize.common.entities.enums.State.ENABLED)
                .orElse(control);
        if (!Objects.equals(latest.getId(), control.getId())) {
            throw new CustomValidationException("Un contrôle plus récent existe pour cette vente.");
        }
        return control;
    }

    private TontineMemberFieldControl loadLatestTontine(Long controlId) {
        TontineMemberFieldControl control = tontineFieldControlRepository.findById(controlId)
                .orElseThrow(() -> new ResourceNotFoundException("tontine.member.field.control.not.found"));
        Long memberId = control.getTontineMember() != null ? control.getTontineMember().getId() : null;
        TontineMemberFieldControl latest = tontineFieldControlRepository
                .findFirstByTontineMember_idAndStateOrderByObservedAtDesc(
                        memberId, com.optimize.common.entities.enums.State.ENABLED)
                .orElse(control);
        if (!Objects.equals(latest.getId(), control.getId())) {
            throw new CustomValidationException("Un contrôle plus récent existe pour ce membre.");
        }
        if (control.getLines() == null || control.getLines().isEmpty()) {
            control = tontineFieldControlRepository.findById(controlId).orElse(control);
        }
        return control;
    }

    /**
     * Instant où le contrôle a figé le montant système (création ou dernière réécriture).
     * Les opérations enregistrées après n'en font pas partie.
     */
    static LocalDateTime snapshotAt(TontineMemberFieldControl control) {
        LocalDateTime created = control.getCreatedDate();
        LocalDateTime modified = control.getLastModifiedDate();
        if (created == null) {
            return modified;
        }
        return modified != null && modified.isAfter(created) ? modified : created;
    }

    private List<TontineMemberFieldControlLine> linesFor(TontineMemberFieldControl control, String commercial) {
        String expected = commercial == null ? "" : commercial;
        return control.getLines().stream()
                .filter(line -> {
                    String lineCommercial = line.getCommercialUsername() == null
                            ? "" : line.getCommercialUsername().trim();
                    return lineCommercial.equalsIgnoreCase(expected);
                })
                .toList();
    }

    private CarnetEcartDecision baseDecision(
            CarnetEcartDomain domain,
            String commercial,
            double system,
            double notebook,
            double difference,
            CarnetEcartDirection direction,
            CarnetEcartStatus status,
            String note) {
        CarnetEcartDecision decision = new CarnetEcartDecision();
        decision.setDomain(domain);
        decision.setCommercialUsername(commercial.trim());
        decision.setSystemAmount(system);
        decision.setNotebookAmount(notebook);
        decision.setDifferenceAmount(difference);
        decision.setDirection(direction);
        decision.setStatus(status);
        decision.setRejectionNote(note);
        decision.setDecidedBy(currentUser().getUsername());
        decision.setDecidedAt(LocalDateTime.now(clock));
        return decision;
    }

    private static boolean matchesQueue(CarnetEcartItemDto item, String queue) {
        return switch (queue) {
            case "ALL" -> true;
            case "INVERSE" -> item.getStatus() == CarnetEcartStatus.PENDING
                    && item.getAcceptableAmount() <= 0d
                    && item.getPendingInverseAmount() > 0d;
            case "ACCEPTED" -> item.getStatus() == CarnetEcartStatus.ACCEPTED;
            case "REJECTED" -> item.getStatus() == CarnetEcartStatus.REJECTED;
            case "ESCALATED" -> item.getStatus() == CarnetEcartStatus.REJECTED && item.isEscalated();
            default -> item.getStatus() == CarnetEcartStatus.PENDING && item.getAcceptableAmount() > 0d;
        };
    }

    private List<CreditFieldControl> dedupeCredits(List<CreditFieldControl> controls) {
        Map<Long, CreditFieldControl> byCredit = new HashMap<>();
        for (CreditFieldControl control : controls) {
            if (control.getCredit() == null || control.getCredit().getId() == null) {
                continue;
            }
            byCredit.merge(control.getCredit().getId(), control, (left, right) ->
                    left.getId() >= right.getId() ? left : right);
        }
        return new ArrayList<>(byCredit.values());
    }

    private List<TontineMemberFieldControl> dedupeTontines(List<TontineMemberFieldControl> controls) {
        Map<Long, TontineMemberFieldControl> byMember = new HashMap<>();
        for (TontineMemberFieldControl control : controls) {
            if (control.getTontineMember() == null || control.getTontineMember().getId() == null) {
                continue;
            }
            byMember.merge(control.getTontineMember().getId(), control, (left, right) ->
                    left.getId() >= right.getId() ? left : right);
        }
        return new ArrayList<>(byMember.values());
    }

    private void assertCommercialKnown(String commercial) {
        if (!StringUtils.hasText(commercial)) {
            throw new CustomValidationException("Le commercial de cette vente n'est pas identifié.");
        }
    }

    private void assertCanAccess(User user) {
        if (canManageAll(user)
                || user.is(UserProfilConstant.PROMOTER)
                || user.is(UserProfilConstant.RECOVERY_MANAGER)) {
            return;
        }
        throw new CustomValidationException(
                "Accès réservé au commercial, au chef de recouvrement, au gestionnaire ou à l'administrateur.");
    }

    private boolean isRecoveryManagerOnly(User user) {
        return user.is(UserProfilConstant.RECOVERY_MANAGER) && !canManageAll(user);
    }

    private void assertCanDecide(User user, String commercial) {
        if (canManageAll(user)) {
            return;
        }
        if (user.is(UserProfilConstant.PROMOTER)
                && user.getUsername() != null
                && user.getUsername().equalsIgnoreCase(commercial)) {
            return;
        }
        throw new CustomValidationException("Vous ne pouvez traiter que vos propres écarts.");
    }

    private boolean canManageAll(User user) {
        return user.is(UserProfilConstant.ADMIN)
                || user.is(UserProfilConstant.GESTIONNAIRE)
                || user.is(UserProfilConstant.SU);
    }

    private String scopeCommercial(User user, String requested) {
        if (!canManageAll(user)) {
            return user.getUsername();
        }
        return blankToNull(requested);
    }

    private User currentUser() {
        User user = userService.getCurrentUser();
        if (user == null) {
            throw new CustomValidationException("Utilisateur non authentifié.");
        }
        return user;
    }

    private TransactionTemplate newTransaction() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private static ParsedKey parse(String key) {
        if (!StringUtils.hasText(key)) {
            throw new CustomValidationException("Clé d'écart manquante.");
        }
        if (key.startsWith("CREDIT|")) {
            return new ParsedKey(CarnetEcartDomain.CREDIT, Long.parseLong(key.substring("CREDIT|".length())), null);
        }
        if (key.startsWith("TONTINE|")) {
            String rest = key.substring("TONTINE|".length());
            int separator = rest.indexOf('|');
            if (separator < 0) {
                throw new CustomValidationException("Clé d'écart tontine invalide.");
            }
            long controlId = Long.parseLong(rest.substring(0, separator));
            return new ParsedKey(CarnetEcartDomain.TONTINE, controlId, rest.substring(separator + 1));
        }
        throw new CustomValidationException("Clé d'écart invalide.");
    }

    private static String creditKey(Long controlId) {
        return "CREDIT|" + controlId;
    }

    private static String tontineKey(Long controlId, String commercial) {
        return "TONTINE|" + controlId + "|" + (commercial == null ? "" : commercial);
    }

    private static CarnetEcartOutcomeDto success(String key, String message, Double amount) {
        return CarnetEcartOutcomeDto.builder().key(key).message(message).amount(amount).build();
    }

    private static CarnetEcartOutcomeDto ignored(String key, String message) {
        return CarnetEcartOutcomeDto.builder().key(key).message(message).build();
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static double safe(Double value) {
        return value == null ? 0d : value;
    }

    private static String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        return StringUtils.hasText(message) ? message : "Le traitement de cet écart a échoué.";
    }

    private record ParsedKey(CarnetEcartDomain domain, Long controlId, String commercial) {
    }
}
