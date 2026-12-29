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
 * Index unique réel {@code uq_uacc_oauth2_issuer_subject} : deux comptes ne partagent
 * pas le même sujet, le retrait libère le sujet, une nouvelle liaison est possible.
 */
class G15OAuth2LinkConstraintIntegrationTest extends IntegrationTestSupport {

    @Test
    void uniqueOauth2SubjectIsReleasedByUnlinkAndCanBeBoundAgain() throws Exception {
        String url = freshDatabase("g15_oauth2_link");
        flyway(url).migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));

        jdbc.sql("""
                INSERT INTO upro (reg_user_id, date_reg, visibility, name)
                VALUES ('test', NOW(), 'ENABLED', 'G15_PROFIL')
                """).update();
        Long profilId = jdbc.sql("SELECT proid FROM upro WHERE name = 'G15_PROFIL'").query(Long.class).single();

        insertAccount(jdbc, profilId, "g15user1");
        insertAccount(jdbc, profilId, "g15user2");

        jdbc.sql("""
                UPDATE uacc
                SET oauth2_issuer = 'https://auth.test', oauth2_subject = 'sub-shared', oauth2_linked_at = NOW()
                WHERE accuser = 'g15user1'
                """).update();

        assertThatThrownBy(() -> jdbc.sql("""
                UPDATE uacc
                SET oauth2_issuer = 'https://auth.test', oauth2_subject = 'sub-shared', oauth2_linked_at = NOW()
                WHERE accuser = 'g15user2'
                """).update())
                .hasMessageContaining("uq_uacc_oauth2_issuer_subject");

        jdbc.sql("""
                UPDATE uacc
                SET oauth2_issuer = NULL, oauth2_subject = NULL, oauth2_linked_at = NULL
                WHERE accuser = 'g15user1'
                """).update();

        jdbc.sql("""
                UPDATE uacc
                SET oauth2_issuer = 'https://auth.test', oauth2_subject = 'sub-shared', oauth2_linked_at = NOW()
                WHERE accuser = 'g15user2'
                """).update();

        String boundUser = jdbc.sql("""
                SELECT accuser FROM uacc
                WHERE oauth2_issuer = 'https://auth.test' AND oauth2_subject = 'sub-shared'
                """).query(String.class).single();
        assertThat(boundUser).isEqualTo("g15user2");

        jdbc.sql("""
                UPDATE uacc
                SET oauth2_issuer = NULL, oauth2_subject = NULL, oauth2_linked_at = NULL
                WHERE accuser = 'g15user2'
                """).update();
        jdbc.sql("""
                UPDATE uacc
                SET oauth2_issuer = 'https://auth.test', oauth2_subject = 'sub-shared', oauth2_linked_at = NOW()
                WHERE accuser = 'g15user1'
                """).update();

        String rebound = jdbc.sql("SELECT oauth2_subject FROM uacc WHERE accuser = 'g15user1'")
                .query(String.class)
                .single();
        assertThat(rebound).isEqualTo("sub-shared");
        Long unlinkedCount = jdbc.sql("""
                SELECT COUNT(*) FROM uacc
                WHERE accuser IN ('g15user1', 'g15user2') AND oauth2_subject IS NULL
                """).query(Long.class).single();
        assertThat(unlinkedCount).isEqualTo(1L);
    }

    private static void insertAccount(JdbcClient jdbc, Long profilId, String username) {
        jdbc.sql("""
                INSERT INTO uacc (reg_user_id, date_reg, visibility, accpass, accuser, proid, active)
                VALUES ('test', NOW(), 'ENABLED', 'hash', :username, :profilId, TRUE)
                """).param("username", username).param("profilId", profilId).update();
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
