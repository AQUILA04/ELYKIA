package com.optimize.elykia.tontine.application;

import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Component
public class TontineAllocationMigrationJobRunner {

    private final TontineAllocationMigrationService migrationService;
    private final TontineSocietyShareV3CutoverService cutoverService;

    public TontineAllocationMigrationJobRunner(
            @Lazy TontineAllocationMigrationService migrationService,
            @Lazy TontineSocietyShareV3CutoverService cutoverService) {
        this.migrationService = migrationService;
        this.cutoverService = cutoverService;
    }

    @Async("tontineMigrationExecutor")
    public void runAsync(Long runId) {
        migrationService.executeMigration(runId);
        cutoverService.completeIfRunSucceeded(runId);
    }
}
