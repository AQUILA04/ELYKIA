package com.optimize.elykia;

import com.optimize.common.securities.config.RunOnEveryInstance;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.Schedules;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Sans verrou, un job planifié s'exécute sur chaque instance. */
class ScheduledJobsLockTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.optimize");

    private static List<JavaMethod> scheduledMethods() {
        return CLASSES.stream()
                .flatMap(type -> type.getMethods().stream())
                .filter(method -> method.isAnnotatedWith(Scheduled.class) || method.isAnnotatedWith(Schedules.class))
                .toList();
    }

    @Test
    void everyScheduledMethodIsLocked() {
        assertThat(scheduledMethods()).isNotEmpty();
        assertThat(scheduledMethods())
                .filteredOn(method -> !method.isAnnotatedWith(SchedulerLock.class)
                        && !method.isAnnotatedWith(RunOnEveryInstance.class))
                .extracting(JavaMethod::getFullName)
                .as("@Scheduled sans @SchedulerLock ni @RunOnEveryInstance")
                .isEmpty();
    }

    @Test
    void lockNamesAreUnique() {
        assertThat(scheduledMethods())
                .filteredOn(method -> method.isAnnotatedWith(SchedulerLock.class))
                .extracting(method -> method.getAnnotationOfType(SchedulerLock.class).name())
                .doesNotHaveDuplicates();
    }
}
