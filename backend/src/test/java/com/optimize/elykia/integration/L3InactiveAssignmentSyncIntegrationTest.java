package com.optimize.elykia.integration;

import com.optimize.elykia.mobilesync.application.MobileSyncHydratorService;
import com.optimize.elykia.mobilesync.application.MobileSyncPullService;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Preuve Postgres réelle pour L3 : unicité d'affectation, CHECK de statut,
 * et un dossier INACTIVE reste dans le delta (UPSERT, pas DELETE).
 */
class L3InactiveAssignmentSyncIntegrationTest extends IntegrationTestSupport {

    @Test
    void inactiveAssignmentStaysConsultableAndUniqueConstraintHolds() throws Exception {
        String url = freshDatabase("l3_inactive_assignment");
        Flyway flyway = flyway(url);
        flyway.migrate();
        assertThat(Integer.parseInt(flyway.info().current().getVersion().getVersion()))
                .as("le schéma L3 (V137) doit être présent, quelle que soit la dernière migration")
                .isGreaterThanOrEqualTo(137);
        assertThat(flyway.info().pending()).isEmpty();

        DriverManagerDataSource ds = new DriverManagerDataSource(url, "elykia", "elykia");
        JdbcClient jdbc = JdbcClient.create(ds);
        Clock clock = Clock.fixed(Instant.parse("2026-12-29T08:00:00Z"), ZoneOffset.UTC);
        MobileSyncEventRepository eventRepo = new MobileSyncEventRepository(jdbc);
        MobileSyncHydratorService hydrator = new MobileSyncHydratorService(jdbc, clock);
        MobileSyncPullService pullService = new MobileSyncPullService(eventRepo, hydrator, clock);

        UUID clientUid = UUID.randomUUID();
        Long clientId = jdbc.sql("""
                INSERT INTO public.client (
                    id, reg_user_id, date_reg, visibility, firstname, lastname, phone,
                    collector, commercial_username, activation_status, sync_uid
                ) VALUES (
                    910001, 'admin', NOW(), 'ENABLED', 'Afi', 'Koffi', '91001122',
                    'comA', 'comA', 'ACTIVE', :uid
                ) RETURNING id
                """)
                .param("uid", clientUid)
                .query(Long.class)
                .single();

        jdbc.sql("""
                INSERT INTO public.client_commercial_assignment (
                    client_id, commercial_username, activity_type, status, is_primary
                ) VALUES (:clientId, 'comA', 'CREDIT', 'ACTIVE', TRUE)
                """)
                .param("clientId", clientId)
                .update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO public.client_commercial_assignment (
                    client_id, commercial_username, activity_type, status, is_primary
                ) VALUES (:clientId, 'comA', 'CREDIT', 'ACTIVE', FALSE)
                """)
                .param("clientId", clientId)
                .update())
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO public.client_commercial_assignment (
                    client_id, commercial_username, activity_type, status, is_primary
                ) VALUES (:clientId, 'comB', 'CREDIT', 'READ_ONLY', FALSE)
                """)
                .param("clientId", clientId)
                .update())
                .isInstanceOf(DataIntegrityViolationException.class);

        long cursor0 = pullService.getCapabilities().latestCursor();

        jdbc.sql("""
                UPDATE public.client_commercial_assignment
                SET status = 'INACTIVE', deactivated_at = NOW()
                WHERE client_id = :clientId AND commercial_username = 'comA' AND activity_type = 'CREDIT'
                """)
                .param("clientId", clientId)
                .update();

        var pull = pullService.pull(cursor0, "comA", null, 100);
        assertThat(pull.deletes()).noneMatch(del -> clientUid.equals(del.uid()));
        assertThat(pull.upserts()).anyMatch(record ->
                SyncEntityType.CLIENT.name().equals(record.entityType())
                        && clientUid.equals(record.uid())
                        && "INACTIVE".equals(record.payload().get("creditAssignmentStatus")));

        var bootstrap = hydrator.hydrateSingle(SyncEntityType.CLIENT, clientUid, 1L, "comA", null);
        assertThat(bootstrap).isNotNull();
        assertThat(bootstrap.payload().get("creditAssignmentStatus")).isEqualTo("INACTIVE");

        long cursorAfterInactive = pull.nextCursor();
        jdbc.sql("""
                DELETE FROM public.client_commercial_assignment
                WHERE client_id = :clientId AND commercial_username = 'comA' AND activity_type = 'CREDIT'
                """)
                .param("clientId", clientId)
                .update();
        var afterDelete = pullService.pull(cursorAfterInactive, "comA", null, 100);
        assertThat(afterDelete.deletes()).anyMatch(del -> clientUid.equals(del.uid()));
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

    private static Connection connect(String url) throws SQLException {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (true) {
            try {
                return DriverManager.getConnection(url, "elykia", "elykia");
            } catch (SQLException exception) {
                if (System.nanoTime() > deadline) {
                    throw exception;
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw exception;
                }
            }
        }
    }

    private static String freshDatabase(String name) throws SQLException {
        try (Connection connection = connect(jdbcUrl("elykia_test"));
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
            statement.execute("CREATE DATABASE " + name);
        }
        return jdbcUrl(name);
    }
}
