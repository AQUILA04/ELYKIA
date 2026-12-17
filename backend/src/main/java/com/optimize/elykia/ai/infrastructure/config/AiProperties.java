package com.optimize.elykia.ai.infrastructure.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "elykia.ai")
public class AiProperties {

    private boolean enabled = false;
    private String provider = "stub";
    private String model = "qwen2.5-coder:7b";
    private int maxTokens = 4096;
    private int maxConcurrentCalls = 10;
    /** Tarifs du modèle actif en USD par million de tokens ; 0 = coût non estimé. */
    private double priceInputPerMillion;
    private double priceOutputPerMillion;
    private boolean agenticMode = false;
    private boolean sessionMemoryEnabled = true;
    private int rateLimitPerUserPerMinute = 15;
    private int rateLimitPerUserPerDay = 20;
    private int rateLimitPerUserPerWeek = 120;

    private final Conversation conversation = new Conversation();
    private final Sql sql = new Sql();
    private final Help help = new Help();
    private final Retry retry = new Retry();

    @Getter
    @Setter
    public static class Conversation {
        private int maxHistoryMessages = 20;
        private int retentionDays = 90;
    }

    @Getter
    @Setter
    public static class Sql {
        private int maxRows = 500;
        private int maxRowsForFormatting = 20;
        private int timeoutSeconds = 10;
        private int maxRetries = 2;
        private boolean exposeSqlToUser = false;
        private String examplesPath = "classpath:ai/sql-examples.json";
        private int maxFewShotExamples = 3;
    }

    /** Réessais sur throttle du fournisseur LLM (429 / 503 / 504, RESOURCE_EXHAUSTED, UNAVAILABLE). */
    @Getter
    @Setter
    public static class Retry {
        private int maxAttempts = 3;
        private long initialBackoffMs = 1000;
        private double backoffMultiplier = 2.0;
        private long maxBackoffMs = 5000;
        private long jitterMs = 250;
    }

    @Getter
    @Setter
    public static class Help {
        private String userGuideIndexPath = "classpath:ai/user-guide-index.json";
        private int topKChunks = 5;
        private double similarityThreshold = 0.45;
        private boolean embeddingSearchEnabled = false;
        /** Provider d'embeddings : none | ollama | gemini | openai */
        private String embeddingProvider = "gemini";
        private String embeddingModel = "text-embedding-004";
        private int embeddingBatchSize = 32;
    }
}
