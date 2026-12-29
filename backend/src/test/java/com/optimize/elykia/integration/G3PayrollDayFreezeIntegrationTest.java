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
 * Contraintes réelles du gel des gains et du lien paiement → dépense salaire.
 */
class G3PayrollDayFreezeIntegrationTest extends IntegrationTestSupport {

    @Test
    void migratedSchemaFreezesOneEarningPerDayAndLinksOneExpensePerPayment() throws Exception {
        String url = freshDatabase("g3_payroll_freeze");
        flyway(url).migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));

        Long salaireTypeId = jdbc.sql("SELECT id FROM expense_type WHERE code = 'SALAIRE'")
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new IllegalStateException("Le type SALAIRE semé par V127 est absent."));

        jdbc.sql("""
                INSERT INTO staff_member (matricule, first_name, last_name, full_name, job_role_code)
                VALUES ('G3-001', 'Afi', 'Koffi', 'Afi Koffi', 'COMMERCIAL')
                """).update();
        Long staffId = jdbc.sql("SELECT id FROM staff_member WHERE matricule = 'G3-001'").query(Long.class).single();

        jdbc.sql("""
                INSERT INTO payroll_daily_earning (staff_member_id, business_date, commercial_username,
                    gross_variable, adjustments_total, net_variable, status, calculated_at)
                VALUES (:staffId, DATE '2026-12-15', 'com01', 12000, 0, 12000, 'PROVISIONAL', NOW())
                """).param("staffId", staffId).update();

        jdbc.sql("""
                UPDATE payroll_daily_earning
                SET status = 'FROZEN', frozen_at = NOW()
                WHERE staff_member_id = :staffId AND business_date = DATE '2026-12-15'
                """).param("staffId", staffId).update();

        String status = jdbc.sql("""
                SELECT status FROM payroll_daily_earning
                WHERE staff_member_id = :staffId AND business_date = DATE '2026-12-15'
                """).param("staffId", staffId).query(String.class).single();
        assertThat(status).isEqualTo("FROZEN");

        assertThatThrownBy(() -> jdbc.sql("""
                UPDATE payroll_daily_earning SET status = 'LOCKED'
                WHERE staff_member_id = :staffId AND business_date = DATE '2026-12-15'
                """).param("staffId", staffId).update())
                .hasMessageContaining("chk_payroll_daily_earning_status");

        jdbc.sql("""
                INSERT INTO payroll_run (reference, payroll_month, period_start, period_end, status, prepared_by)
                VALUES ('PAY-202612-G3', '2026-12', DATE '2026-12-01', DATE '2026-12-31', 'VALIDATED', 'prep')
                """).update();
        Long runId = jdbc.sql("SELECT id FROM payroll_run WHERE reference = 'PAY-202612-G3'").query(Long.class).single();

        jdbc.sql("""
                INSERT INTO payroll_payslip (payroll_run_id, staff_member_id, payroll_month, matricule,
                    staff_full_name, job_role_code, authenticity_code, generated_at)
                VALUES (:runId, :staffId, '2026-12', 'G3-001', 'Afi Koffi', 'COMMERCIAL', 'ELY-PAY-202612-G3TEST', NOW())
                """).param("runId", runId).param("staffId", staffId).update();
        Long payslipId = jdbc.sql("SELECT id FROM payroll_payslip WHERE authenticity_code = 'ELY-PAY-202612-G3TEST'")
                .query(Long.class).single();

        jdbc.sql("""
                INSERT INTO expense (reg_user_id, date_reg, visibility, expense_type_id, amount, expense_date, reference)
                VALUES ('test', NOW(), 'ENABLED', :typeId, 50000, DATE '2026-12-29', 'PAYROLL-PAYMENT-G3')
                """).param("typeId", salaireTypeId).update();
        Long expenseId = jdbc.sql("SELECT id FROM expense WHERE reference = 'PAYROLL-PAYMENT-G3'")
                .query(Long.class).single();

        jdbc.sql("""
                INSERT INTO payroll_payment (payslip_id, payroll_run_id, staff_member_id, payment_mode,
                    amount, paid_by, paid_at, expense_id)
                VALUES (:payslipId, :runId, :staffId, 'CASH', 50000, 'payeur', NOW(), :expenseId)
                """).param("payslipId", payslipId).param("runId", runId).param("staffId", staffId)
                .param("expenseId", expenseId).update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO payroll_payment (payslip_id, payroll_run_id, staff_member_id, payment_mode,
                    amount, paid_by, paid_at, expense_id)
                VALUES (:payslipId, :runId, :staffId, 'CASH', 1000, 'payeur', NOW(), :expenseId)
                """).param("payslipId", payslipId).param("runId", runId).param("staffId", staffId)
                .param("expenseId", expenseId).update())
                .hasMessageContaining("uq_payroll_payment_expense");

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO payroll_payment (payslip_id, payroll_run_id, staff_member_id, payment_mode,
                    amount, paid_by, paid_at, expense_id)
                VALUES (:payslipId, :runId, :staffId, 'CASH', 1000, 'payeur', NOW(), 999999999)
                """).param("payslipId", payslipId).param("runId", runId).param("staffId", staffId).update())
                .hasMessageContaining("expense");

        BigDecimal linked = jdbc.sql("SELECT amount FROM payroll_payment WHERE expense_id = :expenseId")
                .param("expenseId", expenseId)
                .query(BigDecimal.class)
                .single();
        assertThat(linked).isEqualByComparingTo("50000");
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
