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

/** V2-K1 contre PostgreSQL réel : un minimum de pack resté à 200 redescend à 100. */
class V2K1MinimumStakeMigrationIntegrationTest extends IntegrationTestSupport {

    @Test
    void formerPackMinimumMovesToHundredAndConstraintsExist() throws Exception {
        String url = freshDatabase("v2k1_min_stake");
        flyway(url, "151").migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));
        jdbc.sql("""
                INSERT INTO parameters (reg_user_id, date_reg, visibility, parkey, parval, pardesc)
                VALUES ('SYSTEM', NOW(), 'ENABLED', 'TONTINE_PACK_MIN_DAILY_STAKE', '200', 'test')
                """).update();

        flyway(url, null).migrate();

        assertThat(jdbc.sql("SELECT parval FROM parameters WHERE parkey = 'TONTINE_PACK_MIN_DAILY_STAKE'")
                .query(String.class).single()).isEqualTo("100");
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM pg_constraint
                WHERE conname IN ('ck_tontine_pack_min_daily_stake', 'ck_tontine_member_formula_type')
                """).query(Integer.class).single()).isEqualTo(2);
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
