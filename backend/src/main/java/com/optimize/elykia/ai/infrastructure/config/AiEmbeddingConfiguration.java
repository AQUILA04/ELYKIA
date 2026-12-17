package com.optimize.elykia.ai.infrastructure.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.util.Locale;

/**
 * Résout un {@link EmbeddingModel} unique multi-provider (Gemini, Ollama, OpenAI)
 * et initialise le {@link VectorStore} PGVector uniquement si l'extension {@code vector}
 * et la table {@code ai_guide_vector_store} sont présentes dans PostgreSQL.
 */
@Configuration
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@Slf4j
public class AiEmbeddingConfiguration {

    public static final String ELYKIA_GUIDE_EMBEDDING_MODEL = "elykiaGuideEmbeddingModel";
    public static final String ELYKIA_GUIDE_VECTOR_STORE = "elykiaGuideVectorStore";
    public static final String GUIDE_VECTOR_TABLE = "ai_guide_vector_store";

    @Bean(name = ELYKIA_GUIDE_EMBEDDING_MODEL)
    @ConditionalOnProperty(name = "elykia.ai.help.embedding-search-enabled", havingValue = "true")
    public EmbeddingModel elykiaGuideEmbeddingModel(
            AiProperties aiProperties,
            @Qualifier("googleGenAiTextEmbedding") ObjectProvider<EmbeddingModel> geminiEmbedding,
            @Qualifier("ollamaEmbeddingModel") ObjectProvider<EmbeddingModel> ollamaEmbedding,
            @Qualifier("openAiEmbeddingModel") ObjectProvider<EmbeddingModel> openAiEmbedding) {
        String provider = aiProperties.getHelp().getEmbeddingProvider();
        String normalized = provider != null ? provider.trim().toLowerCase(Locale.ROOT) : "gemini";
        EmbeddingModel selected = switch (normalized) {
            case "gemini", "google-genai" -> geminiEmbedding.getIfAvailable();
            case "ollama" -> ollamaEmbedding.getIfAvailable();
            case "openai" -> openAiEmbedding.getIfAvailable();
            default -> null;
        };
        if (selected == null) {
            // Best-effort fallback to any available embedding bean
            selected = firstNonNull(geminiEmbedding, ollamaEmbedding, openAiEmbedding);
        }
        if (selected == null) {
            log.warn("elykia.ai.help.embedding-search-enabled=true but no EmbeddingModel bean is available for provider '{}'. "
                    + "RAG will fall back to keyword search.", normalized);
        } else {
            log.info("Elykia guide EmbeddingModel active: {} ({})", normalized, selected.getClass().getSimpleName());
        }
        return selected;
    }

    @Bean(name = ELYKIA_GUIDE_VECTOR_STORE)
    @ConditionalOnProperty(name = "elykia.ai.help.embedding-search-enabled", havingValue = "true")
    public VectorStore elykiaGuideVectorStore(
            DataSource dataSource,
            @Qualifier(ELYKIA_GUIDE_EMBEDDING_MODEL) ObjectProvider<EmbeddingModel> embeddingModelProvider) {
        EmbeddingModel embeddingModel = embeddingModelProvider.getIfAvailable();
        if (embeddingModel == null) {
            return null;
        }
        if (!isPgVectorTableReady(dataSource)) {
            log.info("Table {} or pgvector extension not available; skipping PgVectorStore initialization.", GUIDE_VECTOR_TABLE);
            return null;
        }
        // PgVectorStore.builder() mandates a JdbcTemplate per Spring AI's API contract.
        return PgVectorStore.builder(new JdbcTemplate(dataSource), embeddingModel)
                .vectorTableName(GUIDE_VECTOR_TABLE)
                .dimensions(768)
                .initializeSchema(false)
                .build();
    }

    private static boolean isPgVectorTableReady(DataSource dataSource) {
        try {
            JdbcClient jdbcClient = JdbcClient.create(dataSource);
            Boolean exists = jdbcClient.sql("""
                    SELECT EXISTS (
                        SELECT 1 FROM information_schema.tables
                        WHERE table_schema = 'public' AND table_name = :table
                    )
                    """)
                    .param("table", GUIDE_VECTOR_TABLE)
                    .query(Boolean.class)
                    .single();
            return Boolean.TRUE.equals(exists);
        } catch (Exception e) {
            log.debug("PGVector table check failed: {}", e.getMessage());
            return false;
        }
    }

    @SafeVarargs
    private static EmbeddingModel firstNonNull(ObjectProvider<EmbeddingModel>... providers) {
        for (ObjectProvider<EmbeddingModel> p : providers) {
            EmbeddingModel m = p.getIfAvailable();
            if (m != null) {
                return m;
            }
        }
        return null;
    }
}
