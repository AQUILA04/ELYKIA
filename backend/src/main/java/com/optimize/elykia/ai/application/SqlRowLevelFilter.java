package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlValidationException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.Parenthesis;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.FromItem;
import net.sf.jsqlparser.statement.select.Join;
import net.sf.jsqlparser.statement.select.Limit;
import net.sf.jsqlparser.statement.select.ParenthesedSelect;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SetOperationList;
import net.sf.jsqlparser.statement.select.WithItem;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Applique le cloisonnement RLS (commercial + agence) et le plafond {@code LIMIT}
 * directement sur l'AST JSqlParser 5.4 (parenthésage systématique pour bloquer les
 * contournements {@code OR}, support CTE, sous-requêtes {@code FROM}/{@code JOIN} et {@code UNION}).
 */
@Component
@RequiredArgsConstructor
public class SqlRowLevelFilter {

    private final SchemaCatalogService schemaCatalogService;
    private final AiProperties aiProperties;

    public String apply(String sql, AiUserContext context) {
        String trimmed = sql.trim();
        if (trimmed.endsWith(";")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1).trim();
        }
        try {
            Statement statement = CCJSqlParserUtil.parse(trimmed);
            if (!(statement instanceof Select select)) {
                throw new SqlValidationException("Seules les requêtes SELECT sont autorisées.");
            }
            Map<String, String> collectorFilters = context.isCollectorScoped()
                    ? schemaCatalogService.tablesWithRowLevelFilter()
                    : Map.of();
            Set<String> agencyTables = context.isAgencyScoped()
                    ? schemaCatalogService.tablesWithAgencyFilter()
                    : Set.of();

            if (context.isAgencyScoped() && context.getAgencyId() == null) {
                throw new SqlValidationException("Aucune agence active n'est associée à votre session.");
            }

            rewriteSelect(select, context, collectorFilters, agencyTables);
            enforceMaxLimit(select, Math.max(1, aiProperties.getSql().getMaxRows()));
            return select.toString();
        } catch (JSQLParserException e) {
            throw new SqlValidationException("SQL invalide lors du filtrage de sécurité : " + e.getMessage());
        }
    }

    private void rewriteSelect(Select select, AiUserContext context,
                               Map<String, String> collectorFilters, Set<String> agencyTables) {
        if (select.getWithItemsList() != null) {
            for (WithItem<?> withItem : select.getWithItemsList()) {
                if (withItem.getSelect() != null) {
                    rewriteSelect(withItem.getSelect(), context, collectorFilters, agencyTables);
                }
            }
        }
        if (select instanceof PlainSelect plainSelect) {
            rewritePlainSelect(plainSelect, context, collectorFilters, agencyTables);
        } else if (select instanceof SetOperationList setOp && setOp.getSelects() != null) {
            for (Select branch : setOp.getSelects()) {
                rewriteSelect(branch, context, collectorFilters, agencyTables);
            }
        } else if (select instanceof ParenthesedSelect parenthesed && parenthesed.getSelect() != null) {
            rewriteSelect(parenthesed.getSelect(), context, collectorFilters, agencyTables);
        }
    }

    private void rewritePlainSelect(PlainSelect plainSelect, AiUserContext context,
                                    Map<String, String> collectorFilters, Set<String> agencyTables) {
        List<Table> tablesInScope = new ArrayList<>();
        collectFromItem(plainSelect.getFromItem(), tablesInScope, context, collectorFilters, agencyTables);
        if (plainSelect.getJoins() != null) {
            for (Join join : plainSelect.getJoins()) {
                collectFromItem(join.getFromItem(), tablesInScope, context, collectorFilters, agencyTables);
            }
        }

        List<Expression> predicates = new ArrayList<>();
        for (Table table : tablesInScope) {
            String rawName = normalizeTableName(table);
            Table qualifier = table.getAlias() != null && table.getAlias().getName() != null
                    ? new Table(table.getAlias().getName())
                    : new Table(table.getName());

            if (context.isCollectorScoped()) {
                String collectorCol = collectorFilters.get(rawName);
                if (collectorCol != null && !collectorCol.isBlank()) {
                    EqualsTo eq = new EqualsTo();
                    eq.setLeftExpression(new Column(qualifier, collectorCol));
                    eq.setRightExpression(new StringValue(context.getUsername()));
                    predicates.add(eq);
                }
            }
            if (context.isAgencyScoped() && agencyTables.contains(rawName)) {
                EqualsTo eq = new EqualsTo();
                eq.setLeftExpression(new Column(qualifier, "agency_id"));
                eq.setRightExpression(new LongValue(context.getAgencyId()));
                predicates.add(eq);
            }
        }

        if (predicates.isEmpty()) {
            return;
        }
        Expression combined = predicates.get(0);
        for (int i = 1; i < predicates.size(); i++) {
            combined = new AndExpression(combined, predicates.get(i));
        }
        Expression existingWhere = plainSelect.getWhere();
        if (existingWhere == null) {
            plainSelect.setWhere(combined);
        } else {
            Parenthesis wrapped = new Parenthesis();
            wrapped.add(existingWhere);
            plainSelect.setWhere(new AndExpression(wrapped, combined));
        }
    }

    private void collectFromItem(FromItem fromItem, List<Table> out, AiUserContext context,
                                 Map<String, String> collectorFilters, Set<String> agencyTables) {
        if (fromItem instanceof Table table) {
            out.add(table);
        } else if (fromItem instanceof ParenthesedSelect sub && sub.getSelect() != null) {
            rewriteSelect(sub.getSelect(), context, collectorFilters, agencyTables);
        }
    }

    private static String normalizeTableName(Table table) {
        String name = table.getName() != null ? table.getName().replace("\"", "").toLowerCase(Locale.ROOT) : "";
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1) : name;
    }

    private static void enforceMaxLimit(Select select, int maxRows) {
        Limit limit = select.getLimit();
        if (limit == null || limit.getRowCount() == null) {
            Limit enforced = new Limit();
            enforced.setRowCount(new LongValue(maxRows));
            select.setLimit(enforced);
            return;
        }
        if (limit.getRowCount() instanceof LongValue lv) {
            if (lv.getValue() > maxRows || lv.getValue() <= 0) {
                limit.setRowCount(new LongValue(maxRows));
            }
        } else {
            limit.setRowCount(new LongValue(maxRows));
        }
    }
}
