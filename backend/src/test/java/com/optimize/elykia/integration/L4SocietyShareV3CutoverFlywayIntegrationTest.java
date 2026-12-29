package com.optimize.elykia.integration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V138 pose un marqueur et ne change pas une politique encore en V2.
 * Une base déjà en V3 reçoit le marqueur DONE.
 */
class L4SocietyShareV3CutoverFlywayIntegrationTest extends IntegrationTestSupport {

    @Test
    void v138LeavesV2UntouchedAndMarksCutoverPending() throws Exception {
        String url = freshDatabase("l4_v3_cutover_v2");
        flyway(url, "137").migrate();
        JdbcClient jdbc = jdbc(url);
        jdbc.sql("""
                INSERT INTO parameters (parkey, parval, pardesc, visibility, reg_user_id, date_reg)
                VALUES ('TONTINE_SOCIETY_SHARE_VERSION', 'V2', 'politique courante', 'ENABLED', 'test', NOW())
                """).update();

        flyway(url, null).migrate();

        assertThat(jdbc.sql("SELECT parval FROM parameters WHERE parkey = 'TONTINE_SOCIETY_SHARE_VERSION'")
                .query(String.class).single()).isEqualTo("V2");
        assertThat(jdbc.sql("SELECT parval FROM parameters WHERE parkey = 'TONTINE_SOCIETY_SHARE_V3_CUTOVER'")
                .query(String.class).single()).isEqualTo("PENDING");
    }

    @Test
    void v138MarksCutoverDoneWhenAlreadyV3() throws Exception {
        String url = freshDatabase("l4_v3_cutover_v3");
        flyway(url, "137").migrate();
        JdbcClient jdbc = jdbc(url);
        jdbc.sql("""
                INSERT INTO parameters (parkey, parval, pardesc, visibility, reg_user_id, date_reg)
                VALUES ('TONTINE_SOCIETY_SHARE_VERSION', 'V3', 'politique courante', 'ENABLED', 'test', NOW())
                """).update();

        flyway(url, null).migrate();

        assertThat(jdbc.sql("SELECT parval FROM parameters WHERE parkey = 'TONTINE_SOCIETY_SHARE_VERSION'")
                .query(String.class).single()).isEqualTo("V3");
        assertThat(jdbc.sql("SELECT parval FROM parameters WHERE parkey = 'TONTINE_SOCIETY_SHARE_V3_CUTOVER'")
                .query(String.class).single()).isEqualTo("DONE");
    }

    private static JdbcClient jdbc(String url) {
        return JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));
    }

    private static Flyway flyway(String url, String target) {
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
        return configuration.load();
    }

    private static String freshDatabase(String name) throws SQLException {
        try (Connection connection = connect(jdbcUrl("elykia_test"));
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
            statement.execute("CREATE DATABASE " + name);
        }
        return jdbcUrl(name);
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
}
