package com.optimize.elykia.ai.infrastructure.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Configure l'auto-configuration Spring AI 2.1 :
 * - désactive l'auto-config mono-provider {@code spring.ai.model.chat} car les 6 providers
 *   sont gérés dynamiquement à chaud par {@code AiChatModelRegistry} / {@code RoutingChatModel}
 *   depuis {@code ai_provider_config},
 * - active l'auto-config d'embeddings selon {@code elykia.ai.help.embedding-provider},
 * - confie la création des schémas JDBC (Session Memory & PGVector) à Flyway ({@code V122}).
 */
public class AiProviderEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String PROPERTY_SOURCE = "elykiaAiSpringAiModels";
    private static final String NONE = "none";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> properties = new HashMap<>();
        disableOptionalModelTypes(properties);

        // ChatModels are instantiated lazily and routed dynamically via RoutingChatModel.
        properties.put("spring.ai.model.chat", NONE);

        // Schemas are managed strictly by Flyway (V122).
        properties.put("spring.ai.session.repository.jdbc.initialize-schema", "never");
        properties.put("spring.ai.vectorstore.pgvector.initialize-schema", false);
        properties.put("spring.ai.vectorstore.pgvector.schema-validation", false);

        if (!Boolean.parseBoolean(environment.getProperty("elykia.ai.enabled", "false"))) {
            properties.put("spring.ai.model.embedding", NONE);
            properties.put("spring.ai.model.embedding.text", NONE);
            addPropertySource(environment, properties);
            return;
        }

        boolean embeddingSearch = Boolean.parseBoolean(
                environment.getProperty("elykia.ai.help.embedding-search-enabled", "false"));
        String embeddingProvider = environment.getProperty("elykia.ai.help.embedding-provider", "gemini")
                .trim().toLowerCase(Locale.ROOT);

        if (embeddingSearch) {
            String springEmbedding = resolveEmbeddingModel(embeddingProvider);
            properties.put("spring.ai.model.embedding", springEmbedding);
            properties.put("spring.ai.model.embedding.text", springEmbedding);
            if ("ollama".equals(embeddingProvider)) {
                properties.put("spring.ai.ollama.enabled", true);
            }
        } else {
            properties.put("spring.ai.model.embedding", NONE);
            properties.put("spring.ai.model.embedding.text", NONE);
        }

        addPropertySource(environment, properties);
    }

    private static String resolveEmbeddingModel(String provider) {
        return switch (provider) {
            case "ollama" -> "ollama";
            case "openai" -> "openai";
            case "gemini", "google-genai" -> "google-genai";
            default -> NONE;
        };
    }

    private static void disableOptionalModelTypes(Map<String, Object> properties) {
        properties.put("spring.ai.model.audio.speech", NONE);
        properties.put("spring.ai.model.audio.transcription", NONE);
        properties.put("spring.ai.model.image", NONE);
        properties.put("spring.ai.model.moderation", NONE);
        properties.put("spring.ai.model.embedding.multimodal", NONE);
    }

    private static void addPropertySource(ConfigurableEnvironment environment, Map<String, Object> properties) {
        environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE, properties));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
