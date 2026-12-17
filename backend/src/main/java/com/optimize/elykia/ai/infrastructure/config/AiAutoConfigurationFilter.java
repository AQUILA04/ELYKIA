package com.optimize.elykia.ai.infrastructure.config;

import org.springframework.boot.autoconfigure.AutoConfigurationImportFilter;
import org.springframework.boot.autoconfigure.AutoConfigurationMetadata;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;

/**
 * La connexion d'embeddings Google GenAI de Spring AI 2.1 s'initialise même quand aucun modèle
 * d'embedding n'est demandé, et fait échouer le démarrage sans identifiants Google. Elle n'est
 * donc importée que si la recherche sémantique Gemini est activée.
 */
public class AiAutoConfigurationFilter implements AutoConfigurationImportFilter, EnvironmentAware {

    private static final String GOOGLE_EMBEDDING_CONNECTION =
            "org.springframework.ai.model.google.genai.autoconfigure.embedding.GoogleGenAiEmbeddingConnectionAutoConfiguration";

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public boolean[] match(String[] autoConfigurationClasses, AutoConfigurationMetadata metadata) {
        boolean googleEmbedding = "google-genai".equals(environment.getProperty("spring.ai.model.embedding.text", "google-genai"));
        boolean[] matches = new boolean[autoConfigurationClasses.length];
        for (int i = 0; i < matches.length; i++) {
            matches[i] = googleEmbedding || !GOOGLE_EMBEDDING_CONNECTION.equals(autoConfigurationClasses[i]);
        }
        return matches;
    }
}
