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

/** V2-C2 contre PostgreSQL réel : fenêtre d'adhésion et réservation du code par les seules offres vivantes. */
class V2C2OfferWindowMigrationIntegrationTest extends IntegrationTestSupport {

    @Test
    void archivedDraftFreesItsCodeAndCatalogPackAndTheWindowIsChecked() throws Exception {
        String url = freshDatabase("v2c2_offer_window");
        flyway(url).migrate();
        JdbcClient jdbc = jdbc(url);

        jdbc.sql("""
                INSERT INTO tontine_session (id, reg_user_id, date_reg, visibility, year, start_date, end_date, status, name, code, kind)
                VALUES (992001, 'test', NOW(), 'ENABLED', 2027, DATE '2027-01-01', DATE '2027-11-30', 'ACTIVE', 'Tontine 2027', 'TON-2027-C2', 'ANNUAL')
                """).update();
        jdbc.sql("INSERT INTO catalog_pack (id, code, name, status) VALUES (992001, 'PACK-C2', 'Pack C2', 'ACTIVE')").update();
        jdbc.sql("INSERT INTO catalog_pack_version (id, catalog_pack_id, version_number) VALUES (992001, 992001, 1)").update();
        String insert = """
                INSERT INTO tontine_pack (tontine_session_id, code, name, pack_price, status, created_at, updated_at,
                                          catalog_pack_id, catalog_pack_version_id)
                VALUES (992001, 'PACK-C2', 'Pack C2', 27000, :status, NOW(), NOW(), 992001, 992001)
                """;

        jdbc.sql(insert).param("status", "ARCHIVED").update();
        jdbc.sql(insert).param("status", "DRAFT").update();

        assertThatThrownBy(() -> jdbc.sql(insert).param("status", "DRAFT").update())
                .hasMessageContaining("uq_tontine_pack_session");
        assertThatThrownBy(() -> jdbc.sql("""
                UPDATE tontine_pack SET enrollment_start_date = DATE '2027-03-01',
                                        enrollment_end_date = DATE '2027-02-01'
                """).update()).hasMessageContaining("chk_tontine_pack_enrollment_window");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM tontine_pack WHERE tontine_session_id = 992001")
                .query(Integer.class).single()).isEqualTo(2);
    }

    private static JdbcClient jdbc(String url) {
        return JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));
    }

    private static Flyway flyway(String url) {
        return flyway(url, null);
    }

    private static Flyway flyway(String url, String target) {
        var config = Flyway.configure()
                .dataSource(url, "elykia", "elykia")
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .validateOnMigrate(true)
                .outOfOrder(false)
                .placeholders(Map.of("project", "optimize-elykia-core"));
        if (target != null) {
            config.target(target);
        }
        return config.load();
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
