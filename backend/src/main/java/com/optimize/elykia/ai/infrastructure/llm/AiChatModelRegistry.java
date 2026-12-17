package com.optimize.elykia.ai.infrastructure.llm;

import com.google.genai.Client;
import com.optimize.elykia.ai.application.AiProviderConfigService;
import com.optimize.elykia.ai.application.AiProviderConfigService.ProviderConfigChangedEvent;
import com.optimize.elykia.ai.application.AiProviderConfigService.ResolvedProvider;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import io.micrometer.observation.ObservationRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.anthropic.AnthropicChatModel;
import org.springframework.ai.anthropic.AnthropicChatOptions;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.deepseek.DeepSeekChatModel;
import org.springframework.ai.deepseek.DeepSeekChatOptions;
import org.springframework.ai.deepseek.api.DeepSeekApi;
import org.springframework.ai.google.genai.GoogleGenAiChatModel;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Construit et met en cache paresseusement les {@link ChatModel} pour chaque provider configuré
 * en base ({@code ai_provider_config}). Invalidé automatiquement lors d'une mise à jour depuis l'UI.
 */
@Component
@Slf4j
public class AiChatModelRegistry {

    private final AiProviderConfigService configService;
    private final AiProperties aiProperties;
    private final ObservationRegistry observationRegistry;
    private final Map<String, ChatModel> cache = new ConcurrentHashMap<>();

    public AiChatModelRegistry(AiProviderConfigService configService,
                               AiProperties aiProperties,
                               ObjectProvider<ObservationRegistry> observationRegistry) {
        this.configService = configService;
        this.aiProperties = aiProperties;
        this.observationRegistry = observationRegistry.getIfUnique(() -> ObservationRegistry.NOOP);
    }

    public ChatModel getActiveChatModel() {
        ResolvedProvider resolved = configService.getActiveProvider();
        String cacheKey = resolved.provider() + "|" + resolved.model() + "|"
                + (resolved.baseUrl() != null ? resolved.baseUrl() : "") + "|"
                + (resolved.projectId() != null ? resolved.projectId() : "") + "|"
                + (resolved.location() != null ? resolved.location() : "");
        return cache.computeIfAbsent(cacheKey, k -> buildChatModel(resolved));
    }

    public ResolvedProvider getActiveProviderInfo() {
        return configService.getActiveProvider();
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onProviderChanged(ProviderConfigChangedEvent event) {
        log.info("Invalidating cached ChatModels after update to provider: {}", event.provider());
        cache.clear();
    }

    private ChatModel buildChatModel(ResolvedProvider p) {
        int maxTokens = aiProperties.getMaxTokens();
        return switch (p.provider()) {
            case "ollama" -> {
                String baseUrl = hasText(p.baseUrl()) ? p.baseUrl() : "http://localhost:11434";
                OllamaApi api = OllamaApi.builder().baseUrl(baseUrl).build();
                OllamaChatOptions options = OllamaChatOptions.builder()
                        .model(p.model())
                        .temperature(0.1)
                        .build();
                yield OllamaChatModel.builder()
                        .ollamaApi(api)
                        .options(options)
                        .observationRegistry(observationRegistry)
                        .build();
            }
            case "gemini" -> {
                Client.Builder clientBuilder = Client.builder();
                if (hasText(p.apiKey())) {
                    clientBuilder.apiKey(p.apiKey());
                } else {
                    clientBuilder.vertexAI(true)
                            .project(p.projectId())
                            .location(hasText(p.location()) ? p.location() : "global");
                }
                GoogleGenAiChatOptions options = GoogleGenAiChatOptions.builder()
                        .model(p.model())
                        .temperature(0.1)
                        .maxOutputTokens(maxTokens)
                        .build();
                yield GoogleGenAiChatModel.builder()
                        .genAiClient(clientBuilder.build())
                        .options(options)
                        .observationRegistry(observationRegistry)
                        .build();
            }
            case "openai" -> {
                OpenAiChatOptions.Builder optBuilder = OpenAiChatOptions.builder()
                        .apiKey(p.apiKey())
                        .model(p.model())
                        .temperature(0.1)
                        .maxCompletionTokens(maxTokens);
                if (hasText(p.baseUrl())) {
                    optBuilder.baseUrl(p.baseUrl());
                }
                yield OpenAiChatModel.builder()
                        .options(optBuilder.build())
                        .observationRegistry(observationRegistry)
                        .build();
            }
            case "anthropic" -> {
                // Spring AI 2.1 / Anthropic SDK 3.x: temperature is deprecated and discarded.
                AnthropicChatOptions.Builder optBuilder = AnthropicChatOptions.builder()
                        .apiKey(p.apiKey())
                        .model(p.model())
                        .maxTokens(maxTokens);
                if (hasText(p.baseUrl())) {
                    optBuilder.baseUrl(p.baseUrl());
                }
                yield AnthropicChatModel.builder()
                        .options(optBuilder.build())
                        .observationRegistry(observationRegistry)
                        .build();
            }
            case "deepseek" -> {
                DeepSeekApi api = DeepSeekApi.builder().apiKey(p.apiKey()).build();
                DeepSeekChatOptions options = DeepSeekChatOptions.builder()
                        .model(p.model())
                        .temperature(0.1)
                        .maxTokens(maxTokens)
                        .build();
                yield DeepSeekChatModel.builder()
                        .deepSeekApi(api)
                        .options(options)
                        .observationRegistry(observationRegistry)
                        .build();
            }
            default -> new StubChatModel();
        };
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
