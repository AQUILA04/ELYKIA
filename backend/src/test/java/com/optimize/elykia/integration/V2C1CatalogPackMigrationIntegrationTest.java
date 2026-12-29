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
 * Reprise V2-C1 contre PostgreSQL réel : offres liées, membre inchangé,
 * unicités et CHECK du catalogue.
 */
class V2C1CatalogPackMigrationIntegrationTest extends IntegrationTestSupport {

    @Test
    void reprisesExistingOffersAndKeepsMemberOnSameOffer() throws Exception {
        String url = freshDatabase("v2c1_catalog_reprise");
        flyway(url, "143").migrate();
        JdbcClient jdbc = jdbc(url);

        jdbc.sql("""
                INSERT INTO articles (id, reg_user_id, date_reg, visibility, name, marque, model, type,
                                      purchase_price, selling_price, credit_sale_price, stock_quantity, reserved_quantity)
                VALUES
                    (991001, 'test', NOW(), 'ENABLED', 'Riz C1', 'Riz', '25kg', 'RIZ', 10000, 12000, 12000, 10, 0),
                    (991002, 'test', NOW(), 'ENABLED', 'Huile C1', 'Huile', '5L', 'HUILE', 4000, 5000, 5000, 10, 0),
                    (991003, 'test', NOW(), 'ENABLED', 'Tomate C1', 'Tomate', '1kg', 'TOMATE', 800, 1000, 1000, 10, 0)
                """).update();

        jdbc.sql("""
                INSERT INTO tontine_session (id, reg_user_id, date_reg, visibility, year, start_date, end_date, status, name, code, kind)
                VALUES
                    (991001, 'test', NOW(), 'ENABLED', 2026, DATE '2026-01-01', DATE '2026-11-30', 'ACTIVE', 'Tontine 2026', 'TON-2026-C1', 'ANNUAL'),
                    (991002, 'test', NOW(), 'ENABLED', 2025, DATE '2025-01-01', DATE '2025-11-30', 'ENDED', 'Tontine 2025', 'TON-2025-C1', 'ANNUAL')
                """).update();

        jdbc.sql("""
                INSERT INTO tontine_pack (id, tontine_session_id, code, name, pack_price, associated_daily_stake, status, created_at, updated_at)
                VALUES
                    (991001, 991001, 'PACK-OR', 'Pack Or', 27000, 200, 'PUBLISHED', NOW(), NOW()),
                    (991002, 991002, 'PACK-OR', 'Pack Or', 25000, 200, 'PUBLISHED', NOW(), NOW()),
                    (991003, 991001, 'PACK-ALT', 'Pack Alt', 18000, 200, 'DRAFT', NOW(), NOW())
                """).update();

        jdbc.sql("""
                INSERT INTO tontine_pack_item (pack_id, article_id, article_name, sale_pack_mode, units_per_pack, quantity, tontine_unit_price, retail_line_amount)
                VALUES
                    (991001, 991001, 'Riz C1', 'UNIT', 1, 1, 12000, 12000),
                    (991001, 991002, 'Huile C1', 'UNIT', 1, 1, 5000, 5000),
                    (991002, 991001, 'Riz C1', 'UNIT', 1, 1, 12000, 12000),
                    (991002, 991002, 'Huile C1', 'UNIT', 1, 1, 5000, 5000),
                    (991003, 991001, 'Riz C1', 'UNIT', 1, 2, 12000, 24000),
                    (991003, 991003, 'Tomate C1', 'UNIT', 1, 1, 1000, 1000)
                """).update();

        jdbc.sql("""
                INSERT INTO client (id, reg_user_id, date_reg, visibility, firstname, lastname, collector, client_type)
                VALUES (991001, 'test', NOW(), 'ENABLED', 'Afi', 'C1', 'COM-C1', 'CLIENT')
                """).update();
        jdbc.sql("""
                INSERT INTO tontine_member (id, reg_user_id, date_reg, visibility, delivery_status, registration_date,
                                            client_id, tontine_session_id, frequency, tontine_pack_id, formula_type)
                VALUES (991001, 'test', NOW(), 'ENABLED', 'SESSION_INPROGRESS', NOW(), 991001, 991001, 'DAILY', 991001, 'PACK')
                """).update();

        flyway(url, null).migrate();

        Long memberPack = jdbc.sql("SELECT tontine_pack_id FROM tontine_member WHERE id = 991001").query(Long.class).single();
        assertThat(memberPack).isEqualTo(991001L);

        Long catalog2026 = jdbc.sql("SELECT catalog_pack_id FROM tontine_pack WHERE id = 991001").query(Long.class).single();
        Long catalog2025 = jdbc.sql("SELECT catalog_pack_id FROM tontine_pack WHERE id = 991002").query(Long.class).single();
        assertThat(catalog2026).isEqualTo(catalog2025);

        Integer itemCount = jdbc.sql("""
                SELECT COUNT(*) FROM tontine_pack_item WHERE pack_id = 991001
                """).query(Integer.class).single();
        assertThat(itemCount).isEqualTo(2);

        String catalogStatus = jdbc.sql("SELECT status FROM catalog_pack WHERE id = :id")
                .param("id", catalog2026).query(String.class).single();
        assertThat(catalogStatus).isEqualTo("ACTIVE");

        Integer versions = jdbc.sql("SELECT COUNT(*) FROM catalog_pack_version WHERE catalog_pack_id = :id")
                .param("id", catalog2026).query(Integer.class).single();
        assertThat(versions).isEqualTo(1);

        Long altCatalog = jdbc.sql("SELECT catalog_pack_id FROM tontine_pack WHERE id = 991003").query(Long.class).single();
        assertThat(altCatalog).isNotEqualTo(catalog2026);

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO catalog_pack (code, name, status, created_at, updated_at)
                VALUES ('PACK-OR', 'Doublon', 'DRAFT', NOW(), NOW())
                """).update()).hasMessageContaining("uq_catalog_pack_code");

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO catalog_pack_usage (catalog_pack_id, usage) VALUES (:id, 'LOYER')
                """).param("id", catalog2026).update()).hasMessageContaining("chk_catalog_pack_usage");

        Long versionId = jdbc.sql("SELECT current_version_id FROM catalog_pack WHERE id = :id")
                .param("id", catalog2026).query(Long.class).single();
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO catalog_pack_item (version_id, article_id, article_name, quantity)
                VALUES (:versionId, 991001, 'Riz C1', 0)
                """).param("versionId", versionId).update()).hasMessageContaining("chk_catalog_pack_item_quantity");

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO tontine_pack (tontine_session_id, code, name, pack_price, associated_daily_stake, status,
                                          catalog_pack_id, catalog_pack_version_id, created_at, updated_at)
                VALUES (991001, 'PACK-OR-2', 'Autre offre', 27000, 200, 'DRAFT', :catalogId, :versionId, NOW(), NOW())
                """).param("catalogId", catalog2026).param("versionId", versionId).update())
                .hasMessageContaining("uq_tontine_pack_session_catalog_pack");
    }

    @Test
    void storekeeperDraftPermissionIsGrantedAndActivateIsNot() throws Exception {
        String url = freshDatabase("v2c1_catalog_perms");
        flyway(url, "143").migrate();
        JdbcClient jdbc = jdbc(url);
        jdbc.sql("""
                INSERT INTO upro (reg_user_id, date_reg, visibility, name)
                SELECT 'test', NOW(), 'ENABLED', 'STOREKEEPER'
                WHERE NOT EXISTS (SELECT 1 FROM upro WHERE name = 'STOREKEEPER')
                """).update();
        jdbc.sql("""
                INSERT INTO upro (reg_user_id, date_reg, visibility, name)
                SELECT 'test', NOW(), 'ENABLED', 'GESTIONNAIRE'
                WHERE NOT EXISTS (SELECT 1 FROM upro WHERE name = 'GESTIONNAIRE')
                """).update();
        flyway(url, null).migrate();

        Integer draft = jdbc.sql("""
                SELECT COUNT(*) FROM uperm u
                JOIN upro_perms up ON up.permid = u.permid
                JOIN upro pr ON pr.proid = up.proid
                WHERE u.permnam = 'ROLE_CATALOG_PACK_DRAFT' AND pr.name = 'STOREKEEPER'
                """).query(Integer.class).single();
        Integer activate = jdbc.sql("""
                SELECT COUNT(*) FROM uperm u
                JOIN upro_perms up ON up.permid = u.permid
                JOIN upro pr ON pr.proid = up.proid
                WHERE u.permnam = 'ROLE_CATALOG_PACK_ACTIVATE' AND pr.name = 'STOREKEEPER'
                """).query(Integer.class).single();
        Integer managerActivate = jdbc.sql("""
                SELECT COUNT(*) FROM uperm u
                JOIN upro_perms up ON up.permid = u.permid
                JOIN upro pr ON pr.proid = up.proid
                WHERE u.permnam = 'ROLE_CATALOG_PACK_ACTIVATE' AND pr.name = 'GESTIONNAIRE'
                """).query(Integer.class).single();
        assertThat(draft).isEqualTo(1);
        assertThat(activate).isEqualTo(0);
        assertThat(managerActivate).isEqualTo(1);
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
