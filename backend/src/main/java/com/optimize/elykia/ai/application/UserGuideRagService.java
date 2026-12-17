package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.infrastructure.config.AiEmbeddingConfiguration;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import com.optimize.elykia.ai.web.dto.GuideSourceDto;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Service RAG du guide utilisateur ELYKIA :
 * - filtrage strict par rôle/profil utilisateur (un commercial ne voit jamais la doc admin),
 * - indexation batch idempotente dans PGVector via {@link VectorStore} et hash SHA-256
 *   persisté dans {@code ai_guide_index_meta} (via {@link JdbcClient}),
 * - recherche sémantique via {@link VectorStoreDocumentRetriever} (Spring AI 2.1 {@code spring-ai-rag}),
 * - repli sur recherche hybride par mots-clés (avec {@code GuideVectorSearch} si actif sans PGVector).
 */
@Service
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@Slf4j
public class UserGuideRagService {

    private static final String META_ID = "user-guide";

    private final ObjectMapper objectMapper;
    private final ResourceLoader resourceLoader;
    private final AiProperties aiProperties;
    private final UserGuideAnswerFormatter answerFormatter;
    private final GuideVectorSearch guideVectorSearch;
    private final VectorStore vectorStore;
    private final JdbcClient jdbcClient;
    private final Clock clock;

    @Getter
    private List<GuideChunk> chunks = List.of();

    public UserGuideRagService(
            ObjectMapper objectMapper,
            ResourceLoader resourceLoader,
            AiProperties aiProperties,
            UserGuideAnswerFormatter answerFormatter,
            GuideVectorSearch guideVectorSearch,
            @Qualifier(AiEmbeddingConfiguration.ELYKIA_GUIDE_VECTOR_STORE) ObjectProvider<VectorStore> vectorStoreProvider,
            DataSource dataSource,
            Clock clock) {
        this.objectMapper = objectMapper;
        this.resourceLoader = resourceLoader;
        this.aiProperties = aiProperties;
        this.answerFormatter = answerFormatter;
        this.guideVectorSearch = guideVectorSearch;
        this.vectorStore = vectorStoreProvider.getIfAvailable();
        this.jdbcClient = JdbcClient.create(dataSource);
        this.clock = clock;
    }

    @PostConstruct
    void loadIndex() {
        try {
            Resource resource = resourceLoader.getResource(aiProperties.getHelp().getUserGuideIndexPath());
            byte[] bytes = resource.getInputStream().readAllBytes();
            String sha256 = sha256Hex(bytes);
            List<GuideChunk> loaded = objectMapper.readValue(bytes, new TypeReference<>() {});
            chunks = loaded;
            log.info("User guide index loaded: {} chunks (pgvector: {}, in-memory vector: {})",
                    chunks.size(), vectorStore != null, guideVectorSearch.isAvailable());

            if (vectorStore != null && !loaded.isEmpty()) {
                Thread.ofVirtual()
                        .name("ai-guide-pgvector-init")
                        .start(() -> syncVectorStoreIfChanged(loaded, sha256));
            } else if (guideVectorSearch.isAvailable() && !loaded.isEmpty()) {
                Thread.ofVirtual()
                        .name("ai-guide-embedding-init")
                        .start(() -> guideVectorSearch.indexChunks(loaded));
            }
        } catch (Exception e) {
            log.error("Failed to load user guide index", e);
            chunks = List.of();
        }
    }

    public UserGuideAnswer answer(String question) {
        return answer(question, null);
    }

    public UserGuideAnswer answer(String question, AiUserContext userContext) {
        List<GuideChunk> matches = searchChunks(question, userContext);
        String context = buildContextText(matches);
        String reply = answerFormatter.format(question, context);
        return new UserGuideAnswer(reply, toSources(matches));
    }

    public List<GuideChunk> searchChunks(String question, AiUserContext userContext) {
        int topK = aiProperties.getHelp().getTopKChunks();
        Set<String> allowedRoles = resolveAllowedGuideRoles(userContext);

        if (vectorStore != null) {
            List<GuideChunk> vectorMatches = searchPgVector(question, allowedRoles, topK);
            if (!vectorMatches.isEmpty()) {
                return vectorMatches;
            }
        }

        List<GuideChunk> eligible = chunks.stream()
                .filter(c -> isChunkAllowedForRoles(c, allowedRoles))
                .toList();

        if (guideVectorSearch.isAvailable()) {
            List<GuideChunk> memMatches = guideVectorSearch.search(question, eligible, topK);
            if (!memMatches.isEmpty()) {
                return memMatches;
            }
        }
        return keywordSearch(question, eligible, topK);
    }

    public String buildContextText(List<GuideChunk> matches) {
        return matches.stream()
                .map(c -> "### " + c.title() + " (" + c.path() + ")\n" + c.content())
                .reduce((a, b) -> a + "\n\n" + b)
                .orElse("Aucune documentation trouvée pour votre profil.");
    }

    public List<GuideSourceDto> toSources(List<GuideChunk> matches) {
        return matches.stream()
                .map(c -> GuideSourceDto.builder().title(c.title()).url(c.path()).build())
                .toList();
    }

    private List<GuideChunk> searchPgVector(String question, Set<String> allowedRoles, int topK) {
        try {
            VectorStoreDocumentRetriever.Builder builder = VectorStoreDocumentRetriever.builder()
                    .vectorStore(vectorStore)
                    .topK(topK * 2)
                    .similarityThreshold(aiProperties.getHelp().getSimilarityThreshold());

            if (!allowedRoles.isEmpty()) {
                FilterExpressionBuilder fb = new FilterExpressionBuilder();
                FilterExpressionBuilder.Op filter = null;
                for (String role : allowedRoles) {
                    FilterExpressionBuilder.Op matches = fb.eq(roleKey(role), true);
                    filter = filter == null ? matches : fb.or(filter, matches);
                }
                builder.filterExpression(filter.build());
            }

            List<Document> docs = builder.build().retrieve(new Query(question));
            return docs.stream()
                    .map(doc -> new GuideChunk(
                            doc.getId(),
                            String.valueOf(doc.getMetadata().getOrDefault("title", "Guide")),
                            String.valueOf(doc.getMetadata().getOrDefault("path", "")),
                            rolesOf(doc.getMetadata()),
                            doc.getText()))
                    .limit(topK)
                    .toList();
        } catch (Exception e) {
            log.warn("PGVector search failed, falling back to keyword search: {}", e.getMessage());
            return List.of();
        }
    }

    private void syncVectorStoreIfChanged(List<GuideChunk> loaded, String sha256) {
        String provider = aiProperties.getHelp().getEmbeddingProvider();
        String model = aiProperties.getHelp().getEmbeddingModel();
        try {
            String existingSha = jdbcClient.sql("""
                    SELECT content_sha256 FROM ai_guide_index_meta
                    WHERE id = :id AND embedding_provider = :provider AND embedding_model = :model
                    """)
                    .param("id", META_ID)
                    .param("provider", provider)
                    .param("model", model)
                    .query(String.class)
                    .optional()
                    .orElse(null);

            String version = sha256Hex(("v2:" + sha256).getBytes(StandardCharsets.UTF_8));
            if (version.equals(existingSha)) {
                log.info("PGVector guide index already up to date (sha256={}).", sha256.substring(0, 12));
                return;
            }

            int batchSize = Math.max(1, aiProperties.getHelp().getEmbeddingBatchSize());
            List<Document> batch = new ArrayList<>(batchSize);
            int total = 0;
            List<String> ids = new ArrayList<>(loaded.size());
            for (GuideChunk chunk : loaded) {
                Map<String, Object> metadata = new LinkedHashMap<>();
                metadata.put("chunkId", chunk.id());
                metadata.put("title", chunk.title() != null ? chunk.title() : "");
                metadata.put("path", chunk.path() != null ? chunk.path() : "");
                if (chunk.roles() == null || chunk.roles().isEmpty()) {
                    metadata.put(roleKey("all"), true);
                } else {
                    chunk.roles().forEach(role -> metadata.put(roleKey(role), true));
                }
                // Identifiant stable : une réindexation met à jour au lieu de dupliquer.
                String documentId = UUID.nameUUIDFromBytes(
                        (chunk.id() + "|" + chunk.path()).getBytes(StandardCharsets.UTF_8)).toString();
                ids.add(documentId);
                String text = (chunk.title() != null ? chunk.title() + "\n" : "")
                        + (chunk.content() != null ? chunk.content() : "");
                batch.add(new Document(documentId, text, metadata));
                if (batch.size() >= batchSize) {
                    vectorStore.add(batch);
                    total += batch.size();
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) {
                vectorStore.add(batch);
                total += batch.size();
            }

            jdbcClient.sql("DELETE FROM ai_guide_vector_store WHERE id::text NOT IN (:ids)")
                    .param("ids", ids)
                    .update();

            jdbcClient.sql("""
                    INSERT INTO ai_guide_index_meta (id, content_sha256, embedding_provider, embedding_model, chunk_count, indexed_at)
                    VALUES (:id, :sha, :provider, :model, :count, :now)
                    ON CONFLICT (id) DO UPDATE SET
                        content_sha256 = EXCLUDED.content_sha256,
                        embedding_provider = EXCLUDED.embedding_provider,
                        embedding_model = EXCLUDED.embedding_model,
                        chunk_count = EXCLUDED.chunk_count,
                        indexed_at = EXCLUDED.indexed_at
                    """)
                    .param("id", META_ID)
                    .param("sha", version)
                    .param("provider", provider)
                    .param("model", model)
                    .param("count", total)
                    .param("now", LocalDateTime.now(clock))
                    .update();

            log.info("PGVector guide index updated: {} chunks indexed (sha256={}).", total, sha256.substring(0, 12));
        } catch (Exception e) {
            log.warn("Failed to sync guide chunks to PGVector (keyword fallback remains active): {}", e.getMessage());
        }
    }

    private static String roleKey(String role) {
        return "role_" + role.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "_");
    }

    private static List<String> rolesOf(Map<String, Object> metadata) {
        return metadata.keySet().stream()
                .filter(key -> key.startsWith("role_"))
                .map(key -> key.substring("role_".length()))
                .toList();
    }

    private List<GuideChunk> keywordSearch(String question, List<GuideChunk> eligible, int topK) {
        if (question == null || question.isBlank() || eligible.isEmpty()) {
            return List.of();
        }
        String[] tokens = question.toLowerCase(Locale.FRENCH).split("[^\\p{L}\\p{N}_]+");
        List<ScoredChunk> scored = new ArrayList<>();
        for (GuideChunk chunk : eligible) {
            String title = chunk.title() != null ? chunk.title().toLowerCase(Locale.FRENCH) : "";
            String content = chunk.content() != null ? chunk.content().toLowerCase(Locale.FRENCH) : "";
            int score = 0;
            for (String token : tokens) {
                if (token.length() > 2) {
                    if (title.contains(token)) {
                        score += 3;
                    }
                    if (content.contains(token)) {
                        score += 1;
                    }
                }
            }
            if (score > 0) {
                scored.add(new ScoredChunk(chunk, score));
            }
        }
        scored.sort(Comparator.comparingInt(ScoredChunk::score).reversed());
        return scored.stream().limit(topK).map(ScoredChunk::chunk).toList();
    }

    static Set<String> resolveAllowedGuideRoles(AiUserContext context) {
        if (context == null || context.isAdmin()) {
            return Set.of(); // empty = unrestricted
        }
        String profil = context.getProfil() != null ? context.getProfil().toUpperCase(Locale.ROOT) : "";
        return switch (profil) {
            case "PROMOTER" -> Set.of("all", "commercial");
            case "STOREKEEPER", "STOREKEEPER_MANAGER" -> Set.of("all", "storekeeper");
            case "RECOVERY_MANAGER" -> Set.of("all", "recovery_manager", "commercial");
            case "GESTIONNAIRE", "SECRETARY", "CASHIER" ->
                    Set.of("all", "manager", "commercial", "storekeeper", "recovery_manager");
            default -> Set.of("all");
        };
    }

    static boolean isChunkAllowedForRoles(GuideChunk chunk, Set<String> allowedRoles) {
        if (allowedRoles.isEmpty() || chunk.roles() == null || chunk.roles().isEmpty()) {
            return true;
        }
        for (String role : chunk.roles()) {
            if (role != null && allowedRoles.contains(role.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public record GuideChunk(String id, String title, String path, List<String> roles, String content) {}

    public record UserGuideAnswer(String reply, List<GuideSourceDto> sources) {}

    private record ScoredChunk(GuideChunk chunk, int score) {}
}
