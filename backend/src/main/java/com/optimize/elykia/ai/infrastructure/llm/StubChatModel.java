package com.optimize.elykia.ai.infrastructure.llm;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Modèle déterministe pour dev/CI sans Ollama ni clé API cloud.
 * Supporte {@link #call(Prompt)} et {@link #stream(Prompt)} (découpage par mots).
 */
public class StubChatModel implements ChatModel {

    @Override
    public ChatResponse call(Prompt prompt) {
        String userText = extractUserText(prompt);
        String systemText = extractSystemText(prompt);
        String reply = buildReply(systemText, userText);
        return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))));
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        String userText = extractUserText(prompt);
        String systemText = extractSystemText(prompt);
        String reply = buildReply(systemText, userText);
        List<String> tokens = Arrays.stream(reply.split("(?<=\\s)")).toList();
        return Flux.fromIterable(tokens)
                .map(token -> new ChatResponse(List.of(new Generation(new AssistantMessage(token)))));
    }

    private String extractUserText(Prompt prompt) {
        return prompt.getInstructions().stream()
                .filter(m -> "user".equalsIgnoreCase(m.getMessageType().name()))
                .map(Message::getText)
                .reduce((first, second) -> second)
                .orElse("");
    }

    private String extractSystemText(Prompt prompt) {
        return prompt.getInstructions().stream()
                .filter(m -> "system".equalsIgnoreCase(m.getMessageType().name()))
                .map(Message::getText)
                .findFirst()
                .orElse("");
    }

    private String buildReply(String systemText, String userText) {
        String lower = userText.toLowerCase(Locale.FRENCH);
        if (systemText.contains("CLASSIFY_INTENT")) {
            if (lower.contains("comment") || lower.contains("où ") || lower.contains("ou ") || lower.contains("faire")) {
                return "{\"intent\":\"HOW_TO\",\"domains\":[],\"clarificationQuestion\":null}";
            }
            return "{\"intent\":\"DATA\",\"domains\":[\"credit\",\"recouvrement\"],\"clarificationQuestion\":null}";
        }
        if (systemText.contains("GENERATE_SQL")) {
            if (lower.contains("recouvrement") || lower.contains("mise")) {
                return """
                        SELECT commercial_username, SUM(amount) AS montant_recouvre
                        FROM credit_timeline
                        WHERE date_reg >= CURRENT_DATE - INTERVAL '7 days'
                        GROUP BY commercial_username
                        ORDER BY montant_recouvre DESC
                        LIMIT 5
                        """;
            }
            return """
                    SELECT COALESCE(SUM(total_amount), 0) AS chiffre_jour, COUNT(*) AS nb_ventes
                    FROM credit
                    WHERE date_reg = CURRENT_DATE AND type = 'CREDIT'
                    LIMIT 1
                    """;
        }
        if (systemText.contains("FORMAT_ANSWER") || systemText.contains("HOW_TO")) {
            return "Voici les informations demandées basées sur les données disponibles. "
                    + "(Réponse stub — configurez un fournisseur LLM dans l'administration pour des réponses enrichies.)";
        }
        if (systemText.contains("FIX_SQL")) {
            return """
                    SELECT COALESCE(SUM(total_amount), 0) AS chiffre_jour
                    FROM credit
                    WHERE date_reg = CURRENT_DATE
                    LIMIT 1
                    """;
        }
        return "Réponse stub Elykia IA. Configurez un fournisseur LLM dans l'administration.";
    }
}
