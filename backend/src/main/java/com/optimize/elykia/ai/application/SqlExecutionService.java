package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.SqlQueryResult;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Exécute les requêtes SQL IA en lecture seule stricte via {@link JdbcClient} (Spring Framework 7 / Boot 4) :
 * - instance {@link JdbcClient} dédiée (ne mute aucun bean singleton partagé),
 * - transaction courte {@code readOnly = true} ({@code REQUIRES_NEW}),
 * - transaction PostgreSQL {@code READ ONLY}, {@code statement_timeout} et rôle restreint
 *   {@link AiSqlSandbox#ROLE}.
 */
@Service
@Slf4j
public class SqlExecutionService {

    private final JdbcClient readOnlyJdbcClient;
    private final TransactionTemplate readOnlyTxTemplate;
    private final AiProperties aiProperties;
    private final AiSqlSandbox sandbox;

    public SqlExecutionService(DataSource dataSource,
                               PlatformTransactionManager transactionManager,
                               AiProperties aiProperties,
                               AiSqlSandbox sandbox) {
        this.sandbox = sandbox;
        this.readOnlyJdbcClient = JdbcClient.create(dataSource);
        this.aiProperties = aiProperties;
        this.readOnlyTxTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTxTemplate.setReadOnly(true);
        this.readOnlyTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public SqlQueryResult execute(String sql) {
        int timeoutSeconds = Math.max(1, aiProperties.getSql().getTimeoutSeconds());
        int maxRows = Math.max(1, aiProperties.getSql().getMaxRows());
        int timeoutMs = timeoutSeconds * 1000;
        sandbox.tables(); // rôle et droits prêts, sinon échec fermé

        List<Map<String, Object>> rows = readOnlyTxTemplate.execute(status -> {
            readOnlyJdbcClient.sql("SET TRANSACTION READ ONLY").update();
            readOnlyJdbcClient.sql("SET LOCAL statement_timeout = '" + timeoutMs + "ms'").update();
            readOnlyJdbcClient.sql("SET LOCAL ROLE " + AiSqlSandbox.ROLE).update();
            return readOnlyJdbcClient.sql(sql).query().listOfRows();
        });

        if (rows == null) {
            rows = List.of();
        }
        if (rows.size() > maxRows) {
            rows = new ArrayList<>(rows.subList(0, maxRows));
        }
        List<String> columns = rows.isEmpty()
                ? List.of()
                : new ArrayList<>(rows.get(0).keySet());
        List<Map<String, Object>> normalized = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            normalized.add(new LinkedHashMap<>(row));
        }
        return SqlQueryResult.builder()
                .columns(columns)
                .rows(normalized)
                .rowCount(normalized.size())
                .executedSql(sql)
                .build();
    }
}
