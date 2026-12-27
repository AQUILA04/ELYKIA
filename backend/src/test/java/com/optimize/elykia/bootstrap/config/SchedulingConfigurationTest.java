package com.optimize.elykia.bootstrap.config;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Instant;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class SchedulingConfigurationTest {

    @Test
    void shutdownDoesNotBlockOnFutureDelayedOrPeriodicTasks() {
        SchedulingConfiguration configuration = new SchedulingConfiguration(30);
        ThreadPoolTaskScheduler scheduler = (ThreadPoolTaskScheduler) configuration.taskScheduler();
        try {
            ScheduledThreadPoolExecutor executor = scheduler.getScheduledThreadPoolExecutor();
            assertThat(executor.getRemoveOnCancelPolicy()).isTrue();
            assertThat(executor.getContinueExistingPeriodicTasksAfterShutdownPolicy()).isFalse();
            assertThat(executor.getExecuteExistingDelayedTasksAfterShutdownPolicy()).isFalse();

            AtomicBoolean executed = new AtomicBoolean(false);
            scheduler.schedule(() -> executed.set(true), Instant.now().plusSeconds(3600));

            long startNanos = System.nanoTime();
            scheduler.shutdown();
            long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000L;

            assertThat(elapsedMillis).isLessThan(5_000L);
            assertThat(executed.get()).isFalse();
        } finally {
            scheduler.destroy();
        }
    }

    @Test
    void zeroAwaitTerminationSecondsDisablesShutdownWait() {
        SchedulingConfiguration configuration = new SchedulingConfiguration(0);
        ThreadPoolTaskScheduler scheduler = (ThreadPoolTaskScheduler) configuration.taskScheduler();
        try {
            ScheduledThreadPoolExecutor executor = scheduler.getScheduledThreadPoolExecutor();
            assertThat(executor.getContinueExistingPeriodicTasksAfterShutdownPolicy()).isFalse();
            assertThat(executor.getExecuteExistingDelayedTasksAfterShutdownPolicy()).isFalse();
        } finally {
            scheduler.destroy();
        }
    }
}
