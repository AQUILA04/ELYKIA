package com.optimize.elykia.ai.application;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

@Component
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@RequiredArgsConstructor
public class UserGuideAnswerFormatter {

    private static final String SYSTEM_PROMPT = """
            HOW_TO
            Tu es l'assistant Elykia IA. Réponds en français avec des étapes claires et concises.
            Utilise UNIQUEMENT le contexte documentation fourni. Si le contexte est insuffisant, dis-le clairement.""";

    private final ChatClient chatClient;

    public String format(String question, String context) {
        return chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user("Question: " + question + "\n\nDocumentation:\n" + context)
                .call()
                .content();
    }

    public Flux<ChatResponse> stream(String question, String context) {
        return chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user("Question: " + question + "\n\nDocumentation:\n" + context)
                .stream()
                .chatResponse();
    }
}
