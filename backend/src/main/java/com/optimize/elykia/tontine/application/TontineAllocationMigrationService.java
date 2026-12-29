package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.event.ParameterUpdatedEvent;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRun;
import com.optimize.elykia.tontine.domain.TontineMemberAllocationSnapshot;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionKind;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRunStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineAllocationMigrationRunRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberAllocationSnapshotRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.domain.TontineAllocationPolicy;
import com.optimize.elykia.tontine.domain.TontineAllocationPolicyResolver;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationFailure;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineAllocationMigrationFailureRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
public class TontineAllocationMigrationService {

    private static final int BATCH_SIZE = 50;
    private static final int MAX_DETAIL_LENGTH = 4_000;
    private static final int MAX_MESSAGE_LENGTH = 2_000;

    private final TontineAllocationMigrationRunRepository runRepository;
    private final TontineAllocationMigrationFailureRepository failureRepository;
    private final TontineMemberAllocationSnapshotRepository snapshotRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineCollectionRepository collectionRepository;
    private final TontineSessionRepository sessionRepository;
    private final TontineAllocationPolicyResolver policyResolver;
    private final TontineAvailableContributionAdjuster availableContributionAdjuster;
    private final TontineAllocationMigrationJobRunner jobRunner;
    private final PlatformTransactionManager transactionManager;

    public boolean isMigrationRunning() {
        return runRepository.findLatestByStatusIn(List.of(
                        TontineAllocationMigrationRunStatus.PENDING,
                        TontineAllocationMigrationRunStatus.RUNNING))
                .isPresent();
    }

    public void assertWritesAllowed() {
        if (isMigrationRunning() || cutoverBlocksWrites()) {
            throw new CustomValidationException(
                    "Recalcul des parts société en cours. Les opérations tontine sont temporairement suspendues.");
        }
    }

    private boolean cutoverBlocksWrites() {
        if (parameterService == null) {
            return false;
        }
        String marker = parameterService.getValue(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER);
        if (marker == null || marker.isBlank()) {
            return false;
        }
        String normalized = marker.trim().toUpperCase();
        return !TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER_DONE.equals(normalized);
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.optimize.common.securities.service.ParameterService parameterService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onParameterUpdated(ParameterUpdatedEvent event) {
        if (!TontineParameterConstant.SOCIETY_SHARE_VERSION.equals(event.getKey())) {
            return;
        }
        if (Objects.equals(event.getOldValue(), event.getNewValue())) {
            return;
        }
        String fromVersion = normalizeVersion(event.getOldValue());
        String toVersion = normalizeVersion(event.getNewValue());
        if (fromVersion.equals(toVersion)) {
            return;
        }
        if (isMigrationRunning()) {
            // Pas perdue : à la fin du run en cours, runFollowUpIfVersionChanged relance vers la version courante.
            log.info("Bascule {} -> {} mise en file : un recalcul est déjà en cours", fromVersion, toVersion);
            return;
        }
        try {
            startMigration(fromVersion, toVersion, "system");
        } catch (Exception e) {
            log.error("Impossible de démarrer la migration allocation tontine {} -> {}", fromVersion, toVersion, e);
            recordStartFailure(fromVersion, toVersion, "system", e);
        }
    }

    /** Trace dans l'historique un recalcul qui n'a pas pu démarrer, pour qu'il soit visible dans la page d'administration. */
    void recordStartFailure(String fromVersion, String toVersion, String triggeredBy, Exception cause) {
        try {
            requiresNew().executeWithoutResult(status -> {
                TontineAllocationMigrationRun failed = new TontineAllocationMigrationRun();
                failed.setSessionId(findCurrentAnnualSession(LocalDate.now().getYear())
                        .map(TontineSession::getId).orElse(0L));
                failed.setFromVersion(fromVersion);
                failed.setToVersion(toVersion);
                failed.setStatus(TontineAllocationMigrationRunStatus.FAILED);
                failed.setTriggeredBy(triggeredBy);
                failed.setStartedAt(LocalDateTime.now());
                failed.setFinishedAt(LocalDateTime.now());
                failed.setErrorMessage(truncate("Démarrage impossible : "
                        + (cause.getMessage() != null ? cause.getMessage() : cause.getClass().getName()),
                        MAX_MESSAGE_LENGTH));
                runRepository.saveAndFlush(failed);
            });
        } catch (Exception secondary) {
            log.error("Impossible d'enregistrer l'échec de démarrage de la migration allocation tontine", secondary);
        }
    }

    /**
     * Crée le run dans sa propre transaction (commitée avant le lancement du job asynchrone, qui doit le relire),
     * puis lance le job. Volontairement non {@code @Transactional} : appelée depuis un listener AFTER_COMMIT,
     * aucune transaction n'est active et Hibernate différerait l'INSERT (id nul, rien en base).
     */
    public TontineAllocationMigrationRun startMigration(String fromVersion, String toVersion, String triggeredBy) {
        if (isMigrationRunning()) {
            throw new CustomValidationException("Un recalcul de parts société est déjà en cours.");
        }

        TontineAllocationMigrationRun run = requiresNew().execute(status -> {
            TontineSession session = resolveActiveSession();
            long totalMembers = memberRepository.countEnabledBySessionId(session.getId());

            TontineAllocationMigrationRun created = new TontineAllocationMigrationRun();
            created.setSessionId(session.getId());
            created.setFromVersion(fromVersion);
            created.setToVersion(toVersion);
            created.setStatus(TontineAllocationMigrationRunStatus.PENDING);
            created.setTriggeredBy(triggeredBy);
            created.setTotalMembers((int) totalMembers);
            created.setProcessedMembers(0);
            created.setFailedMembers(0);
            created.setLastProcessedMemberId(0L);
            return runRepository.saveAndFlush(created);
        });
        if (run == null || run.getId() == null) {
            throw new IllegalStateException("Le run de recalcul n'a pas pu être enregistré.");
        }

        jobRunner.runAsync(run.getId());
        return run;
    }

    /** Comme {@link #startMigration}, pour une session déjà choisie par la bascule de déploiement. */
    public TontineAllocationMigrationRun startMigrationForSession(
            Long sessionId, String fromVersion, String toVersion, String triggeredBy) {
        if (isMigrationRunning()) {
            throw new CustomValidationException("Un recalcul de parts société est déjà en cours.");
        }
        TontineAllocationMigrationRun run = requiresNew().execute(status -> {
            TontineSession session = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new CustomValidationException("Session de tontine introuvable : " + sessionId));
            long totalMembers = memberRepository.countEnabledBySessionId(session.getId());
            TontineAllocationMigrationRun created = new TontineAllocationMigrationRun();
            created.setSessionId(session.getId());
            created.setFromVersion(fromVersion);
            created.setToVersion(toVersion);
            created.setStatus(TontineAllocationMigrationRunStatus.PENDING);
            created.setTriggeredBy(triggeredBy);
            created.setTotalMembers((int) totalMembers);
            created.setProcessedMembers(0);
            created.setFailedMembers(0);
            created.setLastProcessedMemberId(0L);
            return runRepository.saveAndFlush(created);
        });
        if (run == null || run.getId() == null) {
            throw new IllegalStateException("Le run de recalcul n'a pas pu être enregistré.");
        }
        jobRunner.runAsync(run.getId());
        return run;
    }

    public List<TontineSession> sessionsWithEnabledMembers() {
        return sessionRepository.findAll().stream()
                .filter(session -> memberRepository.countEnabledBySessionId(session.getId()) > 0)
                .toList();
    }

    public boolean sessionHasSuccessfulV3Run(Long sessionId) {
        return runRepository.findAll().stream().anyMatch(run ->
                sessionId.equals(run.getSessionId())
                        && TontineParameterConstant.SOCIETY_SHARE_VERSION_V3.equals(run.getToVersion())
                        && run.getStatus() == TontineAllocationMigrationRunStatus.COMPLETED
                        && (run.getFailedMembers() == null || run.getFailedMembers() == 0)
                        && "deploy-v3".equals(run.getTriggeredBy()));
    }

    /**
     * Relance un run PENDING ou RUNNING interrompu. Les membres déjà photographiés ne sont pas rejoués.
     */
    public TontineAllocationMigrationRun resumeInterruptedRun(Long runId) {
        TontineAllocationMigrationRun run = runRepository.findById(runId)
                .orElseThrow(() -> new CustomValidationException("Run de recalcul introuvable : " + runId));
        if (run.getStatus() != TontineAllocationMigrationRunStatus.PENDING
                && run.getStatus() != TontineAllocationMigrationRunStatus.RUNNING) {
            throw new CustomValidationException("Seul un recalcul en cours ou en attente peut être repris.");
        }
        jobRunner.runAsync(run.getId());
        return run;
    }

    public java.util.Optional<TontineAllocationMigrationRun> findLatestRun() {
        return runRepository.findAll().stream().max((a, b) -> Long.compare(a.getId(), b.getId()));
    }

    /** Reprend un run échoué là où il s'est arrêté (les membres déjà traités ne sont pas rejoués). */
    public TontineAllocationMigrationRun retryRun(Long runId) {
        if (isMigrationRunning()) {
            throw new CustomValidationException("Un recalcul de parts société est déjà en cours.");
        }
        TontineAllocationMigrationRun run = requiresNew().execute(status -> {
            TontineAllocationMigrationRun existing = runRepository.findById(runId)
                    .orElseThrow(() -> new CustomValidationException("Run de recalcul introuvable : " + runId));
            if (existing.getStatus() != TontineAllocationMigrationRunStatus.FAILED) {
                throw new CustomValidationException("Seul un recalcul échoué peut être repris.");
            }
            if (existing.getSessionId() == null || existing.getSessionId() == 0L) {
                TontineSession session = resolveActiveSession();
                existing.setSessionId(session.getId());
                existing.setTotalMembers((int) memberRepository.countEnabledBySessionId(session.getId()));
            }
            existing.setStatus(TontineAllocationMigrationRunStatus.PENDING);
            existing.setErrorMessage(null);
            existing.setFinishedAt(null);
            return runRepository.saveAndFlush(existing);
        });
        jobRunner.runAsync(run.getId());
        return run;
    }

    public Page<TontineAllocationMigrationRun> listRuns(int page, int size) {
        return runRepository.findAll(PageRequest.of(page, size, Sort.by("id").descending()));
    }

    public TontineAllocationMigrationRun getRun(Long runId) {
        return runRepository.findById(runId)
                .orElseThrow(() -> new CustomValidationException("Run de recalcul introuvable : " + runId));
    }

    public Page<TontineAllocationMigrationFailure> listFailures(Long runId, int page, int size) {
        return failureRepository.findByRunIdOrderByIdAsc(runId, PageRequest.of(page, size));
    }

    private TransactionTemplate requiresNew() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    public void executeMigration(Long runId) {
        if (runId == null) {
            log.error("Job de migration allocation tontine lancé sans identifiant de run : abandon");
            return;
        }
        try {
            processMigration(runId);
        } catch (Exception e) {
            log.error("Échec fatal du job de migration allocation tontine run={}", runId, e);
            markRunFailed(runId, e.getMessage());
            return;
        }
        runFollowUpIfVersionChanged(runId);
    }

    /**
     * Si le paramètre a changé pendant le run (ex. V3 -> V2 puis V2 -> V3 avant la fin), le changement avait été mis
     * en file : on relance un recalcul complet vers la version désormais configurée. L'état est relu en base,
     * donc rien n'est perdu ; la chaîne s'arrête quand la version configurée égale celle du dernier run.
     */
    void runFollowUpIfVersionChanged(Long runId) {
        String from = "?";
        String to = "?";
        try {
            TontineAllocationMigrationRun finished = runRepository.findById(runId).orElse(null);
            if (finished == null || finished.getStatus() != TontineAllocationMigrationRunStatus.COMPLETED) {
                return;
            }
            String current = policyResolver.currentVersion();
            from = finished.getToVersion();
            to = current;
            if (!current.equals(finished.getToVersion())) {
                log.info("Version configurée {} différente du run {} ({}) : nouveau recalcul", current, runId,
                        finished.getToVersion());
                startMigration(finished.getToVersion(), current, "system");
            }
        } catch (Exception e) {
            log.error("Impossible de relancer le recalcul en file après le run {}", runId, e);
            recordStartFailure(from, to, "system", e);
        }
    }

    private void processMigration(Long runId) {
        TontineAllocationMigrationRun run = runRepository.findById(runId).orElseThrow();
        run.setStatus(TontineAllocationMigrationRunStatus.RUNNING);
        run.setStartedAt(LocalDateTime.now());
        runRepository.save(run);

        Long lastId = run.getLastProcessedMemberId() != null ? run.getLastProcessedMemberId() : 0L;
        // Une transaction par membre : un membre en erreur est annulé seul, rapporté, et la boucle continue.
        TransactionTemplate perMember = new TransactionTemplate(transactionManager);
        perMember.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        Page<TontineMember> page;

        do {
            page = memberRepository.findNextEnabledBySessionId(
                    run.getSessionId(),
                    State.ENABLED,
                    lastId,
                    PageRequest.of(0, BATCH_SIZE));

            if (page.isEmpty()) {
                break;
            }

            int processed = 0;
            List<TontineAllocationMigrationFailure> failures = new ArrayList<>();
            for (TontineMember member : page.getContent()) {
                Long memberId = member.getId();
                try {
                    perMember.executeWithoutResult(status -> processMemberInNewTransaction(runId, memberId));
                } catch (Exception e) {
                    log.error("Échec recalcul membre {} pour run {}", memberId, runId, e);
                    failures.add(describeFailure(runId, member, e));
                }
                processed++;
                lastId = memberId;
            }
            recordBatchProgress(runId, lastId, processed, failures);
        } while (page.hasNext());

        finalizeRun(runId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void processMemberInNewTransaction(Long runId, Long memberId) {
        TontineAllocationMigrationRun run = runRepository.findById(runId).orElseThrow();
        if (snapshotRepository.existsByRun_IdAndMemberId(runId, memberId)) {
            return;
        }

        TontineMember member = memberRepository.findByIdWithClient(memberId).orElseThrow();
        List<TontineCollection> collections = collectionRepository
                .findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(memberId, State.ENABLED);

        TontineMemberAllocationSnapshot snapshot = buildSnapshot(run, member, collections);
        snapshotRepository.save(snapshot);

        TontineAllocationPolicy policy = policyResolver.resolve();
        policy.recalculateMemberFromCollections(member, collections);
        availableContributionAdjuster.subtractActiveSettlements(member);
        collectionRepository.saveAll(collections);
        memberRepository.save(member);
    }

    private TontineMemberAllocationSnapshot buildSnapshot(
            TontineAllocationMigrationRun run,
            TontineMember member,
            List<TontineCollection> collections) {
        TontineMemberAllocationSnapshot snapshot = new TontineMemberAllocationSnapshot();
        snapshot.setRun(run);
        snapshot.setMemberId(member.getId());
        snapshot.setClientId(member.getClient().getId());
        snapshot.setSocietyShare(nullSafe(TontineMoney.toDouble(member.getSocietyShare())));
        snapshot.setTotalContribution(nullSafe(TontineMoney.toDouble(member.getTotalContribution())));
        snapshot.setAvailableContribution(nullSafe(TontineMoney.toDouble(member.getAvailableContribution())));
        snapshot.setValidatedMonths(member.getValidatedMonths() != null ? member.getValidatedMonths() : 0);
        snapshot.setCurrentMonthDays(member.getCurrentMonthDays() != null ? member.getCurrentMonthDays() : 0);

        List<Map<String, Object>> collectionShares = new ArrayList<>();
        for (TontineCollection collection : collections) {
            Map<String, Object> row = new HashMap<>();
            row.put("collectionId", collection.getId());
            row.put("societyShareAmount", nullSafe(TontineMoney.toDouble(collection.getSocietyShareAmount())));
            collectionShares.add(row);
        }
        snapshot.setCollectionsSocietyShare(collectionShares);
        return snapshot;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordBatchProgress(Long runId, Long lastProcessedMemberId, int processed,
                                    List<TontineAllocationMigrationFailure> failures) {
        runRepository.findById(runId).ifPresent(run -> {
            run.setLastProcessedMemberId(lastProcessedMemberId);
            run.setProcessedMembers(run.getProcessedMembers() + processed);
            if (failures != null && !failures.isEmpty()) {
                run.setFailedMembers(run.getFailedMembers() + failures.size());
                failureRepository.saveAll(failures);
            }
            runRepository.save(run);
        });
    }

    private static TontineAllocationMigrationFailure describeFailure(Long runId, TontineMember member, Exception e) {
        TontineAllocationMigrationFailure failure = new TontineAllocationMigrationFailure();
        failure.setRunId(runId);
        failure.setMemberId(member.getId());
        failure.setMemberName(memberName(member));
        failure.setErrorType(e.getClass().getSimpleName());
        failure.setMessage(truncate(e.getMessage() != null ? e.getMessage() : e.getClass().getName(), MAX_MESSAGE_LENGTH));
        StringBuilder detail = new StringBuilder();
        for (StackTraceElement element : e.getStackTrace()) {
            if (detail.length() > MAX_DETAIL_LENGTH) {
                break;
            }
            detail.append("at ").append(element).append('\n');
        }
        failure.setDetail(truncate(detail.toString(), MAX_DETAIL_LENGTH));
        return failure;
    }

    private static String memberName(TontineMember member) {
        try {
            if (member.getClient() == null) {
                return null;
            }
            String first = member.getClient().getFirstname() != null ? member.getClient().getFirstname() : "";
            String last = member.getClient().getLastname() != null ? member.getClient().getLastname() : "";
            return (first + " " + last).trim();
        } catch (RuntimeException lazyOrDetached) {
            return null;
        }
    }

    private static String truncate(String value, int max) {
        return value != null && value.length() > max ? value.substring(0, max) : value;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markRunFailed(Long runId, String message) {
        runRepository.findById(runId).ifPresent(run -> {
            run.setStatus(TontineAllocationMigrationRunStatus.FAILED);
            run.setFinishedAt(LocalDateTime.now());
            run.setErrorMessage(message);
            runRepository.save(run);
        });
    }

    private void finalizeRun(Long runId) {
        TontineAllocationMigrationRun run = runRepository.findById(runId).orElseThrow();
        TontineSession session = sessionRepository.findById(run.getSessionId()).orElseThrow();
        Double totalRevenue = memberRepository.sumSocietyShareByTontineSessionId(session.getId(), State.ENABLED);
        session.setTotalRevenue(TontineMoney.of(totalRevenue));
        sessionRepository.save(session);

        run.setStatus(TontineAllocationMigrationRunStatus.COMPLETED);
        run.setFinishedAt(LocalDateTime.now());
        runRepository.save(run);
        log.info("Migration allocation tontine terminée run={} processed={}/{} failed={}",
                runId, run.getProcessedMembers(), run.getTotalMembers(), run.getFailedMembers());
    }

    public TontineAllocationMigrationRun getLatestActiveOrRecentRun() {
        return runRepository.findLatestByStatusIn(List.of(
                        TontineAllocationMigrationRunStatus.PENDING,
                        TontineAllocationMigrationRunStatus.RUNNING))
                .orElseGet(() -> runRepository.findAll().stream()
                        .max((a, b) -> Long.compare(a.getId(), b.getId()))
                        .orElse(null));
    }

    private TontineSession resolveActiveSession() {
        int currentYear = LocalDate.now().getYear();
        return findCurrentAnnualSession(currentYear)
                .orElseThrow(() -> new CustomValidationException(
                        "Aucune session de tontine active trouvée pour l'année en cours."));
    }

    /** Session annuelle de l'agence courante (une session annuelle par agence depuis V104). */
    private java.util.Optional<TontineSession> findCurrentAnnualSession(int year) {
        Long agencyId = com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId();
        return agencyId != null
                ? sessionRepository.findByAgencyIdAndYearAndKind(agencyId, year, TontineSessionKind.ANNUAL)
                : sessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL);
    }

    private static String normalizeVersion(String value) {
        if (value == null || value.isBlank()) {
            return TontineParameterConstant.SOCIETY_SHARE_VERSION_V1;
        }
        return value.trim().toUpperCase();
    }

    private static double nullSafe(Double value) {
        return value != null ? value : 0.0;
    }
}
