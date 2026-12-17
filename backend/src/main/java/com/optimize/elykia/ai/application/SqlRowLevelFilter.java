package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlValidationException;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Cloisonnement des données sans réécrire la requête du modèle : chaque table restreinte est
 * masquée par une CTE du même nom, limitée au périmètre de l'utilisateur. Toute lecture non
 * qualifiée (sous-requête, jointure, CTE, UNION…) résout donc la CTE filtrée ; les noms
 * qualifiés sont refusés par {@link SqlValidator}.
 */
@Component
@RequiredArgsConstructor
public class SqlRowLevelFilter {

    /** Référentiels sans donnée propre à un commercial. Toute autre table sans règle est vide pour lui. */
    private static final Set<String> COMMERCIAL_REFERENCE_TABLES = Set.of(
            "agency", "articles", "article_type", "article_category", "locality",
            "tontine_session", "tontine_pack", "tontine_article_price", "tontine_pack_agency");

    private static final List<String> OWNER_COLUMNS = List.of("commercial_username", "collector", "holder_username");

    private static final List<String> CLIENT_OWNER_COLUMNS = List.of(
            "collector", "tontine_collector", "agency_collector", "recovery_collector",
            "commercial_username", "credit_commercial_username", "tontine_commercial_username",
            "agency_commercial_username", "recovery_commercial_username");

    private final SchemaCatalogService schemaCatalogService;
    private final AiSqlSandbox sandbox;
    private final AiProperties aiProperties;

    /** Entoure la requête (déjà validée) des CTE de périmètre et du plafond de lignes. */
    public String apply(String sql, AiUserContext context) {
        String query = sql.trim();
        if (query.endsWith(";")) {
            query = query.substring(0, query.length() - 1).trim();
        }
        if (context.isAgencyScoped() && context.getAgencyId() == null) {
            throw new SqlValidationException("Aucune agence active n'est associée à votre session.");
        }
        Map<String, Set<String>> tables = sandbox.tables();
        List<String> scopes = new ArrayList<>();
        tables.forEach((table, columns) -> {
            String condition = condition(table, columns, tables, context);
            if (condition != null) {
                scopes.add("\"" + table + "\" AS (SELECT * FROM public." + table + " WHERE " + condition + ")");
            }
        });
        String with = scopes.isEmpty() ? "" : "WITH " + String.join(",\n", scopes) + "\n";
        return with + "SELECT * FROM (\n" + query + "\n) AS ai_result LIMIT "
                + Math.max(1, aiProperties.getSql().getMaxRows());
    }

    /** Condition de périmètre d'une table, ou {@code null} si elle est lisible sans restriction. */
    private String condition(String table, Set<String> columns, Map<String, Set<String>> tables,
                             AiUserContext context) {
        if (!schemaCatalogService.isTableAllowed(table, context)) {
            return "FALSE";
        }
        List<String> parts = new ArrayList<>();
        if (context.isCollectorScoped()) {
            String owner = ownerCondition(table, columns, tables, context.getUsername());
            if (owner != null) {
                parts.add(owner);
            }
        }
        if (context.isAgencyScoped()) {
            String agency = agencyCondition(columns, tables, context.getAgencyId());
            if (agency != null) {
                parts.add(agency);
            }
        }
        return parts.isEmpty() ? null : String.join(" AND ", parts);
    }

    private String ownerCondition(String table, Set<String> columns, Map<String, Set<String>> tables,
                                  String username) {
        String user = "'" + username.replace("'", "''") + "'";
        if ("client".equals(table)) {
            return anyEquals(CLIENT_OWNER_COLUMNS, columns, user);
        }
        String direct = anyEquals(OWNER_COLUMNS, columns, user);
        if (direct != null) {
            return direct;
        }
        if ("tontine_member".equals(table)) {
            List<String> parts = new ArrayList<>();
            if (tables.containsKey("client")) {
                parts.add("client_id IN (" + ownedIds("client", tables, username) + ")");
            }
            if (tables.containsKey("tontine_member_commercial_assignment")) {
                parts.add("id IN (SELECT tontine_member_id FROM public.tontine_member_commercial_assignment"
                        + " WHERE commercial_username = " + user + " AND status = 'ACTIVE')");
            }
            return parts.isEmpty() ? "FALSE" : "(" + String.join(" OR ", parts) + ")";
        }
        if (COMMERCIAL_REFERENCE_TABLES.contains(table)) {
            return null;
        }
        for (Map.Entry<String, String> parent : Map.of(
                "credit_id", "credit", "tontine_member_id", "tontine_member", "client_id", "client").entrySet()) {
            if (columns.contains(parent.getKey()) && tables.containsKey(parent.getValue())) {
                return parent.getKey() + " IN (" + ownedIds(parent.getValue(), tables, username) + ")";
            }
        }
        return "FALSE";
    }

    private String ownedIds(String parent, Map<String, Set<String>> tables, String username) {
        return "SELECT id FROM public." + parent + " WHERE "
                + ownerCondition(parent, tables.get(parent), tables, username);
    }

    private static String agencyCondition(Set<String> columns, Map<String, Set<String>> tables, Long agencyId) {
        if (columns.contains("agency_id")) {
            return "agency_id = " + agencyId.longValue();
        }
        if (columns.contains("source_agency_id") && columns.contains("target_agency_id")) {
            return "(source_agency_id = " + agencyId.longValue() + " OR target_agency_id = " + agencyId.longValue() + ")";
        }
        if (columns.contains("transfer_id") && tables.containsKey("warehouse_stock_transfer")) {
            return viaParent("transfer_id", "warehouse_stock_transfer", tables, agencyId);
        }
        if (columns.contains("credit_id") && tables.containsKey("credit")) {
            return viaParent("credit_id", "credit", tables, agencyId);
        }
        if (columns.contains("tontine_member_id") && tables.containsKey("tontine_member")) {
            return viaParent("tontine_member_id", "tontine_member", tables, agencyId);
        }
        if (columns.contains("client_id") && tables.containsKey("client")) {
            return viaParent("client_id", "client", tables, agencyId);
        }
        return null;
    }

    private static String viaParent(String column, String parent, Map<String, Set<String>> tables, Long agencyId) {
        String condition = agencyCondition(tables.get(parent), tables, agencyId);
        if (condition == null) {
            return null;
        }
        return column + " IN (SELECT id FROM public." + parent + " WHERE " + condition + ")";
    }

    private static String anyEquals(List<String> candidates, Set<String> columns, String value) {
        List<String> parts = candidates.stream()
                .filter(columns::contains)
                .map(column -> column + " = " + value)
                .toList();
        return parts.isEmpty() ? null : "(" + String.join(" OR ", parts) + ")";
    }
}
