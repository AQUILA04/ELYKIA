package com.optimize.elykia.integration;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.infrastructure.persistence.FiscalDocumentNumbers;
import com.optimize.elykia.finance.infrastructure.persistence.JdbcClosedYearCheck;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.sql.DriverManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Le SQL propre à PostgreSQL de la numérotation et de la garde d'exercice. */
class FiscalYearSqlPostgresIntegrationTest extends IntegrationTestSupport {

    @Test
    void seriesRestartEachYearAndClosedYearsRefuseWrites() throws Exception {
        try (var admin = connect(jdbcUrl("elykia_test"))) {
            admin.createStatement().execute("DROP DATABASE IF EXISTS fiscal_sql WITH (FORCE)");
            admin.createStatement().execute("CREATE DATABASE fiscal_sql");
        }
        String url = jdbcUrl("fiscal_sql");
        Flyway.configure().dataSource(url, "elykia", "elykia").baselineOnMigrate(true).baselineVersion("0")
                .placeholders(Map.of("project", "optimize-elykia-core")).load().migrate();
        var dataSource = new SingleConnectionDataSource(url, "elykia", "elykia", true);
        try {
            JdbcTemplate jdbc = new JdbcTemplate(dataSource);
            Agency agency = new Agency();
            agency.setCode("LC");
            AgencyRepository agencies = mock(AgencyRepository.class);
            when(agencies.findById(4L)).thenReturn(Optional.of(agency));
            FiscalDocumentNumbers numbers = new FiscalDocumentNumbers(jdbc, agencies);

            assertThat(numbers.next("VER", 4L, LocalDate.of(2026, 12, 31), 6)).isEmpty();
            assertThat(numbers.next("VER", 4L, LocalDate.of(2027, 2, 1), 6)).contains("VER-2027-LC-000001");
            assertThat(numbers.next("VER", 4L, LocalDate.of(2027, 3, 1), 6)).contains("VER-2027-LC-000002");
            assertThat(numbers.next("VER", 4L, LocalDate.of(2028, 1, 2), 6)).contains("VER-2028-LC-000001");

            JdbcClosedYearCheck check = new JdbcClosedYearCheck(jdbc);
            jdbc.update("INSERT INTO fiscal_year_agency_closure (fiscal_year, agency_id, closed_at) "
                    + "VALUES (2027, 4, now())");
            assertThatThrownBy(() -> check.ensureWritable(4L, LocalDate.of(2027, 6, 1)))
                    .isInstanceOf(CustomValidationException.class);
            assertThatCode(() -> check.ensureWritable(5L, LocalDate.of(2027, 6, 1))).doesNotThrowAnyException();
            assertThatCode(() -> check.ensureWritable(null, LocalDate.of(2027, 6, 1))).doesNotThrowAnyException();

            jdbc.update("INSERT INTO fiscal_year (fiscal_year, closed_at) VALUES (2027, now())");
            assertThatThrownBy(() -> check.ensureWritable(null, LocalDate.of(2027, 6, 1)))
                    .isInstanceOf(CustomValidationException.class);
        } finally {
            dataSource.destroy();
        }
    }

    /** Le port TCP répond avant que PostgreSQL accepte les connexions. */
    private static java.sql.Connection connect(String url) throws SQLException, InterruptedException {
        for (int attempt = 0; ; attempt++) {
            try {
                return DriverManager.getConnection(url, "elykia", "elykia");
            } catch (SQLException exception) {
                if (attempt == 120) {
                    throw exception;
                }
                Thread.sleep(500);
            }
        }
    }
}
