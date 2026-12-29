package com.optimize.elykia.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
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
 * Contraintes réelles PostgreSQL autour de l'imputation du crédit échu :
 * clé d'idempotence unique, montant strictement positif, référence unique du recouvrement,
 * une seule commande ouverte par membre après annulation.
 */
class G12OverdueCreditConstraintIntegrationTest extends IntegrationTestSupport {

    @Test
    void settlementUniqueKeyPositiveAmountAndOpenDeliveryUniquenessHoldOnMigratedSchema() throws Exception {
        String url = freshDatabase("g12_overdue_credit");
        flyway(url).migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));

        Long memberId = insertMinimalMember(jdbc);
        Long creditId = insertMinimalCredit(jdbc);

        jdbc.sql("""
                INSERT INTO tontine_credit_settlement (
                    tontine_member_id, credit_id, tontine_delivery_id, amount,
                    settled_at, reversed, idempotency_key)
                VALUES (:memberId, :creditId, 11, 1000.00, NOW(), FALSE, 'TONTINE-CREDIT-SETTLE:1:11:1')
                """)
                .param("memberId", memberId)
                .param("creditId", creditId)
                .update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO tontine_credit_settlement (
                    tontine_member_id, credit_id, tontine_delivery_id, amount,
                    settled_at, reversed, idempotency_key)
                VALUES (:memberId, :creditId, 11, 1000.00, NOW(), FALSE, 'TONTINE-CREDIT-SETTLE:1:11:1')
                """)
                .param("memberId", memberId)
                .param("creditId", creditId)
                .update())
                .hasMessageContaining("idempotency_key");

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO tontine_credit_settlement (
                    tontine_member_id, credit_id, tontine_delivery_id, amount,
                    settled_at, reversed, idempotency_key)
                VALUES (:memberId, :creditId, 12, 0, NOW(), FALSE, 'TONTINE-CREDIT-SETTLE:1:12:1')
                """)
                .param("memberId", memberId)
                .param("creditId", creditId)
                .update())
                .hasMessageContaining("amount");

        jdbc.sql("""
                UPDATE tontine_credit_settlement
                SET reversed = TRUE,
                    reversed_at = NOW(),
                    idempotency_key = 'TONTINE-CREDIT-SETTLE:1:11:1:REV:1'
                WHERE idempotency_key = 'TONTINE-CREDIT-SETTLE:1:11:1'
                """).update();

        jdbc.sql("""
                INSERT INTO tontine_credit_settlement (
                    tontine_member_id, credit_id, tontine_delivery_id, amount,
                    settled_at, reversed, idempotency_key)
                VALUES (:memberId, :creditId, 13, 1000.00, NOW(), FALSE, 'TONTINE-CREDIT-SETTLE:1:11:1')
                """)
                .param("memberId", memberId)
                .param("creditId", creditId)
                .update();

        Long openCount = jdbc.sql("""
                SELECT COUNT(*) FROM tontine_credit_settlement
                WHERE tontine_member_id = :memberId AND reversed = FALSE
                """).param("memberId", memberId).query(Long.class).single();
        assertThat(openCount).isEqualTo(1L);

        jdbc.sql("""
                INSERT INTO credit_timeline (credit_id, amount, reference, visibility, date_reg, reg_user_id)
                VALUES (:creditId, 1000, 'TONTINE-CREDIT-SETTLE:1:11:1', 'DELETED', NOW(), 'test')
                """).param("creditId", creditId).update();
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO credit_timeline (credit_id, amount, reference, visibility, date_reg, reg_user_id)
                VALUES (:creditId, 1000, 'TONTINE-CREDIT-SETTLE:1:11:1', 'ENABLED', NOW(), 'test')
                """).param("creditId", creditId).update())
                .hasMessageContaining("reference");

        jdbc.sql("""
                UPDATE credit_timeline
                SET reference = 'TONTINE-CREDIT-SETTLE:1:11:1:REV:99'
                WHERE reference = 'TONTINE-CREDIT-SETTLE:1:11:1'
                """).update();
        jdbc.sql("""
                INSERT INTO credit_timeline (credit_id, amount, reference, visibility, date_reg, reg_user_id)
                VALUES (:creditId, 1000, 'TONTINE-CREDIT-SETTLE:1:11:1', 'ENABLED', NOW(), 'test')
                """).param("creditId", creditId).update();

        insertDelivery(jdbc, memberId, "LIV-G12-OPEN-1", "OPEN", "ELY-AAAA-0001");
        assertThatThrownBy(() -> insertDelivery(jdbc, memberId, "LIV-G12-OPEN-2", "OPEN", "ELY-AAAA-0002"))
                .hasMessageContaining("uk_tontine_delivery_open_member");
        jdbc.sql("""
                UPDATE tontine_delivery SET order_status = 'CANCELLED' WHERE reference = 'LIV-G12-OPEN-1'
                """).update();
        insertDelivery(jdbc, memberId, "LIV-G12-OPEN-2", "OPEN", "ELY-AAAA-0002");
        Long deliveries = jdbc.sql("SELECT COUNT(*) FROM tontine_delivery WHERE tontine_member_id = :memberId")
                .param("memberId", memberId)
                .query(Long.class)
                .single();
        assertThat(deliveries).isEqualTo(2L);
    }

    private static Long insertMinimalMember(JdbcClient jdbc) {
        jdbc.sql("""
                INSERT INTO client (code, firstname, lastname, phone, visibility, date_reg, reg_user_id, client_type)
                VALUES ('G12-C', 'G', 'Twelve', '0700000001', 'ENABLED', NOW(), 'test', 'CLIENT')
                """).update();
        Long clientId = jdbc.sql("SELECT id FROM client WHERE code = 'G12-C'").query(Long.class).single();
        jdbc.sql("""
                INSERT INTO tontine_session (year, name, code, kind, status, start_date, end_date, visibility, date_reg, reg_user_id)
                VALUES (2020, 'G12', 'G12-S', 'ANNUAL', 'CLOSED', DATE '2020-01-01', DATE '2020-12-31', 'ENABLED', NOW(), 'test')
                """).update();
        Long sessionId = jdbc.sql("SELECT id FROM tontine_session WHERE code = 'G12-S'").query(Long.class).single();
        jdbc.sql("""
                INSERT INTO tontine_member (
                    tontine_session_id, client_id, amount, total_contribution, available_contribution,
                    delivery_status, registration_date, visibility, date_reg, reg_user_id)
                VALUES (:sessionId, :clientId, 1000, 0, 0, 'VALIDATED', NOW(), 'ENABLED', NOW(), 'test')
                """)
                .param("sessionId", sessionId)
                .param("clientId", clientId)
                .update();
        return jdbc.sql("SELECT id FROM tontine_member WHERE client_id = :clientId")
                .param("clientId", clientId)
                .query(Long.class)
                .single();
    }

    private static Long insertMinimalCredit(JdbcClient jdbc) {
        Long clientId = jdbc.sql("SELECT id FROM client WHERE code = 'G12-C'").query(Long.class).single();
        jdbc.sql("""
                INSERT INTO credit (
                    client_id, reference, type, status, total_amount, total_amount_paid, total_amount_remaining,
                    daily_stake, visibility, date_reg, reg_user_id, carnet_verified, pending_warehouse_delivery)
                VALUES (:clientId, 'CRD-G12-C', 'CREDIT', 'INPROGRESS', 1000, 0, 1000, 100,
                    'ENABLED', NOW(), 'test', FALSE, FALSE)
                """).param("clientId", clientId).update();
        return jdbc.sql("SELECT id FROM credit WHERE reference = 'CRD-G12-C'").query(Long.class).single();
    }

    private static void insertDelivery(JdbcClient jdbc, Long memberId, String reference, String status, String code) {
        jdbc.sql("""
                INSERT INTO tontine_delivery (
                    tontine_member_id, delivery_date, total_amount, remaining_balance, commercial_username,
                    reference, authenticity_code, order_status, visibility, date_reg, reg_user_id)
                VALUES (:memberId, NOW(), 1000, 0, 'COM-G12', :reference, :code, :status, 'ENABLED', NOW(), 'test')
                """)
                .param("memberId", memberId)
                .param("reference", reference)
                .param("code", code)
                .param("status", status)
                .update();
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
        SQLException lastFailure = null;
        for (int attempt = 1; attempt <= 20; attempt++) {
            try (Connection connection = DriverManager.getConnection(
                    jdbcUrl("elykia_test") + "?sslmode=disable", "elykia", "elykia");
                 Statement statement = connection.createStatement()) {
                statement.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
                statement.execute("CREATE DATABASE " + name);
                return jdbcUrl(name) + "?sslmode=disable";
            } catch (SQLException exception) {
                lastFailure = exception;
                try {
                    Thread.sleep(500);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new SQLException("Interrupted while waiting for PostgreSQL", interrupted);
                }
            }
        }
        throw lastFailure != null ? lastFailure : new SQLException("PostgreSQL did not accept connections");
    }
}
