package com.optimize.elykia.ai.application;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;

/**
 * Prépare le rôle PostgreSQL restreint sous lequel s'exécute le SQL généré par l'IA.
 * <p>
 * Le rôle n'a que {@code SELECT} sur les tables du catalogue IA : même si un contrôle applicatif
 * est contourné, les comptes, secrets et fichiers du serveur restent hors d'atteinte.
 * La préparation a lieu au premier usage et échoue fermée (aucune requête sans rôle).
 */
@Component
@Slf4j
public class AiSqlSandbox {

    public static final String ROLE = "elykia_ai_reader";
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]*");

    private final JdbcClient jdbcClient;
    private final TransactionTemplate transaction;
    private final SchemaCatalogService schemaCatalogService;
    private final ReentrantLock lock = new ReentrantLock();
    private volatile Map<String, Set<String>> tables;

    public AiSqlSandbox(DataSource dataSource, PlatformTransactionManager transactionManager,
                        SchemaCatalogService schemaCatalogService) {
        this.jdbcClient = JdbcClient.create(dataSource);
        this.schemaCatalogService = schemaCatalogService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Tables lisibles par l'IA (catalogue ∩ base réelle) avec leurs colonnes. */
    public Map<String, Set<String>> tables() {
        Map<String, Set<String>> current = tables;
        if (current != null) {
            return current;
        }
        lock.lock();
        try {
            if (tables == null) {
                tables = transaction.execute(status -> provision());
            }
            return tables;
        } finally {
            lock.unlock();
        }
    }

    private Map<String, Set<String>> provision() {
        Set<String> allowed = schemaCatalogService.getAllowedTables();
        Map<String, Set<String>> found = new LinkedHashMap<>();
        jdbcClient.sql("""
                        SELECT table_name, column_name FROM information_schema.columns
                        WHERE table_schema = 'public'
                        ORDER BY table_name, ordinal_position""")
                .query((rs, i) -> new String[]{rs.getString(1), rs.getString(2)})
                .list()
                .forEach(row -> {
                    if (allowed.contains(row[0]) && IDENTIFIER.matcher(row[0]).matches()) {
                        found.computeIfAbsent(row[0], k -> new LinkedHashSet<>()).add(row[1]);
                    }
                });

        execute("""
                DO $$
                BEGIN
                    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'elykia_ai_reader') THEN
                        CREATE ROLE elykia_ai_reader NOLOGIN;
                    END IF;
                    IF NOT pg_has_role(current_user, 'elykia_ai_reader', 'MEMBER') THEN
                        EXECUTE format('GRANT elykia_ai_reader TO %I', current_user);
                    END IF;
                END
                $$""");
        execute("GRANT USAGE ON SCHEMA public TO " + ROLE);
        execute("REVOKE ALL ON ALL TABLES IN SCHEMA public FROM " + ROLE);
        found.keySet().forEach(table -> execute("GRANT SELECT ON public." + table + " TO " + ROLE));
        log.info("AI SQL sandbox ready: role {} with SELECT on {} tables", ROLE, found.size());
        return Collections.unmodifiableMap(found);
    }

    private void execute(String sql) {
        jdbcClient.sql(sql).update();
    }
}
