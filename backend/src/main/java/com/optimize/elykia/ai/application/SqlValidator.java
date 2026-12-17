package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlValidationException;
import lombok.RequiredArgsConstructor;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.WithItem;
import net.sf.jsqlparser.util.TablesNamesFinder;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Valide le SQL généré par l'IA sur le texte exact qui sera exécuté : seul un {@code SELECT}
 * utilisant des fonctions d'une liste blanche et des tables du catalogue est accepté.
 */
@Component
@RequiredArgsConstructor
public class SqlValidator {

    private static final Pattern TOKEN = Pattern.compile(
            "(?<space>\\s+)"
                    + "|(?<string>'(?:[^']|'')*')"
                    + "|(?<quoted>\"(?:[^\"]|\"\")*\")"
                    + "|(?<word>[\\p{L}_][\\p{L}\\p{N}_]*)"
                    + "|(?<number>\\d+(?:\\.\\d+)?)"
                    + "|(?<comment>--|/\\*)"
                    + "|(?<symbol>::|<=|>=|<>|!=|\\|\\||[-+*/%=<>(),.\\[\\]])");

    private static final Set<String> ALLOWED_FUNCTIONS = Set.of(
            "count", "sum", "avg", "min", "max", "array_agg", "string_agg", "bool_and", "bool_or",
            "stddev", "variance", "percentile_cont", "percentile_disc", "mode",
            "row_number", "rank", "dense_rank", "ntile", "lag", "lead", "first_value", "last_value",
            "cume_dist", "percent_rank",
            "abs", "ceil", "ceiling", "floor", "round", "trunc", "mod", "power", "sqrt", "sign",
            "greatest", "least", "coalesce", "nullif", "cast",
            "lower", "upper", "initcap", "length", "char_length", "concat", "concat_ws", "substring", "substr",
            "left", "right", "trim", "btrim", "ltrim", "rtrim", "replace", "split_part", "position", "strpos",
            "lpad", "rpad", "regexp_replace", "translate",
            "date_trunc", "date_part", "extract", "age", "now", "to_char", "to_date", "to_timestamp",
            "make_date", "make_interval", "date");

    /** Mots-clés (et types) légitimement suivis d'une parenthèse. */
    private static final Set<String> KEYWORDS_BEFORE_PARENTHESIS = Set.of(
            "select", "from", "join", "on", "where", "and", "or", "not", "in", "exists", "any", "all", "some",
            "as", "over", "filter", "group", "by", "case", "when", "then", "else", "having", "union",
            "intersect", "except", "distinct", "between", "like", "ilike", "is", "lateral", "using",
            "array", "materialized", "limit", "offset", "numeric", "decimal", "varchar", "char", "character");

    private static final Set<String> FORBIDDEN_WORDS = Set.of("recursive", "table", "into", "for");

    private static final Set<String> SCHEMAS = Set.of("public", "pg_catalog", "information_schema", "pg_toast");

    /** Comptes et tables techniques : un nom de CTE ne doit pas les imiter non plus. */
    private static final Set<String> SENSITIVE_NAMES = Set.of(
            "users", "user_account", "refresh_token", "ai_provider_config");

    private record Token(String text, boolean word, boolean quoted) {
        String lower() {
            return (quoted ? text.substring(1, text.length() - 1) : text).toLowerCase(Locale.ROOT);
        }
    }

    private final SchemaCatalogService schemaCatalogService;

    public void validate(String sql) {
        validate(sql, null);
    }

    public void validate(String sql, AiUserContext context) {
        if (sql == null || sql.isBlank()) {
            throw new SqlValidationException("Requête SQL vide.");
        }
        String query = sql.trim();
        if (query.endsWith(";")) {
            query = query.substring(0, query.length() - 1).trim();
        }
        validateTokens(tokenize(query));
        try {
            Statement statement = CCJSqlParserUtil.parse(query);
            if (!(statement instanceof Select select)) {
                throw new SqlValidationException("Seules les requêtes SELECT sont autorisées.");
            }
            if (select.getWithItemsList() != null) {
                for (WithItem<?> item : select.getWithItemsList()) {
                    String name = item.getAlias() == null ? "" : normalize(item.getAlias().getName());
                    if (schemaCatalogService.isTableAllowed(name) || SENSITIVE_NAMES.contains(name)) {
                        throw new SqlValidationException("Une CTE ne peut pas porter le nom d'une table : " + name);
                    }
                }
            }
            for (String table : new TablesNamesFinder<Void>().getTables(statement)) {
                String name = normalize(table);
                boolean allowed = context != null
                        ? schemaCatalogService.isTableAllowed(name, context)
                        : schemaCatalogService.isTableAllowed(name);
                if (!allowed) {
                    throw new SqlValidationException("Table non autorisée : " + name);
                }
            }
        } catch (JSQLParserException e) {
            throw new SqlValidationException("SQL invalide : " + e.getMessage());
        }
    }

    private static String normalize(String identifier) {
        return identifier == null ? "" : identifier.replace("\"", "").toLowerCase(Locale.ROOT);
    }

    /** Découpe stricte : tout caractère non reconnu (commentaire, {@code $}, {@code ;}, {@code \}…) est refusé. */
    private static List<Token> tokenize(String sql) {
        List<Token> tokens = new ArrayList<>();
        Matcher matcher = TOKEN.matcher(sql);
        int position = 0;
        while (position < sql.length()) {
            if (!matcher.find(position) || matcher.start() != position) {
                throw new SqlValidationException("Caractère SQL non autorisé : " + sql.charAt(position));
            }
            if (matcher.group("comment") != null) {
                throw new SqlValidationException("Les commentaires SQL ne sont pas autorisés.");
            }
            if (matcher.group("string") != null && !tokens.isEmpty()) {
                Token previous = tokens.get(tokens.size() - 1);
                // E'…', U&'…', B'…' : formes d'échappement refusées
                if (previous.word() && Set.of("e", "b", "x", "n").contains(previous.lower())
                        && sql.charAt(position - 1) != ' ') {
                    throw new SqlValidationException("Littéral SQL non autorisé.");
                }
            }
            if (matcher.group("space") == null) {
                tokens.add(new Token(matcher.group(), matcher.group("word") != null, matcher.group("quoted") != null));
            }
            position = matcher.end();
        }
        return tokens;
    }

    private static void validateTokens(List<Token> tokens) {
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (!token.word() && !token.quoted()) {
                continue;
            }
            String name = token.lower();
            String next = i + 1 < tokens.size() ? tokens.get(i + 1).text() : "";
            if (name.startsWith("pg_") || (SCHEMAS.contains(name) && ".".equals(next))) {
                throw new SqlValidationException("Schéma ou objet système non autorisé : " + name);
            }
            if (token.word() && FORBIDDEN_WORDS.contains(name)) {
                throw new SqlValidationException("Construction SQL non autorisée : " + name);
            }
            if (!"(".equals(next)) {
                continue;
            }
            boolean qualified = i > 0 && ".".equals(tokens.get(i - 1).text());
            boolean allowed = token.word() && !qualified
                    && (ALLOWED_FUNCTIONS.contains(name) || KEYWORDS_BEFORE_PARENTHESIS.contains(name));
            if (!allowed) {
                throw new SqlValidationException("Fonction SQL non autorisée : " + name);
            }
        }
    }
}
