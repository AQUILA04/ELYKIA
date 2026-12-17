package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlQueryResult;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Génération, correction et formatage SQL avec :
 * - schema pruning (8–14 tables pertinentes au lieu des 136 tables complètes),
 * - modèles canoniques ELYKIA (warehouse_stock_position, commercial_stock_*, commercial_username),
 * - troncature de l'échantillon envoyé au LLM pour le formatage (top N lignes),
 * - support streaming ({@link #streamDataAnswer}).
 */
@Service
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@RequiredArgsConstructor
public class SqlGenerationService {

    private static final String STATIC_SQL_RULES = """
            GENERATE_SQL
            Tu es un expert PostgreSQL pour l'application ELYKIA (vente à crédit, recouvrement via credit_timeline, tontines, stock magasin et commercial, finance).
            Génère UNIQUEMENT une requête SELECT PostgreSQL valide, sans markdown ni explication.
            Règles strictes :
            - SELECT uniquement (pas de DDL/DML, pas de point-virgule multiple).
            - LIMIT <= 500 obligatoire.
            - Utilise UNIQUEMENT les tables et colonnes du schéma fourni.
            - Recouvrement = table `credit_timeline` (jamais `recovery`).
            - Stock magasin = `warehouse_stock_position` (jamais `articles.quantity`).
            - Demandes/retours/positions stock commercial = `commercial_stock_request`, `commercial_stock_return`, `commercial_stock_position` (jamais `stock_request` ou `commercial_monthly_stock`).
            - Identifiant commercial canonique = `commercial_username` quand disponible (sinon `collector`).
            - Ne mentionne pas de filtres d'agence ou de commercial inventés : ils sont appliqués automatiquement côté serveur.
            """;

    private static final String FORMAT_SYSTEM_PROMPT = """
            FORMAT_ANSWER
            Formate une réponse en français pour l'utilisateur à partir des données SQL.
            N'invente aucun chiffre. Montants en FCFA. Sois concis et professionnel.
            IMPORTANT : L'interface utilisateur affiche déjà les données dans un tableau séparé.
            NE GÉNÈRE PAS de tableau Markdown ni de longue liste reprenant toutes les lignes.
            Donne uniquement une courte phrase d'introduction ou une brève synthèse des totaux si pertinent.
            Si les données indiquent qu'un échantillon est fourni, mentionne le nombre total de lignes.""";

    private final ChatClient chatClient;
    private final SchemaCatalogService schemaCatalogService;
    private final SqlExamplesService sqlExamplesService;
    private final AiProperties aiProperties;

    public String generateSql(String question, AiUserContext context) {
        return generateSql(question, context, Set.of());
    }

    public String generateSql(String question, AiUserContext context, Set<String> domains) {
        String catalog = schemaCatalogService.getPrunedCatalogForPrompt(context, domains, question);
        String examples = sqlExamplesService.formatExamplesForPrompt(question);
        String system = STATIC_SQL_RULES + "\nSchéma JSON (tables pertinentes) :\n" + catalog + examples;
        String user = "Date du jour : " + context.getToday()
                + "\nUtilisateur : " + context.getUsername()
                + "\nQuestion : " + question;

        String raw = chatClient.prompt()
                .system(system)
                .user(user)
                .call()
                .content();
        return cleanSql(raw);
    }

    public String fixSql(String question, String failedSql, String errorMessage, AiUserContext context) {
        String catalog = schemaCatalogService.getPrunedCatalogForPrompt(context, Set.of(), question + " " + failedSql);
        String examples = sqlExamplesService.formatExamplesForPrompt(question);
        String system = """
                FIX_SQL
                Corrige la requête SQL PostgreSQL suivante pour ELYKIA.
                Réponds UNIQUEMENT avec le SQL corrigé (SELECT, LIMIT <= 500, tables autorisées).
                Recouvrement = table `credit_timeline` (pas `recovery`).
                Stock magasin = `warehouse_stock_position`.
                Schéma (tables pertinentes) :
                """ + catalog + examples;

        String user = "Question: " + question + "\nSQL échoué:\n" + failedSql + "\nErreur:\n" + errorMessage;
        return cleanSql(chatClient.prompt()
                .system(system)
                .user(user)
                .call()
                .content());
    }

    public String formatDataAnswer(String question, SqlQueryResult result) {
        return chatClient.prompt()
                .system(FORMAT_SYSTEM_PROMPT)
                .user(buildFormatUserPrompt(question, result))
                .call()
                .content();
    }

    public Flux<ChatResponse> streamDataAnswer(String question, SqlQueryResult result) {
        return chatClient.prompt()
                .system(FORMAT_SYSTEM_PROMPT)
                .user(buildFormatUserPrompt(question, result))
                .stream()
                .chatResponse();
    }

    private String buildFormatUserPrompt(String question, SqlQueryResult result) {
        int limit = aiProperties.getSql().getMaxRowsForFormatting() > 0
                ? aiProperties.getSql().getMaxRowsForFormatting()
                : 20;
        List<Map<String, Object>> rows = result.getRows() != null ? result.getRows() : List.of();
        List<Map<String, Object>> sample = rows.size() > limit ? rows.subList(0, limit) : rows;
        return "Question: " + question
                + "\nNombre total de lignes: " + result.getRowCount()
                + "\nColonnes: " + result.getColumns()
                + "\nÉchantillon (" + sample.size() + " premières lignes): " + sample;
    }

    private static String cleanSql(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("```sql", "")
                .replace("```SQL", "")
                .replace("```", "")
                .trim();
    }
}
