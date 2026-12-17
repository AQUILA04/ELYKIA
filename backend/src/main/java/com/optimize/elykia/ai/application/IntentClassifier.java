package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiIntent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Classifie l'intention utilisateur et identifie les domaines SQL pertinents
 * pour le schema pruning. Utilise un Structured Output typé ({@link IntentDecision})
 * avec repli robuste sur l'heuristique textuelle (notamment pour {@code StubChatModel}).
 */
@Component
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class IntentClassifier {

    public record IntentDecision(
            AiIntent intent,
            List<String> domains,
            String clarificationQuestion
    ) {
        public Set<String> domainSet() {
            if (domains == null || domains.isEmpty()) {
                return Set.of();
            }
            return domains.stream()
                    .filter(d -> d != null && !d.isBlank())
                    .map(d -> d.trim().toLowerCase(Locale.ROOT))
                    .collect(Collectors.toSet());
        }
    }

    private final ChatClient chatClient;

    public AiIntent classify(String message) {
        return decide(message).intent();
    }

    public IntentDecision decide(String message) {
        String quick = message != null ? message.toLowerCase(Locale.FRENCH) : "";
        if (quick.contains("comment") || quick.startsWith("où ") || quick.startsWith("ou ")
                || quick.contains("comment faire") || quick.contains("guide") || quick.contains("procédure")) {
            return new IntentDecision(AiIntent.HOW_TO, List.of(), null);
        }
        try {
            IntentDecision decision = chatClient.prompt()
                    .system("""
                            CLASSIFY_INTENT
                            Tu routes les questions de l'application ELYKIA (vente à crédit, recouvrement, tontines, stock, finance).
                            Choisis l'intention :
                            - DATA : question chiffrée ou liste nécessitant d'interroger la base de données.
                            - HOW_TO : question sur l'utilisation de l'application ou une règle métier du guide.
                            - CLARIFICATION : question trop ambiguë pour répondre (fournis alors clarificationQuestion en français).
                            - OUT_OF_SCOPE : question totalement hors sujet ELYKIA.
                            Pour DATA, renseigne `domains` parmi : credit, recouvrement, tontine, stock, finance, rapports, organization.
                            """)
                    .user(message)
                    .call()
                    .entity(IntentDecision.class);
            if (decision != null && decision.intent() != null) {
                return decision;
            }
        } catch (Exception e) {
            log.debug("Structured intent classification fell back to text heuristic: {}", e.getMessage());
        }
        return fallbackTextClassify(message);
    }

    private IntentDecision fallbackTextClassify(String message) {
        String content = chatClient.prompt()
                .system("CLASSIFY_INTENT Réponds uniquement DATA ou HOW_TO.")
                .user(message)
                .call()
                .content();
        String result = content != null ? content.trim().toUpperCase(Locale.ROOT) : "DATA";
        if (result.contains("HOW_TO")) {
            return new IntentDecision(AiIntent.HOW_TO, List.of(), null);
        }
        return new IntentDecision(AiIntent.DATA, List.of(), null);
    }
}
