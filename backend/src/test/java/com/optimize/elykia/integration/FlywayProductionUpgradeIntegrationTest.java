package com.optimize.elykia.integration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Upgrade Flyway réel sur PostgreSQL (Testcontainers), sans contexte Spring.
 *
 * <ul>
 *   <li>Base vierge : tous les scripts passent, dans l'ordre.</li>
 *   <li>Base « production » : la base est d'abord amenée au niveau de {@code main}
 *       ({@code V063}, scripts repris à l'identique), avec des données, puis migrée
 *       jusqu'à la dernière version de la migration. La validation Flyway (sommes de
 *       contrôle, {@code out-of-order: false}) doit passer et les scripts de la migration
 *       ({@code V063_1}+) doivent s'appliquer sur ces données.</li>
 * </ul>
 *
 * La plage {@code V052}–{@code V061} est réservée aux correctifs de {@code main} : aucun
 * script de la migration ne doit s'y trouver (vérifié aussi en CI par
 * {@code .github/scripts/check-flyway-versions.py}).
 */
class FlywayProductionUpgradeIntegrationTest extends IntegrationTestSupport {

    /** Dernière version livrée en production par {@code main} au moment du report. */
    private static final String PRODUCTION_VERSION = "63";
    /** Scripts de main (plage V052–V061) reportés à l'identique dans la migration ; à compléter à chaque report. */
    private static final java.util.Set<Integer> MAIN_SCRIPTS_IN_RESERVED_RANGE =
            java.util.Set.of(52, 53, 54, 55, 56, 57, 58, 59, 60, 61);

    /**
     * Sommes de contrôle Flyway des scripts {@code V046}–{@code V051} de {@code main}
     * (valeurs de {@code flyway_schema_history} en production). Un écart ferait échouer
     * le démarrage de la migration sur la base de production.
     */
    private static final Map<String, Integer> PRODUCTION_CHECKSUMS = Map.of(
            "46", -1883791047,
            "47", -1307302729,
            "48", 73200396,
            "49", 651811411,
            "50", 1800952003,
            "51", -1873742943,
            "63", -211624024);

    /** Identique à la commande de docs/deployment-guide.md. */
    private static final String REALIGN_FORMER_V063 = """
            UPDATE flyway_schema_history
            SET version = '063.1', script = 'V063_1__commercial_stock_continuous_model.sql'
            WHERE version = '063' AND script = 'V063__commercial_stock_continuous_model.sql'
            """;

    @Test
    void migratesEmptyDatabaseToLatest() throws SQLException {
        Flyway flyway = flyway(freshDatabase("flyway_fresh"), null);

        flyway.migrate();

        assertThat(flyway.info().pending()).isEmpty();
        assertThat(Arrays.stream(flyway.info().applied()).map(MigrationInfo::getState))
                .allMatch(state -> state == MigrationState.SUCCESS);
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo(latestVersion(flyway));
    }

    @Test
    void upgradesProductionLevelDatabase() throws SQLException {
        String url = freshDatabase("flyway_production");

        // Données présentes avant le correctif V063, pour le jouer comme en production.
        flyway(url, "62").migrate();
        seedProductionData(url);
        Flyway production = flyway(url, PRODUCTION_VERSION);
        production.migrate();
        assertThat(production.info().current().getVersion()).isEqualTo(MigrationVersion.fromVersion(PRODUCTION_VERSION));

        Flyway migration = flyway(url, null);
        migration.migrate();

        assertThat(migration.info().pending()).isEmpty();
        assertThat(migration.info().current().getVersion().getVersion()).isEqualTo(latestVersion(migration));
        assertThat(Arrays.stream(migration.info().applied())
                .map(info -> info.getVersion().getMajor().intValue())
                .filter(version -> version >= 52 && version <= 61))
                .as("V052–V061 réservés à main : seuls les scripts reportés de main y figurent")
                .allMatch(MAIN_SCRIPTS_IN_RESERVED_RANGE::contains);

        try (Connection connection = connect(url);
             Statement statement = connection.createStatement()) {
            try (ResultSet rs = statement.executeQuery(
                    "SELECT society_share_adjustment_mode, code, kind, status, end_date FROM tontine_session WHERE year = 2026")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("MANDATORY");
                assertThat(rs.getString(2)).isNotBlank();
                assertThat(rs.getString(3)).isEqualTo("ANNUAL");
                // Correctif de production V063 : les livraisons restent possibles après la mise à niveau.
                assertThat(rs.getString(4)).isEqualTo("CLOSED");
                assertThat(rs.getString(5)).isEqualTo("2027-01-01");
            }
            // Doublon vide désactivé par V068, part validée par un utilisateur figée par V181.
            assertThat(rows(statement,
                    "SELECT id, visibility FROM tontine_member WHERE id IN (990001, 990002) ORDER BY id"))
                    .containsExactly("990001|ENABLED", "990002|DELETED");
            assertThat(rows(statement, """
                    SELECT society_share_status, society_share_override = society_share
                    FROM tontine_member WHERE id = 990003
                    """)).containsExactly("CONFIRMED|t");
            try (ResultSet rs = statement.executeQuery(
                    "SELECT society_share_status, society_share_computed FROM tontine_member WHERE id = 990001")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getString(1)).isEqualTo("AUTO");
            }
        }
    }

    /**
     * Ventes comptant payées mais pas encore remises à la mise en production : leur quantité est dans
     * {@code articles.reserved_quantity}, il leur faut une réservation moteur pour être livrées ou annulées.
     */
    @Test
    void pendingCashSalesKeepAnEngineReservationAfterUpgrade() throws SQLException {
        String url = freshDatabase("flyway_pending_cash_sales");
        flyway(url, "60").migrate();
        seedPendingCashSales(url);

        flyway(url, null).migrate();

        try (Connection connection = connect(url);
             Statement statement = connection.createStatement()) {
            assertThat(rows(statement, """
                    SELECT reference_id, article_id, quantity_requested, quantity_reserved, shortage_quantity, status
                    FROM warehouse_stock_reservation
                    WHERE reservation_type = 'CASH_SALE'
                    ORDER BY reference_id, article_id
                    """)).containsExactly(
                    "990101|990001|2|2|0|ACTIVE",
                    "990102|990001|1|1|0|ACTIVE",
                    "990103|990002|3|1|2|PARTIALLY_RESERVED",
                    "990104|990002|1|0|1|BACKORDERED",
                    "990105|990003|2|2|0|ACTIVE");
            // Le compteur repris n'est pas compté deux fois ; le reste de l'article 990003 reste sans origine.
            assertThat(rows(statement, """
                    SELECT article_id, reserved_quantity FROM warehouse_stock_position
                    WHERE article_id BETWEEN 990001 AND 990003 ORDER BY article_id
                    """)).containsExactly("990001|3", "990002|1", "990003|5");
        }
    }

    private static java.util.List<String> rows(Statement statement, String sql) throws SQLException {
        java.util.List<String> rows = new java.util.ArrayList<>();
        try (ResultSet rs = statement.executeQuery(sql)) {
            int columns = rs.getMetaData().getColumnCount();
            while (rs.next()) {
                java.util.List<String> values = new java.util.ArrayList<>();
                for (int column = 1; column <= columns; column++) {
                    values.add(rs.getString(column));
                }
                rows.add(String.join("|", values));
            }
        }
        return rows;
    }

    private static void seedPendingCashSales(String url) throws SQLException {
        try (Connection connection = connect(url);
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO articles (id, reg_user_id, date_reg, visibility, name, marque, model, type,
                                          purchase_price, selling_price, credit_sale_price, stock_quantity,
                                          reserved_quantity)
                    SELECT article.id, 'flyway-test', now(), 'ENABLED', article.name, 'Elykia', 'M', 'PACK',
                           100, 150, 180, article.stock, article.reserved
                    FROM (VALUES (990001, 'Riz', 10, 3), (990002, 'Huile', 1, 4), (990003, 'Sucre', 10, 5))
                             AS article(id, name, stock, reserved)
                    """);
            // 990106 : déjà remise ; 990107 : annulée. Aucune des deux ne réserve.
            statement.execute("""
                    INSERT INTO credit (id, reg_user_id, date_reg, visibility, reference, collector, type, status,
                                        client_type, pending_warehouse_delivery)
                    SELECT sale.id, 'flyway-test', TIMESTAMP '2026-12-01' + sale.day * INTERVAL '1 day', 'ENABLED',
                           'CSH-' || sale.id, 'commercial.prod', 'CASH', sale.status, 'CLIENT', sale.pending
                    FROM (VALUES (990101, 1, 'VALIDATED', true), (990102, 2, 'VALIDATED', true),
                                 (990103, 3, 'VALIDATED', true), (990104, 4, 'VALIDATED', true),
                                 (990105, 5, 'VALIDATED', true), (990106, 6, 'VALIDATED', false),
                                 (990107, 7, 'CANCELLED', true)) AS sale(id, day, status, pending)
                    """);
            // La vente 990101 porte deux lignes du même article : une seule réservation.
            statement.execute("""
                    INSERT INTO credit_articles (id, reg_user_id, date_reg, visibility, credit_id, articles_id,
                                                 quantity)
                    SELECT line.id, 'flyway-test', now(), 'ENABLED', line.credit_id, line.article_id, line.quantity
                    FROM (VALUES (990201, 990101, 990001, 1), (990202, 990101, 990001, 1),
                                 (990203, 990102, 990001, 1), (990204, 990103, 990002, 3),
                                 (990205, 990104, 990002, 1), (990206, 990105, 990003, 2),
                                 (990207, 990106, 990003, 1), (990208, 990107, 990003, 1))
                             AS line(id, credit_id, article_id, quantity)
                    """);
        }
    }

    @Test
    void productionScriptsKeepTheirChecksums() throws SQLException {
        Flyway flyway = flyway(freshDatabase("flyway_checksums"), null);
        int checked = 0;
        for (MigrationInfo info : flyway.info().all()) {
            Integer expected = PRODUCTION_CHECKSUMS.get(info.getVersion().getVersion().replaceFirst("^0+", ""));
            if (expected != null) {
                assertThat(info.getChecksum())
                        .as("Somme de contrôle de %s (identique à la production)", info.getScript())
                        .isEqualTo(expected);
                checked++;
            }
        }
        assertThat(checked).isEqualTo(PRODUCTION_CHECKSUMS.size());
    }

    /**
     * Bases de test ou de développement ayant appliqué l'ancien {@code V063} de la migration (stock commercial),
     * renuméroté {@code V063_1} : la procédure de docs/deployment-guide.md doit les remettre d'aplomb.
     */
    @Test
    void realignsDatabaseThatAppliedTheFormerV063() throws SQLException {
        String url = freshDatabase("flyway_former_v063");
        flyway(url, null).migrate();
        try (Connection connection = connect(url);
             Statement statement = connection.createStatement()) {
            statement.execute("DELETE FROM flyway_schema_history WHERE version = '063'");
            statement.execute("""
                    UPDATE flyway_schema_history
                    SET version = '063', script = 'V063__commercial_stock_continuous_model.sql'
                    WHERE version = '063.1'
                    """);
            statement.execute(REALIGN_FORMER_V063);
        }

        configuration(url, null).outOfOrder(true).load().migrate();

        Flyway next = flyway(url, null);
        next.validate();
        assertThat(next.info().pending()).isEmpty();
    }

    private static void seedProductionData(String url) throws SQLException {
        try (Connection connection = connect(url);
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    INSERT INTO tontine_session (id, reg_user_id, date_reg, visibility, year, start_date, end_date,
                                                 status)
                    VALUES (990001, 'flyway-test', now(), 'ENABLED', 2026, DATE '2026-01-01', DATE '2026-12-31',
                            'ACTIVE')
                    ON CONFLICT DO NOTHING
                    """);
            statement.execute("""
                    UPDATE tontine_session SET society_share_adjustment_mode = 'MANDATORY' WHERE year = 2026
                    """);
            statement.execute("""
                    INSERT INTO client (id, reg_user_id, date_reg, visibility, firstname, lastname, collector,
                                        client_type)
                    VALUES (990001, 'flyway-test', now(), 'ENABLED', 'Awa', 'Production', 'commercial.prod',
                            'CLIENT')
                    """);
            statement.execute("""
                    INSERT INTO tontine_member (id, reg_user_id, date_reg, visibility, delivery_status,
                                                registration_date, client_id, tontine_session_id, frequency,
                                                total_contribution, society_share)
                    VALUES (990001, 'flyway-test', now(), 'ENABLED', 'SESSION_INPROGRESS', now(), 990001,
                            (SELECT id FROM tontine_session WHERE year = 2026), 'DAILY', 3000, 300)
                    """);
            // Comme en production : une adhésion en double et vide, et une part validée par un utilisateur.
            statement.execute("""
                    INSERT INTO client (id, reg_user_id, date_reg, visibility, firstname, lastname, collector,
                                        client_type)
                    VALUES (990003, 'flyway-test', now(), 'ENABLED', 'Kofi', 'Production', 'commercial.prod',
                            'CLIENT')
                    """);
            statement.execute("""
                    INSERT INTO tontine_member (id, reg_user_id, date_reg, visibility, delivery_status,
                                                registration_date, client_id, tontine_session_id, frequency,
                                                total_contribution, society_share, society_share_status)
                    SELECT member.id, 'flyway-test', now(), 'ENABLED', 'SESSION_INPROGRESS', now(), member.client,
                           (SELECT id FROM tontine_session WHERE year = 2026), 'DAILY', member.total,
                           member.share, member.status
                    FROM (VALUES (990002, 990001, 0, 0, 'AUTO'), (990003, 990003, 6000, 200, 'CONFIRMED'))
                             AS member(id, client, total, share, status)
                    """);
        }
    }

    private static String latestVersion(Flyway flyway) {
        MigrationInfo[] all = flyway.info().all();
        return all[all.length - 1].getVersion().getVersion();
    }

    private static Flyway flyway(String url, String target) {
        return configuration(url, target).load();
    }

    private static FluentConfiguration configuration(String url, String target) {
        var configuration = Flyway.configure()
                .dataSource(url, "elykia", "elykia")
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .validateOnMigrate(true)
                .outOfOrder(false)
                .placeholders(Map.of("project", "optimize-elykia-core"));
        if (target != null) {
            configuration.target(target);
        }
        return configuration;
    }

    /** Le port TCP répond avant que PostgreSQL accepte les connexions : on patiente jusqu'à 60 s. */
    private static Connection connect(String url) throws SQLException {
        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(60).toNanos();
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
