package com.optimize.elykia.ai.infrastructure.llm;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import reactor.core.publisher.Flux;

/**
 * {@link ChatModel} dynamique déléguant chaque appel au fournisseur LLM actif
 * dans {@link AiChatModelRegistry}, permettant la bascule à chaud depuis l'UI admin.
 */
public class RoutingChatModel implements ChatModel {

    private final AiChatModelRegistry registry;

    public RoutingChatModel(AiChatModelRegistry registry) {
        this.registry = registry;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        return registry.getActiveChatModel().call(prompt);
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.defer(() -> registry.getActiveChatModel().stream(prompt));
    }

    @Override
    public ChatOptions getOptions() {
        return registry.getActiveChatModel().getOptions();
    }
}
