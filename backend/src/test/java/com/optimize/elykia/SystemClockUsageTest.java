package com.optimize.elykia;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.freeze.FreezingArchRule;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Garde-fou : le code métier ne lit pas l'horloge du système.
 *
 * <p>Un appel sans argument comme {@code LocalDate.now()} dépend de la date réelle de la machine : un test qui le
 * traverse ne passe plus hors de la période pour laquelle il a été écrit (par exemple la session annuelle de
 * tontine, du 1er février au 30 novembre). Le code lit la date par l'horloge de l'application,
 * {@code LocalDate.now(clock)}, avec la {@code Clock} fournie par {@code TimeConfig}. En production, cette horloge
 * est celle du système : la date réelle est utilisée. Seuls les tests en fixent une.
 *
 * <p>Les usages qui existaient avant ce garde-fou sont gelés dans {@code src/test/resources/archunit_store} : ils
 * se convertissent petit à petit, et chaque conversion retire sa ligne du fichier. Une nouvelle ligne qui lit
 * l'horloge du système fait échouer ce test.
 */
class SystemClockUsageTest {

    private static final Set<String> TIME_CLASSES = Set.of(
            "java.time.LocalDate",
            "java.time.LocalDateTime",
            "java.time.LocalTime",
            "java.time.Instant",
            "java.time.ZonedDateTime",
            "java.time.OffsetDateTime",
            "java.time.YearMonth",
            "java.time.Year");

    private static final DescribedPredicate<JavaCall<?>> READS_THE_SYSTEM_CLOCK =
            new DescribedPredicate<>("read the system clock (java.time now() without a Clock)") {
                @Override
                public boolean test(JavaCall<?> call) {
                    var target = call.getTarget();
                    return "now".equals(target.getName())
                            && target.getRawParameterTypes().isEmpty()
                            && TIME_CLASSES.contains(target.getOwner().getFullName());
                }
            };

    private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.optimize");

    @Test
    void newCodeReadsTheDateThroughTheApplicationClock() {
        ArchRule rule = noClasses()
                .should().callMethodWhere(READS_THE_SYSTEM_CLOCK)
                .because("la date doit venir de la Clock de l'application, pour que les tests ne dépendent pas "
                        + "de la date du système (LocalDate.now(clock) au lieu de LocalDate.now())");
        FreezingArchRule.freeze(rule).check(PRODUCTION_CLASSES);
    }
}
