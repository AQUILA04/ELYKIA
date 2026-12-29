package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.repository.ParameterRepository;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRun;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRunStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bascule de déploiement vers la part société V3.
 * Le paramètre reste à sa valeur courante tant que le recalcul n'a pas réussi.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class TontineSocietyShareV3CutoverService {

    private final ParameterRepository parameterRepository;
    private final TontineAllocationMigrationService migrationService;

    public void startOrResume() {
        String version = currentVersion();
        if (TontineParameterConstant.SOCIETY_SHARE_VERSION_V3.equals(version)) {
            writeMarker(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER_DONE);
            log.info("Part société déjà en V3 : aucun recalcul de bascule");
            return;
        }

        var latest = migrationService.findLatestRun();
        if (latest.isPresent() && completedWithoutFailure(latest.get())) {
            markVersionV3();
            writeMarker(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER_DONE);
            log.info("Recalcul V3 déjà terminé (run {}) : paramètre aligné", latest.get().getId());
            return;
        }

        writeMarker(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER_PENDING);
        if (migrationService.isMigrationRunning()) {
            TontineAllocationMigrationRun active = migrationService.getLatestActiveOrRecentRun();
            if (active != null && active.getId() != null) {
                log.info("Reprise du recalcul V3 interrompu, run {}", active.getId());
                migrationService.resumeInterruptedRun(active.getId());
            }
            return;
        }
        if (latest.isPresent()
                && latest.get().getStatus() == TontineAllocationMigrationRunStatus.FAILED
                && TontineParameterConstant.SOCIETY_SHARE_VERSION_V3.equals(latest.get().getToVersion())) {
            log.info("Reprise du recalcul V3 échoué, run {}", latest.get().getId());
            migrationService.retryRun(latest.get().getId());
            return;
        }

        String from = version == null || version.isBlank()
                ? TontineParameterConstant.SOCIETY_SHARE_VERSION_V1
                : version;
        startNextSession(from);
    }

    private void startNextSession(String fromVersion) {
        var pending = migrationService.sessionsWithEnabledMembers().stream()
                .filter(session -> !migrationService.sessionHasSuccessfulV3Run(session.getId()))
                .findFirst();
        if (pending.isEmpty()) {
            markVersionV3();
            writeMarker(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER_DONE);
            log.info("Aucune session restante : paramètre passé à V3");
            return;
        }
        log.info("Démarrage du recalcul de bascule {} -> V3 pour la session {}", fromVersion, pending.get().getId());
        migrationService.startMigrationForSession(
                pending.get().getId(), fromVersion, TontineParameterConstant.SOCIETY_SHARE_VERSION_V3, "deploy-v3");
    }

    public void completeIfRunSucceeded(Long runId) {
        if (runId == null) {
            return;
        }
        TontineAllocationMigrationRun run = migrationService.getRun(runId);
        if (!TontineParameterConstant.SOCIETY_SHARE_VERSION_V3.equals(run.getToVersion())) {
            return;
        }
        if (run.getStatus() == TontineAllocationMigrationRunStatus.COMPLETED && completedWithoutFailure(run)) {
            String from = currentVersion();
            startNextSession(from == null ? TontineParameterConstant.SOCIETY_SHARE_VERSION_V2 : from);
            return;
        }
        if (run.getStatus() == TontineAllocationMigrationRunStatus.FAILED
                || (run.getFailedMembers() != null && run.getFailedMembers() > 0)) {
            writeMarker(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER_FAILED);
            log.error("Bascule V3 incomplète, run {} statut {} échecs {}",
                    runId, run.getStatus(), run.getFailedMembers());
        }
    }

    public boolean writesBlocked() {
        String marker = markerValue();
        if (marker == null) {
            return false;
        }
        return !TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER_DONE.equals(marker);
    }

    private boolean completedWithoutFailure(TontineAllocationMigrationRun run) {
        return run.getStatus() == TontineAllocationMigrationRunStatus.COMPLETED
                && TontineParameterConstant.SOCIETY_SHARE_VERSION_V3.equals(run.getToVersion())
                && (run.getFailedMembers() == null || run.getFailedMembers() == 0);
    }

    private String currentVersion() {
        return parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_VERSION)
                .map(Parameter::getValue)
                .map(value -> value == null ? null : value.trim().toUpperCase())
                .orElse(null);
    }

    private String markerValue() {
        return parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER)
                .map(Parameter::getValue)
                .map(value -> value == null ? null : value.trim().toUpperCase())
                .orElse(null);
    }

    @Transactional
    void markVersionV3() {
        Parameter parameter = parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_VERSION)
                .orElseGet(() -> {
                    Parameter created = new Parameter();
                    created.setKey(TontineParameterConstant.SOCIETY_SHARE_VERSION);
                    return created;
                });
        parameter.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V3);
        parameter.setDescription("Version du calcul part société tontine. Seule V3 est acceptée.");
        parameterRepository.saveAndFlush(parameter);
    }

    @Transactional
    void writeMarker(String value) {
        Parameter parameter = parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER)
                .orElseGet(() -> {
                    Parameter created = new Parameter();
                    created.setKey(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER);
                    created.setDescription("Bascule V3 de la part société.");
                    return created;
                });
        parameter.setValue(value);
        parameterRepository.saveAndFlush(parameter);
    }
}
