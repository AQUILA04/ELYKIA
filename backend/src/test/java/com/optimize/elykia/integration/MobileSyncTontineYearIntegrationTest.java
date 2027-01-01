package com.optimize.elykia.integration;

import com.optimize.elykia.mobilesync.application.MobileSyncHydratorService;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import org.flywaydb.core.Flyway;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Map;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MobileSyncTontineYearIntegrationTest extends IntegrationTestSupport {

    private static final String COLLECTOR = "commercial.sync.year";

    @Test
    void phoneOnlyReceivesTheCurrentYearTontine() throws Exception {
        String url = freshDatabase("mobile_sync_tontine_year");
        flyway(url).migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));
        jdbc.sql("""
                INSERT INTO client (id, reg_user_id, date_reg, visibility, firstname, lastname, collector, client_type)
                VALUES (990001, 'test', now(), 'ENABLED', 'Client', 'Sync', 'commercial.sync.year', 'CLIENT')
                """).update();
        // Une édition passée (2098) et l'édition de l'année du serveur (2099), le même client inscrit aux deux.
        for (int year : new int[] {2098, 2099}) {
            jdbc.sql("""
                    INSERT INTO tontine_session (id, reg_user_id, date_reg, visibility, year, name, code, kind,
                                                 start_date, end_date, status)
                    VALUES (:id, 'test', now(), 'ENABLED', :id, 'Session', 'SYNC-' || :id, 'ANNUAL',
                            make_date(:id, 1, 1), make_date(:id, 12, 31), 'ACTIVE')
                    """).param("id", year).update();
            jdbc.sql("""
                    INSERT INTO tontine_member (id, reg_user_id, date_reg, visibility, delivery_status,
                                                registration_date, client_id, tontine_session_id, frequency)
                    VALUES (:id, 'test', now(), 'ENABLED', 'SESSION_INPROGRESS', now(), 990001, :id, 'DAILY')
                    """).param("id", year).update();
        }
        MobileSyncHydratorService hydrator = new MobileSyncHydratorService(
                jdbc, Clock.fixed(Instant.parse("2099-01-01T08:00:00Z"), ZoneOffset.UTC));

        assertThat(ids(hydrator, SyncEntityType.TONTINE_SESSION)).containsExactly(2099L);
        assertThat(ids(hydrator, SyncEntityType.TONTINE_MEMBER)).containsExactly(2099L);
        // Les autres domaines tontine doivent aussi s'exécuter avec le filtre d'année.
        for (SyncEntityType type : List.of(SyncEntityType.TONTINE_PACK, SyncEntityType.TONTINE_COLLECTION,
                SyncEntityType.TONTINE_DELIVERY, SyncEntityType.TONTINE_AMOUNT_HISTORY)) {
            assertThat(ids(hydrator, type)).isEmpty();
        }
    }

    private static List<Long> ids(MobileSyncHydratorService hydrator, SyncEntityType type) {
        return hydrator.hydrateBootstrapPage(type, COLLECTOR, null, 0L, 500, 0L).items().stream()
                .map(item -> item.serverId())
                .toList();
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
