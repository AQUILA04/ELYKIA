package com.optimize.elykia.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Volumes de paie contre le schéma migré : une vente validée et une mise
 * comptent, une vente créée ou une imputation tontine déjà encaissée ne comptent pas deux fois.
 */
class G2PayrollRealVolumesIntegrationTest extends IntegrationTestSupport {

    @Test
    void migratedSchemaSumsValidatedSalesAndStakesAndKeepsOneEarningPerDay() throws Exception {
        String url = freshDatabase("g2_payroll_volumes");
        flyway(url).migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));

        jdbc.sql("""
                INSERT INTO credit (reg_user_id, date_reg, visibility, commercial_username, collector,
                    type, status, total_amount, accounting_date, begin_date, reference)
                VALUES
                    ('test', NOW(), 'ENABLED', 'com01', 'com01', 'CREDIT', 'INPROGRESS', 100000, DATE '2026-12-29', DATE '2026-12-29', 'G2-CR-1'),
                    ('test', NOW(), 'ENABLED', 'com01', 'com01', 'CREDIT', 'CREATED', 50000, DATE '2026-12-29', DATE '2026-12-29', 'G2-CR-DRAFT'),
                    ('test', NOW(), 'ENABLED', 'com01', 'com01', 'CASH', 'VALIDATED', 20000, DATE '2026-12-29', DATE '2026-12-29', 'G2-CASH-1'),
                    ('test', NOW(), 'DELETED', 'com01', 'com01', 'CREDIT', 'CANCELLED', 90000, DATE '2026-12-29', DATE '2026-12-29', 'G2-CR-CANCEL')
                """).update();

        BigDecimal creditSales = jdbc.sql("""
                        SELECT COALESCE(SUM(total_amount), 0)
                        FROM credit
                        WHERE LOWER(COALESCE(commercial_username, collector)) IN ('com01')
                          AND type = 'CREDIT'
                          AND status IN ('VALIDATED', 'INPROGRESS', 'DELIVERED', 'ENDED', 'SETTLED')
                          AND COALESCE(visibility, 'ENABLED') <> 'DELETED'
                          AND COALESCE(accounting_date, begin_date) = DATE '2026-12-29'
                        """)
                .query(BigDecimal.class)
                .single();
        assertThat(creditSales).isEqualByComparingTo("100000");

        Long creditId = jdbc.sql("SELECT id FROM credit WHERE reference = 'G2-CR-1'").query(Long.class).single();
        jdbc.sql("""
                INSERT INTO credit_timeline (reg_user_id, date_reg, visibility, commercial_username, collector,
                    amount, credit_id, reference, accounting_date, operation_date)
                VALUES
                    ('test', NOW(), 'ENABLED', 'com01', 'com01', 15000, :creditId, 'G2-REC-1', DATE '2026-12-29', TIMESTAMP '2026-12-29 10:00:00'),
                    ('test', NOW(), 'ENABLED', 'com01', 'com01', 4000, :creditId, 'TONTINE-CREDIT-SETTLE:1:DIRECT:1', DATE '2026-12-29', TIMESTAMP '2026-12-29 11:00:00')
                """)
                .param("creditId", creditId)
                .update();

        BigDecimal recoveries = jdbc.sql("""
                        SELECT COALESCE(SUM(ct.amount), 0)
                        FROM credit_timeline ct
                        JOIN credit c ON c.id = ct.credit_id
                        WHERE LOWER(COALESCE(ct.commercial_username, ct.collector)) IN ('com01')
                          AND COALESCE(ct.visibility, 'ENABLED') <> 'DELETED'
                          AND c.type = 'CREDIT'
                          AND (ct.reference IS NULL OR ct.reference NOT LIKE 'TONTINE-CREDIT-SETTLE:%')
                          AND COALESCE(ct.accounting_date, CAST(ct.operation_date AS date)) = DATE '2026-12-29'
                        """)
                .query(BigDecimal.class)
                .single();
        assertThat(recoveries).isEqualByComparingTo("15000");

        jdbc.sql("""
                INSERT INTO staff_member (matricule, first_name, last_name, full_name, job_role_code)
                VALUES ('G2-001', 'Afi', 'Koffi', 'Afi Koffi', 'COMMERCIAL')
                """).update();
        Long staffId = jdbc.sql("SELECT id FROM staff_member WHERE matricule = 'G2-001'").query(Long.class).single();
        jdbc.sql("""
                INSERT INTO payroll_daily_earning (staff_member_id, business_date, commercial_username, calculated_at)
                VALUES (:staffId, DATE '2026-12-29', 'com01', NOW())
                """).param("staffId", staffId).update();
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO payroll_daily_earning (staff_member_id, business_date, commercial_username, calculated_at)
                VALUES (:staffId, DATE '2026-12-29', 'com01', NOW())
                """).param("staffId", staffId).update())
                .hasMessageContaining("uq_payroll_daily_earning_member_date");
    }

    private static Flyway flyway(String url) {
        return Flyway.configure()
                .dataSource(url, "elykia", "elykia")
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .validateOnMigrate(true)
                .outOfOrder(false)
                .placeholders(Map.of("project", "optimize-elykia-core"))
                .load();
    }

    private static String freshDatabase(String name) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl("elykia_test"), "elykia", "elykia");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
            statement.execute("CREATE DATABASE " + name);
        }
        return jdbcUrl(name);
    }
}
