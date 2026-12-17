package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Charge et indexe {@code ai/schema-catalog.json} :
 * - cache en mémoire des filtres RLS ({@code rowLevelFilter}) et multi-agences ({@code agency_id}),
 * - contrôle d'accès par table (masquage des tables RH/paie aux profils non autorisés),
 * - schema pruning (sélection des tables pertinentes par domaine et mots-clés pour réduire les tokens).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SchemaCatalogService {

    private static final int DEFAULT_MAX_PRUNED_TABLES = 14;

    private static final Set<String> HR_PERMISSIONS = Set.of(
            "ROLE_ADMIN", "ROLE_SUPER_ADMIN",
            "ROLE_STAFF_VIEW", "ROLE_STAFF_MANAGE", "ROLE_STAFF_CONTRACT_VIEW",
            "ROLE_PAYROLL_VIEW", "ROLE_PAYROLL_MANAGE", "ROLE_PAYROLL_AUDIT"
    );

    private static final Set<String> ALWAYS_EXCLUDED_TABLES = Set.of(
            "users", "user_account", "refresh_token", "oauth2_authorization",
            "oauth2_authorization_consent", "oauth2_registered_client",
            "ai_conversation", "ai_message", "ai_query_log",
            "ai_session", "ai_session_index", "ai_session_event",
            "ai_guide_vector_store", "ai_guide_index_meta", "ai_provider_config"
    );

    private static final Map<String, List<String>> DOMAIN_PREFIXES = Map.of(
            "credit", List.of("credit", "client", "order", "sale", "debt", "account"),
            "recouvrement", List.of("credit_timeline", "recovery", "carnet", "credit", "debt"),
            "tontine", List.of("tontine", "client_account"),
            "stock", List.of("warehouse_stock", "commercial_stock", "article", "stock_", "supplier", "inventory"),
            "finance", List.of("finance_", "cash_", "daily_accountancy", "expense", "treasury", "deposit", "commercial_cash"),
            "rapports", List.of("daily_commercial_report", "daily_business_snapshot", "monthly_", "bi_", "commercial_performance"),
            "organization", List.of("agency", "locality", "promoter", "staff_")
    );

    private final ObjectMapper objectMapper;

    @Getter
    private String catalogJson = "{}";

    @Getter
    private Set<String> allowedTables = Collections.emptySet();

    private Map<String, String> cachedRowLevelFilters = Collections.emptyMap();
    private Set<String> cachedAgencyTables = Collections.emptySet();
    private Map<String, TableEntry> tablesByName = Collections.emptyMap();
    private List<String> availableDomains = List.of("credit", "recouvrement", "tontine", "stock", "finance", "rapports");

    @PostConstruct
    void load() {
        try (InputStream in = new ClassPathResource("ai/schema-catalog.json").getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            catalogJson = objectMapper.writeValueAsString(root);
            Map<String, TableEntry> entries = new LinkedHashMap<>();
            Map<String, String> rls = new LinkedHashMap<>();
            Set<String> agency = new HashSet<>();
            Set<String> allowed = new LinkedHashSet<>();

            if (root.has("tables")) {
                for (JsonNode t : root.get("tables")) {
                    String name = t.path("name").asString("").toLowerCase(Locale.ROOT);
                    if (name.isBlank() || ALWAYS_EXCLUDED_TABLES.contains(name)) {
                        continue;
                    }
                    allowed.add(name);
                    if (t.has("rowLevelFilter") && !t.get("rowLevelFilter").asString("").isBlank()) {
                        rls.put(name, t.get("rowLevelFilter").asString());
                    }
                    boolean hasAgencyId = false;
                    List<String> searchTokens = new ArrayList<>();
                    searchTokens.add(name.replace("_", " "));
                    addText(searchTokens, t.path("description").asString(""));
                    if (t.has("synonyms")) {
                        t.get("synonyms").forEach(s -> addText(searchTokens, s.asString("")));
                    }
                    if (t.has("columns")) {
                        for (JsonNode col : t.get("columns")) {
                            String colName = col.path("name").asString("").toLowerCase(Locale.ROOT);
                            if ("agency_id".equals(colName)) {
                                hasAgencyId = true;
                            }
                            searchTokens.add(colName.replace("_", " "));
                        }
                    }
                    if (hasAgencyId) {
                        agency.add(name);
                    }
                    boolean hrOnly = name.startsWith("staff_") || name.startsWith("payroll_")
                            || t.path("sensitive").asBoolean(false);
                    String domain = inferDomain(name, t.path("domain").asString(""));
                    entries.put(name, new TableEntry(name, domain, hrOnly, String.join(" ", searchTokens), t));
                }
            }
            if (root.has("views")) {
                for (JsonNode v : root.get("views")) {
                    String name = v.path("name").asString("").toLowerCase(Locale.ROOT);
                    if (!name.isBlank() && !ALWAYS_EXCLUDED_TABLES.contains(name)) {
                        allowed.add(name);
                        entries.put(name, new TableEntry(name, "rapports", false,
                                name.replace("_", " ") + " " + v.path("description").asString(""), v));
                    }
                }
            }

            this.allowedTables = Collections.unmodifiableSet(allowed);
            this.cachedRowLevelFilters = Collections.unmodifiableMap(rls);
            this.cachedAgencyTables = Collections.unmodifiableSet(agency);
            this.tablesByName = Collections.unmodifiableMap(entries);
            log.info("Schema catalog loaded: {} tables/views ({} RLS, {} agency-scoped)",
                    allowedTables.size(), cachedRowLevelFilters.size(), cachedAgencyTables.size());
        } catch (Exception e) {
            log.error("Failed to load schema catalog", e);
        }
    }

    public String getCatalogForPrompt() {
        return catalogJson;
    }

    /**
     * Retourne un sous-ensemble compact du catalogue (pruning par domaine + mots-clés + permissions)
     * afin de réduire drastiquement les tokens envoyés au LLM.
     */
    public String getPrunedCatalogForPrompt(AiUserContext context, Set<String> domains, String question) {
        if (tablesByName.isEmpty()) {
            return catalogJson;
        }
        String normalizedQ = question != null ? question.toLowerCase(Locale.FRENCH) : "";
        String[] tokens = normalizedQ.split("[^\\p{L}\\p{N}_]+");
        Map<String, Integer> scores = new HashMap<>();

        for (TableEntry entry : tablesByName.values()) {
            if (!isEntryAllowed(entry, context)) {
                continue;
            }
            int score = 0;
            if (domains != null && domains.contains(entry.domain())) {
                score += 10;
            }
            String haystack = entry.searchText();
            for (String token : tokens) {
                if (token.length() >= 3 && haystack.contains(token)) {
                    score += entry.name().contains(token) ? 5 : 2;
                }
            }
            if (score > 0) {
                scores.put(entry.name(), score);
            }
        }

        List<TableEntry> selected = scores.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(DEFAULT_MAX_PRUNED_TABLES)
                .map(e -> tablesByName.get(e.getKey()))
                .toList();

        if (selected.isEmpty()) {
            selected = tablesByName.values().stream()
                    .filter(e -> isEntryAllowed(e, context))
                    .filter(e -> Set.of("credit", "credit_timeline", "client", "tontine_session",
                            "tontine_collection", "warehouse_stock_position", "articles",
                            "daily_commercial_report").contains(e.name()))
                    .toList();
        }

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("tables", selected.stream().map(TableEntry::node).toList());
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.warn("Failed to serialize pruned schema catalog, falling back to empty", e);
            return "{}";
        }
    }

    public String inspectDomain(String domainOrKeyword, AiUserContext context) {
        String key = domainOrKeyword != null ? domainOrKeyword.trim().toLowerCase(Locale.ROOT) : "";
        Set<String> domains = DOMAIN_PREFIXES.containsKey(key) ? Set.of(key) : Set.of();
        return getPrunedCatalogForPrompt(context, domains, domainOrKeyword);
    }

    public List<String> getDomainsForUser(AiUserContext context) {
        List<String> domains = new ArrayList<>(availableDomains);
        if (context != null && (context.isAdmin() || context.hasAnyPermission(HR_PERMISSIONS))) {
            domains.add("organization");
        }
        return domains;
    }

    public boolean isTableAllowed(String tableName) {
        if (tableName == null) {
            return false;
        }
        String normalized = tableName.toLowerCase(Locale.ROOT);
        return allowedTables.contains(normalized) && !ALWAYS_EXCLUDED_TABLES.contains(normalized);
    }

    public boolean isTableAllowed(String tableName, AiUserContext context) {
        if (!isTableAllowed(tableName)) {
            return false;
        }
        TableEntry entry = tablesByName.get(tableName.toLowerCase(Locale.ROOT));
        return entry == null || isEntryAllowed(entry, context);
    }

    public Map<String, String> tablesWithRowLevelFilter() {
        return cachedRowLevelFilters;
    }

    public Set<String> tablesWithAgencyFilter() {
        return cachedAgencyTables;
    }

    /** @deprecated use {@link #tablesWithRowLevelFilter()} */
    @Deprecated
    public Set<String> tablesWithCollectorFilter() {
        return cachedRowLevelFilters.keySet();
    }

    private static boolean isEntryAllowed(TableEntry entry, AiUserContext context) {
        if (!entry.hrOnly()) {
            return true;
        }
        return context != null && (context.isAdmin() || context.hasAnyPermission(HR_PERMISSIONS));
    }

    private static String inferDomain(String tableName, String explicitDomain) {
        if (explicitDomain != null && !explicitDomain.isBlank()) {
            return explicitDomain.toLowerCase(Locale.ROOT);
        }
        for (Map.Entry<String, List<String>> e : DOMAIN_PREFIXES.entrySet()) {
            for (String prefix : e.getValue()) {
                if (tableName.startsWith(prefix)) {
                    return e.getKey();
                }
            }
        }
        return "other";
    }

    private static void addText(List<String> target, String text) {
        if (text != null && !text.isBlank()) {
            target.add(text.toLowerCase(Locale.FRENCH));
        }
    }

    private record TableEntry(String name, String domain, boolean hrOnly, String searchText, JsonNode node) {}
}
