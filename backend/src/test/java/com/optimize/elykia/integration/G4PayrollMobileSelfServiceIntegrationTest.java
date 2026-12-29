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
 * Cas qui faussent la paie mobile, contre le schéma migré :
 * un gain figé reste unique par jour ; un bulletin n'appartient qu'à un agent ;
 * un code d'authenticité ne se duplique pas ; une campagne préparée n'est pas un bulletin visible.
 */
class G4PayrollMobileSelfServiceIntegrationTest extends IntegrationTestSupport {

    @Test
    void migratedSchemaKeepsOneFrozenEarningAndOnePayslipPerMember() throws Exception {
        String url = freshDatabase("g4_payroll_mobile");
        flyway(url).migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));

        jdbc.sql("""
                INSERT INTO staff_member (matricule, first_name, last_name, full_name, job_role_code)
                VALUES ('G4-001', 'Afi', 'Koffi', 'Afi Koffi', 'COMMERCIAL'),
                       ('G4-002', 'Yao', 'Mensah', 'Yao Mensah', 'COMMERCIAL')
                """).update();
        Long staffA = jdbc.sql("SELECT id FROM staff_member WHERE matricule = 'G4-001'").query(Long.class).single();
        Long staffB = jdbc.sql("SELECT id FROM staff_member WHERE matricule = 'G4-002'").query(Long.class).single();

        jdbc.sql("""
                INSERT INTO payroll_daily_earning (staff_member_id, business_date, commercial_username,
                    gross_variable, adjustments_total, net_variable, status, calculated_at)
                VALUES (:staffId, DATE '2026-12-29', 'com01', 8500, 0, 8500, 'FROZEN', NOW())
                """).param("staffId", staffA).update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO payroll_daily_earning (staff_member_id, business_date, commercial_username,
                    gross_variable, adjustments_total, net_variable, status, calculated_at)
                VALUES (:staffId, DATE '2026-12-29', 'com01', 100, 0, 100, 'PROVISIONAL', NOW())
                """).param("staffId", staffA).update())
                .hasMessageContaining("uq_payroll_daily_earning_member_date");

        String frozen = jdbc.sql("""
                SELECT status FROM payroll_daily_earning
                WHERE staff_member_id = :staffId AND business_date = DATE '2026-12-29'
                """).param("staffId", staffA).query(String.class).single();
        assertThat(frozen).isEqualTo("FROZEN");

        jdbc.sql("""
                INSERT INTO payroll_run (reference, payroll_month, period_start, period_end, status, prepared_by)
                VALUES ('PAY-202612-G4', '2026-12', DATE '2026-12-01', DATE '2026-12-31', 'VALIDATED', 'prep')
                """).update();
        Long runId = jdbc.sql("SELECT id FROM payroll_run WHERE reference = 'PAY-202612-G4'").query(Long.class).single();

        jdbc.sql("""
                INSERT INTO payroll_payslip (payroll_run_id, staff_member_id, payroll_month, matricule,
                    staff_full_name, job_role_code, authenticity_code, generated_at, net_payable)
                VALUES (:runId, :staffId, '2026-12', 'G4-001', 'Afi Koffi', 'COMMERCIAL', 'ELY-PAY-202612-G4AAAA', NOW(), 120000)
                """).param("runId", runId).param("staffId", staffA).update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO payroll_payslip (payroll_run_id, staff_member_id, payroll_month, matricule,
                    staff_full_name, job_role_code, authenticity_code, generated_at)
                VALUES (:runId, :staffId, '2026-12', 'G4-001', 'Afi Koffi', 'COMMERCIAL', 'ELY-PAY-202612-G4BBBB', NOW())
                """).param("runId", runId).param("staffId", staffA).update())
                .hasMessageContaining("uq_payroll_payslip_run_member");

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO payroll_payslip (payroll_run_id, staff_member_id, payroll_month, matricule,
                    staff_full_name, job_role_code, authenticity_code, generated_at)
                VALUES (:runId, :staffId, '2026-12', 'G4-002', 'Yao Mensah', 'COMMERCIAL', 'ELY-PAY-202612-G4AAAA', NOW())
                """).param("runId", runId).param("staffId", staffB).update())
                .hasMessageContaining("uq_payroll_payslip_auth_code");

        Long owner = jdbc.sql("""
                SELECT staff_member_id FROM payroll_payslip WHERE authenticity_code = 'ELY-PAY-202612-G4AAAA'
                """).query(Long.class).single();
        assertThat(owner).isEqualTo(staffA);
        assertThat(owner).isNotEqualTo(staffB);

        jdbc.sql("""
                INSERT INTO payroll_run (reference, payroll_month, period_start, period_end, status, prepared_by)
                VALUES ('PAY-202611-G4', '2026-11', DATE '2026-11-01', DATE '2026-11-30', 'PREPARED', 'prep')
                """).update();
        Long preparedRun = jdbc.sql("SELECT id FROM payroll_run WHERE reference = 'PAY-202611-G4'").query(Long.class).single();
        jdbc.sql("""
                INSERT INTO payroll_payslip (payroll_run_id, staff_member_id, payroll_month, matricule,
                    staff_full_name, job_role_code, authenticity_code, generated_at)
                VALUES (:runId, :staffId, '2026-11', 'G4-001', 'Afi Koffi', 'COMMERCIAL', 'ELY-PAY-202611-G4CCCC', NOW())
                """).param("runId", preparedRun).param("staffId", staffA).update();

        Integer visible = jdbc.sql("""
                SELECT COUNT(*) FROM payroll_payslip p
                JOIN payroll_run r ON r.id = p.payroll_run_id
                WHERE p.staff_member_id = :staffId
                  AND r.status NOT IN ('DRAFT', 'PREPARED')
                """).param("staffId", staffA).query(Integer.class).single();
        assertThat(visible).isEqualTo(1);

        BigDecimal net = jdbc.sql("""
                SELECT net_payable FROM payroll_payslip WHERE authenticity_code = 'ELY-PAY-202612-G4AAAA'
                """).query(BigDecimal.class).single();
        assertThat(net).isEqualByComparingTo("120000");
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
