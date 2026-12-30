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

/** V2-C3 contre PostgreSQL réel : les offres crédit et comptant ne peuvent ni être vendables ni doublées. */
class V2C3PackOfferMigrationIntegrationTest extends IntegrationTestSupport {

    @Test
    void creditOffersStayDraftAndUnique() throws Exception {
        String url = freshDatabase("v2c3_pack_offer");
        flyway(url).migrate();
        JdbcClient jdbc = jdbc(url);
        jdbc.sql("INSERT INTO catalog_pack (id, code, name, status) VALUES (993001, 'PACK-C3', 'Pack C3', 'ACTIVE')").update();
        jdbc.sql("INSERT INTO catalog_pack_version (id, catalog_pack_id, version_number) VALUES (993001, 993001, 1)").update();
        String insert = """
                INSERT INTO pack_offer (catalog_pack_id, catalog_pack_version_id, operation, pack_price, status)
                VALUES (993001, 993001, :operation, :price, :status)
                """;

        jdbc.sql(insert).param("operation", "CREDIT").param("price", 25000).param("status", "DRAFT").update();

        assertThatThrownBy(() -> jdbc.sql(insert).param("operation", "CREDIT").param("price", 26000)
                .param("status", "DRAFT").update()).hasMessageContaining("uq_pack_offer_scope");
        assertThatThrownBy(() -> jdbc.sql(insert).param("operation", "CASH").param("price", 25000)
                .param("status", "PUBLISHED").update()).hasMessageContaining("chk_pack_offer_status");
        assertThatThrownBy(() -> jdbc.sql(insert).param("operation", "CASH").param("price", 0)
                .param("status", "DRAFT").update()).hasMessageContaining("chk_pack_offer_price");
        assertThatThrownBy(() -> jdbc.sql(insert).param("operation", "TONTINE").param("price", 25000)
                .param("status", "DRAFT").update()).hasMessageContaining("chk_pack_offer_operation");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM pack_offer").query(Integer.class).single()).isEqualTo(1);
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
