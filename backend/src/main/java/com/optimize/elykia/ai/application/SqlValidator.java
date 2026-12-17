package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlValidationException;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.expression.Function;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validation SQL basée sur l'AST JSqlParser 5.4 (élimine les faux positifs
 * de recherche textuelle comme {@code created_at}/{@code updated_at}).
 */
@Component
@RequiredArgsConstructor
public class SqlValidator {

    private static final Pattern MULTI_STATEMENT = Pattern.compile(";");
    private static final Set<String> FORBIDDEN_FUNCTIONS = Set.of(
            "pg_sleep", "pg_sleep_for", "pg_sleep_until",
            "pg_read_file", "pg_read_binary_file", "pg_ls_dir", "pg_ls_logdir",
            "pg_stat_file", "pg_terminate_backend", "pg_cancel_backend",
            "pg_reload_conf", "pg_rotate_logfile", "set_config", "current_setting",
            "query_to_xml", "query_to_json", "table_to_xml",
            "lo_import", "lo_export", "lo_get", "lo_put", "lo_unlink",
            "dblink", "dblink_exec", "dblink_connect", "dblink_open"
    );

    private static final Set<String> FORBIDDEN_SCHEMAS = Set.of(
            "pg_catalog", "information_schema", "pg_toast"
    );

    private final SchemaCatalogService schemaCatalogService;

    public void validate(String sql) {
        validate(sql, null);
    }

    public void validate(String sql, AiUserContext context) {
        if (sql == null || sql.isBlank()) {
            throw new SqlValidationException("Requête SQL vide.");
        }
        String trimmed = stripTrailingSemicolon(sql.trim());
        if (MULTI_STATEMENT.matcher(trimmed).find()) {
            throw new SqlValidationException("Une seule instruction SQL est autorisée.");
        }
        try {
            Statement statement = CCJSqlParserUtil.parse(trimmed);
            if (!(statement instanceof Select select)) {
                throw new SqlValidationException("Seules les requêtes SELECT sont autorisées.");
            }
            Set<String> cteNames = collectCteNames(select);
            validateNoForbiddenFunctions(select);
            validateTables(select, cteNames, context);
        } catch (JSQLParserException e) {
            throw new SqlValidationException("SQL invalide : " + e.getMessage());
        }
    }

    private static String stripTrailingSemicolon(String sql) {
        if (sql.endsWith(";")) {
            return sql.substring(0, sql.length() - 1).trim();
        }
        return sql;
    }

    private static Set<String> collectCteNames(Select select) {
        Set<String> cteNames = new HashSet<>();
        if (select.getWithItemsList() != null) {
            for (WithItem<?> item : select.getWithItemsList()) {
                if (item.getAlias() != null && item.getAlias().getName() != null) {
                    cteNames.add(item.getAlias().getName().replace("\"", "").toLowerCase(Locale.ROOT));
                }
            }
        }
        return cteNames;
    }

    private void validateTables(Select select, Set<String> cteNames, AiUserContext context) {
        TablesNamesFinder<Void> finder = new TablesNamesFinder<>();
        Set<String> tables = finder.getTables((Statement) select);
        for (String table : tables) {
            String normalized = table.replace("\"", "").toLowerCase(Locale.ROOT);
            if (normalized.contains(".")) {
                String schema = normalized.substring(0, normalized.lastIndexOf('.'));
                if (FORBIDDEN_SCHEMAS.contains(schema)) {
                    throw new SqlValidationException("Schéma non autorisé : " + schema);
                }
                normalized = normalized.substring(normalized.lastIndexOf('.') + 1);
            }
            if (cteNames.contains(normalized)) {
                continue;
            }
            boolean allowed = context != null
                    ? schemaCatalogService.isTableAllowed(normalized, context)
                    : schemaCatalogService.isTableAllowed(normalized);
            if (!allowed) {
                throw new SqlValidationException("Table non autorisée : " + normalized);
            }
        }
    }

    private static void validateNoForbiddenFunctions(Select select) {
        String lowerSql = select.toString().toLowerCase(Locale.ROOT);
        for (String fn : FORBIDDEN_FUNCTIONS) {
            if (Pattern.compile("\\b" + Pattern.quote(fn) + "\\s*\\(").matcher(lowerSql).find()) {
                throw new SqlValidationException("Fonction SQL interdite : " + fn);
            }
        }
        if (select.getPlainSelect() != null && select.getPlainSelect().getWhere() != null) {
            select.getPlainSelect().getWhere().accept(new ExpressionVisitorAdapter<Void>() {
                @Override
                public <S> Void visit(Function function, S context) {
                    String name = function.getName() != null ? function.getName().toLowerCase(Locale.ROOT) : "";
                    if (FORBIDDEN_FUNCTIONS.contains(name) || name.startsWith("dblink") || name.startsWith("pg_")) {
                        throw new SqlValidationException("Fonction SQL interdite : " + name);
                    }
                    return super.visit(function, context);
                }
            });
        }
    }
}
