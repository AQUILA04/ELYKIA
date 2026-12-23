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
