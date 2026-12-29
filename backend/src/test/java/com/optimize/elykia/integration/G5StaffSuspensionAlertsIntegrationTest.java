package com.optimize.elykia.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Contraintes réelles G5 : statuts d'échéance, alertes de pièce, notification STAFF_ALERT,
 * autorisation OAuth2 coupée par principal, compte commercial réaffectable le jour même.
 */
class G5StaffSuspensionAlertsIntegrationTest extends IntegrationTestSupport {

    @Test
    void migratedSchemaKeepsExpiryStatusesAlertsAndOauthRevocation() throws Exception {
        String url = freshDatabase("g5_staff_alerts");
        flyway(url).migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));

        jdbc.sql("""
                INSERT INTO staff_member (matricule, first_name, last_name, full_name, job_role_code)
                VALUES ('G5-001', 'Afi', 'Koffi', 'Afi Koffi', 'COMMERCIAL')
                """).update();
        Long staffId = jdbc.sql("SELECT id FROM staff_member WHERE matricule = 'G5-001'").query(Long.class).single();

        jdbc.sql("""
                INSERT INTO staff_contract (contract_number, staff_member_id, contract_type_code, job_role_code,
                    start_date, end_date, status)
                VALUES ('CTR-G5-001', :staffId, 'CDD', 'COMMERCIAL', DATE '2026-01-01', DATE '2026-12-31', 'EXPIRING_SOON')
                """).param("staffId", staffId).update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO staff_contract (contract_number, staff_member_id, contract_type_code, job_role_code,
                    start_date, end_date, status)
                VALUES ('CTR-G5-BAD', :staffId, 'CDD', 'COMMERCIAL', DATE '2026-01-01', DATE '2026-12-31', 'UNKNOWN')
                """).param("staffId", staffId).update())
                .isInstanceOf(DataIntegrityViolationException.class);

        Long contractId = jdbc.sql("SELECT id FROM staff_contract WHERE contract_number = 'CTR-G5-001'")
                .query(Long.class).single();

        jdbc.sql("""
                INSERT INTO staff_document (staff_member_id, document_type, title, expires_on)
                VALUES (:staffId, 'CNI', 'Carte nationale', DATE '2026-07-01')
                """).param("staffId", staffId).update();
        Long documentId = jdbc.sql("SELECT id FROM staff_document WHERE staff_member_id = :staffId")
                .param("staffId", staffId).query(Long.class).single();

        jdbc.sql("""
                INSERT INTO staff_alert_log (staff_document_id, staff_member_id, alert_type, threshold_days, target_date)
                VALUES (:documentId, :staffId, 'DOCUMENT_EXPIRY', 30, DATE '2026-07-01')
                """).param("documentId", documentId).param("staffId", staffId).update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO staff_alert_log (staff_document_id, staff_member_id, alert_type, threshold_days, target_date)
                VALUES (:documentId, :staffId, 'DOCUMENT_EXPIRY', 30, DATE '2026-07-01')
                """).param("documentId", documentId).param("staffId", staffId).update())
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.sql("""
                INSERT INTO staff_alert_log (staff_contract_id, staff_member_id, alert_type, threshold_days, target_date)
                VALUES (:contractId, :staffId, 'CONTRACT_EXPIRY', 30, DATE '2026-12-31')
                """).param("contractId", contractId).param("staffId", staffId).update();
        Long alertId = jdbc.sql("""
                SELECT id FROM staff_alert_log WHERE staff_contract_id = :contractId AND threshold_days = 30
                """).param("contractId", contractId).query(Long.class).single();

        jdbc.sql("""
                INSERT INTO app_notification (reg_user_id, date_reg, visibility, type, entity_id, title, operation_date)
                VALUES ('System', NOW(), 'ENABLED', 'STAFF_ALERT', :alertId, 'Contrat à échéance J-30', DATE '2026-12-01')
                """).param("alertId", alertId).update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO app_notification (reg_user_id, date_reg, visibility, type, entity_id, title, operation_date)
                VALUES ('System', NOW(), 'ENABLED', 'STAFF_ALERT', :alertId, 'Doublon', DATE '2026-12-01')
                """).param("alertId", alertId).update())
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.sql("""
                INSERT INTO oauth2_authorization (id, registered_client_id, principal_name, authorization_grant_type)
                VALUES ('g5-auth-1', 'elykia-web', 'agent.g5', 'authorization_code')
                """).update();
        jdbc.sql("DELETE FROM oauth2_authorization WHERE principal_name = 'agent.g5'").update();
        Integer remaining = jdbc.sql("SELECT COUNT(*) FROM oauth2_authorization WHERE principal_name = 'agent.g5'")
                .query(Integer.class).single();
        assertThat(remaining).isZero();

        jdbc.sql("""
                INSERT INTO promoter (id, reg_user_id, date_reg, visibility, name)
                VALUES (950001, 'g5', NOW(), 'ENABLED', 'Afi Koffi'),
                       (950002, 'g5', NOW(), 'ENABLED', 'Yao Mensah')
                """).update();
        jdbc.sql("""
                INSERT INTO users (useid, reg_user_id, date_reg, visibility, useeml, usefstnam, usegend, uselstnam, usephon)
                VALUES (950001, 'g5', NOW(), 'ENABLED', 'com.g5@elykia.test', 'COM', 'M', 'G5', '90000001')
                """).update();

        jdbc.sql("""
                INSERT INTO commercial_account_assignment (reg_user_id, date_reg, visibility, user_id, promoter_id, start_date, end_date)
                VALUES ('g5', NOW(), 'ENABLED', 950001, 950001, DATE '2026-01-01', DATE '2026-12-28')
                """).update();
        jdbc.sql("""
                INSERT INTO commercial_account_assignment (reg_user_id, date_reg, visibility, user_id, promoter_id, start_date, end_date)
                VALUES ('g5', NOW(), 'ENABLED', 950001, 950002, DATE '2026-12-29', NULL)
                """).update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO commercial_account_assignment (reg_user_id, date_reg, visibility, user_id, promoter_id, start_date, end_date)
                VALUES ('g5', NOW(), 'ENABLED', 950001, 950001, DATE '2026-12-29', NULL)
                """).update())
                .isInstanceOf(DataIntegrityViolationException.class);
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
