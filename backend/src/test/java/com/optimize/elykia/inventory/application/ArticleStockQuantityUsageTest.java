package com.optimize.elykia.inventory.application;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Garde-fou Lot 3 : aucun code métier ne doit plus lire {@code Articles.getStockQuantity()}
 * ni {@code Articles.getReservedQuantity()} (hors entité {@code Articles} elle-même et projections BI/positions).
 */
class ArticleStockQuantityUsageTest {

    private static final Pattern ARTICLE_LEGACY_GETTER = Pattern.compile(
            "\\b(article|articles|a|oldOne|replacement|sub)\\.get(StockQuantity|ReservedQuantity)\\(\\)");

    /** Début d'une requête déclarée dans une annotation. */
    private static final Pattern QUERY_START = Pattern.compile("@(?:Named)?(?:Native)?Query\\(");

    /** Lecture de la colonne historique ; {@code stock_quantity =} (écriture de la projection) reste permis. */
    private static final Pattern LEGACY_COLUMN_READ = Pattern.compile(
            "\\.(stockQuantity|reservedQuantity)\\b(?!\\s*=\\s*(COALESCE|\\(SELECT))|articles\\.(stock_quantity|reserved_quantity)\\b");

    private static final Pattern LEGACY_DERIVED_QUERY = Pattern.compile(
            "\\b(count|find|exists|sum)\\w*By\\w*(StockQuantity|ReservedQuantity)\\w*\\(");

    @Test
    void noRepositoryQueryReadsTheHistoricalArticleStockColumns() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(Paths.get("src/main/java"))) {
            for (Path file : walk.filter(p -> p.toString().endsWith("Repository.java")).toList()) {
                String source = Files.readString(file);
                boolean articlesRepository = file.endsWith("ArticlesRepository.java");
                for (String query : queryAnnotations(source)) {
                    // Seules les requêtes portant sur les articles sont concernées (les autres entités
                    // ont leurs propres champs reservedQuantity).
                    boolean onArticles = articlesRepository || query.matches("(?s).*(\\barticle\\.|FROM Articles).*");
                    if (onArticles && LEGACY_COLUMN_READ.matcher(query).find()) {
                        violations.add(file.getFileName() + " -> " + query.strip());
                    }
                }
                if (articlesRepository && LEGACY_DERIVED_QUERY.matcher(source).find()) {
                    violations.add(file.getFileName() + " -> requête dérivée sur stockQuantity/reservedQuantity");
                }
            }
        }
        assertTrue(violations.isEmpty(),
                "Lectures JPQL/SQL interdites de articles.stock_quantity :\n" + String.join("\n", violations));
    }

    /**
     * Texte de chaque annotation de requête, délimité en comptant les parenthèses hors chaînes.
     * Une expression régulière déborde la pile sur les grandes requêtes.
     */
    private static List<String> queryAnnotations(String source) {
        List<String> annotations = new ArrayList<>();
        var start = QUERY_START.matcher(source);
        while (start.find()) {
            int depth = 1;
            int i = start.end();
            while (i < source.length() && depth > 0) {
                if (source.startsWith("\"\"\"", i)) {
                    int end = source.indexOf("\"\"\"", i + 3);
                    i = end < 0 ? source.length() : end + 3;
                    continue;
                }
                char c = source.charAt(i);
                if (c == '"') {
                    i++;
                    while (i < source.length() && source.charAt(i) != '"') {
                        i += source.charAt(i) == '\\' ? 2 : 1;
                    }
                } else if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth--;
                }
                i++;
            }
            annotations.add(source.substring(start.start(), Math.min(i, source.length())));
        }
        return annotations;
    }

    @Test
    void noProductionCodeReadsDeprecatedArticleStockOrReservedQuantity() throws IOException {
        Path mainJava = Paths.get("src/main/java");
        assertTrue(Files.exists(mainJava), "src/main/java must exist");

        List<String> violations = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(mainJava)) {
            List<Path> files = walk
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(p -> !p.endsWith("Articles.java"))
                    .toList();
            for (Path file : files) {
                List<String> lines = Files.readAllLines(file);
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    if (ARTICLE_LEGACY_GETTER.matcher(line).find()) {
                        violations.add(mainJava.relativize(file) + ":" + (i + 1) + " -> " + line.trim());
                    }
                }
            }
        }

        assertTrue(violations.isEmpty(),
                "Lectures interdites de Articles.getStockQuantity()/getReservedQuantity() détectées :\n"
                        + String.join("\n", violations));
    }
}
