package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlQueryResult;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Sécurité du SQL IA vérifiée sur un PostgreSQL réel, migré par Flyway (image pgvector du déploiement). */
class AiSqlSandboxIntegrationTest {

    private static final GenericContainer<?> POSTGRES =
            new GenericContainer<>(DockerImageName.parse("pgvector/pgvector:pg15"))
                    .withEnv("POSTGRES_DB", "ai").withEnv("POSTGRES_USER", "ai").withEnv("POSTGRES_PASSWORD", "ai")
                    .withExposedPorts(5432)
                    .waitingFor(Wait.forLogMessage(".*database system is ready to accept connections.*\\n", 2));

    private static JdbcTemplate jdbc;
    private static SqlValidator validator;
    private static SqlRowLevelFilter filter;
    private static SqlExecutionService execution;

    private final AiUserContext admin = AiUserContext.builder().username("admin").profil("ADMIN").build();
    private final AiUserContext commercial = AiUserContext.builder().username("com1").profil("PROMOTER")
            .collectorScoped(true).agencyScoped(true).agencyId(1L).build();

    @BeforeAll
    static void migrate() {
        POSTGRES.start();
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                "jdbc:postgresql://" + POSTGRES.getHost() + ":" + POSTGRES.getMappedPort(5432) + "/ai", "ai", "ai");
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .placeholders(Map.of("project", "optimize-elykia-core")).load().migrate();
        jdbc = new JdbcTemplate(dataSource);

        for (String table : List.of("client", "credit", "credit_timeline")) {
            jdbc.queryForList("""
                            SELECT column_name FROM information_schema.columns
                            WHERE table_schema = 'public' AND table_name = ? AND is_nullable = 'NO'
                              AND column_name <> 'id'""", String.class, table)
                    .forEach(column -> jdbc.execute(
                            "ALTER TABLE " + table + " ALTER COLUMN " + column + " DROP NOT NULL"));
        }
        // Un seul envoi : DriverManagerDataSource ouvre une connexion par appel.
        jdbc.execute("""
                SET session_replication_role = replica;
                INSERT INTO client (id, collector, agency_id) VALUES (1, 'com1', 1), (2, 'com2', 1);
                INSERT INTO credit (id, client_id, collector, commercial_username, agency_id)
                VALUES (1, 1, 'com1', 'com1', 1), (2, 2, 'com2', 'com2', 1), (3, 1, 'com1', 'com1', 2);
                INSERT INTO credit_timeline (id, credit_id, amount, collector, commercial_username)
                VALUES (1, 1, 100, 'com1', 'com1'), (2, 2, 1000, 'com2', 'com2'), (3, 3, 10000, 'com1', 'com1');""");

        SchemaCatalogService catalog = new SchemaCatalogService(new ObjectMapper());
        catalog.load();
        DataSourceTransactionManager transactions = new DataSourceTransactionManager(dataSource);
        AiProperties properties = new AiProperties();
        AiSqlSandbox sandbox = new AiSqlSandbox(dataSource, transactions, catalog);
        validator = new SqlValidator(catalog);
        filter = new SqlRowLevelFilter(catalog, sandbox, properties);
        execution = new SqlExecutionService(dataSource, transactions, properties, sandbox);
    }

    @AfterAll
    static void stop() {
        POSTGRES.stop();
    }

    private SqlQueryResult run(String sql, AiUserContext context) {
        validator.validate(sql, context);
        return execution.execute(filter.apply(sql, context));
    }

    private Object single(String sql, AiUserContext context) {
        return run(sql, context).getRows().getFirst().values().iterator().next();
    }

    @Test
    void commercialOnlyReadsOwnAgencyRowsWhateverTheQueryShape() {
        for (String sql : List.of(
                "SELECT SUM(amount) FROM credit_timeline",
                "SELECT (SELECT SUM(amount) FROM credit_timeline) AS total",
                "SELECT SUM(t.amount) FROM (credit_timeline t JOIN credit c ON c.id = t.credit_id)",
                "SELECT SUM(amount) FROM credit_timeline WHERE credit_id IN (SELECT id FROM credit) OR 1 = 1",
                "WITH x AS (SELECT amount FROM credit_timeline) SELECT SUM(amount) FROM x",
                "SELECT SUM(amount) FROM \"credit_timeline\"")) {
            assertThat(((Number) single(sql, commercial)).intValue()).as(sql).isEqualTo(100);
        }
        assertThat(((Number) single("SELECT COUNT(*) FROM client", commercial)).intValue()).isEqualTo(1);
        assertThat(((Number) single("SELECT SUM(amount) FROM credit_timeline", admin)).intValue()).isEqualTo(11100);
    }

    @Test
    void databaseRoleBlocksSecretsEvenIfApplicationChecksAreBypassed() {
        for (String sql : List.of(
                "SELECT * FROM users",
                "SELECT * FROM public.ai_provider_config",
                "SELECT pg_read_file('/etc/passwd')",
                "SELECT query_to_xml('select * from users', true, true, '')",
                "SELECT database_to_xml(true, true, '') FROM users")) {
            assertThatThrownBy(() -> execution.execute(sql)).as(sql).isInstanceOf(DataAccessException.class);
        }
        assertThat(jdbc.queryForObject("SELECT current_user", String.class)).isEqualTo("ai");
    }

    @Test
    void everyFewShotExampleRunsOnTheRealSchema() throws Exception {
        var examples = new ObjectMapper().readTree(
                getClass().getResourceAsStream("/ai/sql-examples.json"));
        List<String> failures = new ArrayList<>();
        for (var domain : examples.path("domains")) {
            for (var example : domain.path("examples")) {
                String sql = example.path("sql").asString();
                for (AiUserContext context : Set.of(admin, commercial)) {
                    try {
                        run(sql, context);
                    } catch (Exception e) {
                        failures.add(context.getUsername() + " | " + sql + " | " + e.getMessage());
                    }
                }
            }
        }
        assertThat(failures).isEmpty();
    }

    @Test
    void catalogOnlyDescribesExistingTablesAndColumns() throws Exception {
        var catalog = new ObjectMapper().readTree(getClass().getResourceAsStream("/ai/schema-catalog.json"));
        List<String> missing = new ArrayList<>();
        for (var table : catalog.path("tables")) {
            String name = table.path("name").asString();
            List<String> actual = jdbc.queryForList("""
                    SELECT column_name FROM information_schema.columns
                    WHERE table_schema = 'public' AND table_name = ?""", String.class, name);
            if (actual.isEmpty()) {
                missing.add(name);
                continue;
            }
            for (var column : table.path("columns")) {
                String columnName = column.isString() ? column.asString() : column.path("name").asString();
                if (!actual.contains(columnName)) {
                    missing.add(name + "." + columnName);
                }
            }
        }
        assertThat(missing).isEmpty();
    }
}
