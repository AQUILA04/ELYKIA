package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.application.tools.AiAssistantTools;
import com.optimize.elykia.ai.domain.AiBillingUnavailableException;
import com.optimize.elykia.ai.domain.AiIntent;
import com.optimize.elykia.ai.domain.AiMessageRole;
import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlQueryResult;
import com.optimize.elykia.ai.domain.SqlValidationException;
import com.optimize.elykia.ai.infrastructure.config.AiConfiguration;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import com.optimize.elykia.ai.web.dto.AiChatResponse;
import com.optimize.elykia.ai.web.dto.GuideSourceDto;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Orchestrateur principal d'Elykia IA.
 * <p>
 * IMPORTANT : volontairement SANS {@code @Transactional} pour ne jamais bloquer
 * une connexion HikariCP pendant les appels HTTP LLM (chaque écriture BDD ouvre
 * sa propre transaction courte).
 */
@Service
@ConditionalOnProperty(name = "elykia.ai.enabled", havingValue = "true")
@Slf4j
public class AiOrchestratorService {

    private static final int MAX_CAUSE_DEPTH = 10;

    private static final String AGENT_SYSTEM_PROMPT = """
            Tu es Elykia IA, l'assistant métier de la plateforme ELYKIA (vente à crédit, recouvrement, tontines, stock magasin & commercial, finance).
            Réponds toujours en français, de façon concise et professionnelle. Montants en FCFA.
            Tu disposes des outils :
            - `searchUserGuide` : pour toute question d'utilisation ou règle métier.
            - `inspectSchema` : pour découvrir les tables/colonnes autorisées avant d'écrire du SQL.
            - `executeReadOnlySql` : pour exécuter une requête SELECT PostgreSQL sécurisée.
            Règles :
            - N'invente jamais de chiffres ni de procédures.
            - Si tu retournes des données SQL, l'UI affiche déjà un tableau : donne uniquement une synthèse courte, sans tableau Markdown géant.
            - Utilise les tables canoniques (`warehouse_stock_position`, `commercial_stock_request`, `credit_timeline`, `commercial_username`).
            """;

    public interface StreamSink {
        void onStatus(String step);
        void onData(SqlQueryResult result, String exposedSql);
        void onSources(List<GuideSourceDto> sources);
        void onToken(String text);
        void onDone(AiChatResponse response);
        void onError(String message);
    }

    private static final StreamSink NOOP_SINK = new StreamSink() {
        @Override public void onStatus(String step) {}
        @Override public void onData(SqlQueryResult result, String exposedSql) {}
        @Override public void onSources(List<GuideSourceDto> sources) {}
        @Override public void onToken(String text) {}
        @Override public void onDone(AiChatResponse response) {}
        @Override public void onError(String message) {}
    };

    private final AiUserContextBuilder userContextBuilder;
    private final IntentClassifier intentClassifier;
    private final SqlGenerationService sqlGenerationService;
    private final SqlValidator sqlValidator;
    private final SqlRowLevelFilter sqlRowLevelFilter;
    private final SqlExecutionService sqlExecutionService;
    private final UserGuideRagService userGuideRagService;
    private final UserGuideAnswerFormatter userGuideAnswerFormatter;
    private final AiConversationService conversationService;
    private final AiProperties aiProperties;
    private final AiMetricsService metricsService;
    private final AiQueryLogService queryLogService;
    private final AiProviderConfigService providerConfigService;
    private final ChatClient agentChatClient;
    private final AiAssistantTools assistantTools;

    public AiOrchestratorService(
            AiUserContextBuilder userContextBuilder,
            IntentClassifier intentClassifier,
            SqlGenerationService sqlGenerationService,
            SqlValidator sqlValidator,
            SqlRowLevelFilter sqlRowLevelFilter,
            SqlExecutionService sqlExecutionService,
            UserGuideRagService userGuideRagService,
            UserGuideAnswerFormatter userGuideAnswerFormatter,
            AiConversationService conversationService,
            AiProperties aiProperties,
            AiMetricsService metricsService,
            AiQueryLogService queryLogService,
            AiProviderConfigService providerConfigService,
            @Qualifier(AiConfiguration.AGENT_CHAT_CLIENT) ChatClient agentChatClient,
            AiAssistantTools assistantTools) {
        this.userContextBuilder = userContextBuilder;
        this.intentClassifier = intentClassifier;
        this.sqlGenerationService = sqlGenerationService;
        this.sqlValidator = sqlValidator;
        this.sqlRowLevelFilter = sqlRowLevelFilter;
        this.sqlExecutionService = sqlExecutionService;
        this.userGuideRagService = userGuideRagService;
        this.userGuideAnswerFormatter = userGuideAnswerFormatter;
        this.conversationService = conversationService;
        this.aiProperties = aiProperties;
        this.metricsService = metricsService;
        this.queryLogService = queryLogService;
        this.providerConfigService = providerConfigService;
        this.agentChatClient = agentChatClient;
        this.assistantTools = assistantTools;
    }

    public AiChatResponse process(UUID conversationId, String userMessage) {
        AiUserContext context = userContextBuilder.build();
        return executeInternal(conversationId, userMessage, context, NOOP_SINK, false);
    }

    public void processStream(UUID conversationId, String userMessage, AiUserContext context, StreamSink sink) {
        try {
            AiChatResponse response = executeInternal(conversationId, userMessage, context, sink, true);
            sink.onDone(response);
        } catch (Exception e) {
            log.warn("AI streaming failed: {}", e.getMessage(), e);
            sink.onError(e.getMessage() != null ? e.getMessage() : "Erreur lors de la génération de la réponse.");
        }
    }

    private AiChatResponse executeInternal(UUID conversationId, String userMessage,
                                           AiUserContext context, StreamSink sink, boolean stream) {
        long startMs = System.currentTimeMillis();
        conversationService.appendMessage(conversationId, context.getUserId(),
                AiMessageRole.USER, userMessage, null, null);

        if (aiProperties.isAgenticMode()) {
            return executeAgentic(conversationId, userMessage, context, startMs, sink, stream);
        }

        AiIntent intent = null;
        try {
            sink.onStatus("CLASSIFYING");
            IntentClassifier.IntentDecision decision = intentClassifier.decide(userMessage);
            intent = decision.intent();
            metricsService.recordIntent(intent);

            return switch (intent) {
                case HOW_TO -> processHowTo(conversationId, context, userMessage, startMs, sink, stream);
                case DATA -> processData(conversationId, context, userMessage, decision.domainSet(), startMs, sink, stream);
                case CLARIFICATION -> processSimpleReply(conversationId, context, userMessage, AiIntent.CLARIFICATION,
                        decision.clarificationQuestion() != null && !decision.clarificationQuestion().isBlank()
                                ? decision.clarificationQuestion()
                                : "Pouvez-vous préciser votre question (période, agence, commercial ou module concerné) ?",
                        startMs, sink);
                case OUT_OF_SCOPE -> processSimpleReply(conversationId, context, userMessage, AiIntent.OUT_OF_SCOPE,
                        "Je suis spécialisé sur la plateforme ELYKIA (ventes à crédit, recouvrement, tontines, stock, finance et guide utilisateur). "
                                + "Posez-moi une question liée à votre activité.",
                        startMs, sink);
            };
        } catch (Exception e) {
            AiBillingUnavailableException billing = findBillingDenial(e);
            if (billing != null) {
                AiChatResponse reply = replyBillingUnavailable(conversationId, context, userMessage, intent, billing, startMs);
                sink.onToken(reply.getReply());
                return reply;
            }
            if (intent == AiIntent.HOW_TO) {
                long durationMs = System.currentTimeMillis() - startMs;
                queryLogService.logFailure(context.getUserId(), context.getUsername(), conversationId,
                        userMessage, intent, null, e.getMessage(), durationMs);
                metricsService.recordQueryStatus("FAILED");
            }
            throw e;
        }
    }

    private AiChatResponse executeAgentic(UUID conversationId, String userMessage, AiUserContext context,
                                          long startMs, StreamSink sink, boolean stream) {
        sink.onStatus("THINKING");
        AiAssistantTools.TurnArtifacts artifacts = new AiAssistantTools.TurnArtifacts();
        String userPrompt = "Date du jour : " + context.getToday()
                + " | Profil : " + context.getProfil()
                + "\n" + userMessage;

        var spec = agentChatClient.prompt()
                .system(AGENT_SYSTEM_PROMPT)
                .user(userPrompt)
                .tools(assistantTools)
                .toolContext(Map.of(
                        AiAssistantTools.CTX_USER, context,
                        AiAssistantTools.CTX_ARTIFACTS, artifacts))
                .advisors(SessionAdvisors.session(conversationId.toString()));

        StringBuilder replyBuilder = new StringBuilder();
        AtomicInteger promptTokens = new AtomicInteger();
        AtomicInteger completionTokens = new AtomicInteger();

        try {
            if (stream) {
                spec.stream().chatResponse().toIterable().forEach(resp -> {
                    extractUsage(resp, promptTokens, completionTokens);
                    String chunk = extractText(resp);
                    if (chunk != null && !chunk.isEmpty()) {
                        replyBuilder.append(chunk);
                        sink.onToken(chunk);
                    }
                });
            } else {
                ChatResponse resp = spec.call().chatResponse();
                extractUsage(resp, promptTokens, completionTokens);
                String text = extractText(resp);
                if (text != null) {
                    replyBuilder.append(text);
                }
            }
        } catch (Exception e) {
            AiBillingUnavailableException billing = findBillingDenial(e);
            if (billing != null) {
                return replyBillingUnavailable(conversationId, context, userMessage, null, billing, startMs);
            }
            throw e;
        }

        String reply = replyBuilder.toString();
        AiIntent intent = artifacts.isUsedData() ? AiIntent.DATA : AiIntent.HOW_TO;
        metricsService.recordIntent(intent);

        Map<String, Object> metadata = new HashMap<>();
        SqlQueryResult sqlResult = artifacts.getLastSqlResult();
        String exposedSql = aiProperties.getSql().isExposeSqlToUser() ? artifacts.getLastSql() : null;
        if (sqlResult != null) {
            metadata.put("rowCount", sqlResult.getRowCount());
            metadata.put("columns", sqlResult.getColumns());
            metadata.put("preview", sqlResult.getRows());
            if (exposedSql != null) {
                metadata.put("sql", exposedSql);
            }
            sink.onData(sqlResult, exposedSql);
        }
        if (!artifacts.getSources().isEmpty()) {
            metadata.put("sources", artifacts.getSources());
            sink.onSources(artifacts.getSources());
            metricsService.recordHelpSourcesHit(artifacts.getSources().size());
        }

        conversationService.appendMessage(conversationId, context.getUserId(),
                AiMessageRole.ASSISTANT, reply, intent.name(), metadata.isEmpty() ? null : metadata);

        var usage = buildUsage(promptTokens.get(), completionTokens.get());
        metricsService.recordTokenUsage(usage.provider(), usage.model(), usage.promptTokens(), usage.completionTokens());
        queryLogService.logSuccess(context.getUserId(), context.getUsername(), conversationId,
                userMessage, intent, artifacts.getLastSql(), System.currentTimeMillis() - startMs,
                sqlResult != null ? sqlResult.getRowCount() : null,
                artifacts.getSources().isEmpty() ? null : artifacts.getSources().size(),
                usage);
        metricsService.recordQueryStatus("SUCCESS");

        return AiChatResponse.builder()
                .conversationId(conversationId)
                .reply(reply)
                .intent(intent)
                .rowCount(sqlResult != null ? sqlResult.getRowCount() : null)
                .columns(sqlResult != null ? sqlResult.getColumns() : null)
                .preview(sqlResult != null ? sqlResult.getRows() : null)
                .sources(artifacts.getSources().isEmpty() ? null : artifacts.getSources())
                .sql(exposedSql)
                .build();
    }

    private AiChatResponse processSimpleReply(UUID conversationId, AiUserContext context, String userMessage,
                                              AiIntent intent, String reply, long startMs, StreamSink sink) {
        sink.onToken(reply);
        conversationService.appendMessage(conversationId, context.getUserId(),
                AiMessageRole.ASSISTANT, reply, intent.name(), null);
        queryLogService.logSuccess(context.getUserId(), context.getUsername(), conversationId,
                userMessage, intent, null, System.currentTimeMillis() - startMs, null, null,
                buildUsage(0, 0));
        metricsService.recordQueryStatus("SUCCESS");
        return AiChatResponse.builder()
                .conversationId(conversationId)
                .reply(reply)
                .intent(intent)
                .build();
    }

    private AiChatResponse processHowTo(UUID conversationId, AiUserContext context, String userMessage,
                                        long startMs, StreamSink sink, boolean stream) {
        sink.onStatus("SEARCHING_GUIDE");
        List<UserGuideRagService.GuideChunk> matches = userGuideRagService.searchChunks(userMessage, context);
        List<GuideSourceDto> sources = userGuideRagService.toSources(matches);
        String docContext = userGuideRagService.buildContextText(matches);
        sink.onSources(sources);
        metricsService.recordHelpSourcesHit(sources.size());

        sink.onStatus("FORMATTING");
        String reply;
        AtomicInteger promptTokens = new AtomicInteger();
        AtomicInteger completionTokens = new AtomicInteger();
        if (stream) {
            reply = consumeStream(userGuideAnswerFormatter.stream(userMessage, docContext), sink, promptTokens, completionTokens);
        } else {
            reply = userGuideAnswerFormatter.format(userMessage, docContext);
        }

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("sources", sources);
        conversationService.appendMessage(conversationId, context.getUserId(),
                AiMessageRole.ASSISTANT, reply, AiIntent.HOW_TO.name(), metadata);

        var usage = buildUsage(promptTokens.get(), completionTokens.get());
        metricsService.recordTokenUsage(usage.provider(), usage.model(), usage.promptTokens(), usage.completionTokens());
        queryLogService.logSuccess(context.getUserId(), context.getUsername(), conversationId,
                userMessage, AiIntent.HOW_TO, null, System.currentTimeMillis() - startMs,
                null, sources.size(), usage);
        metricsService.recordQueryStatus("SUCCESS");

        return AiChatResponse.builder()
                .conversationId(conversationId)
                .reply(reply)
                .intent(AiIntent.HOW_TO)
                .sources(sources)
                .build();
    }

    private AiChatResponse processData(UUID conversationId, AiUserContext context, String userMessage,
                                       Set<String> domains, long startMs, StreamSink sink, boolean stream) {
        sink.onStatus("QUERYING_DATA");
        Timer.Sample sqlTimer = metricsService.startSqlTimer();
        String sql = sqlGenerationService.generateSql(userMessage, context, domains);
        SqlQueryResult result = null;
        String lastError;
        int maxRetries = aiProperties.getSql().getMaxRetries();
        boolean sqlSuccess = false;

        try {
            for (int attempt = 0; attempt <= maxRetries; attempt++) {
                try {
                    sqlValidator.validate(sql, context);
                    String securedSql = sqlRowLevelFilter.apply(sql, context);
                    result = sqlExecutionService.execute(securedSql);
                    sql = securedSql;
                    sqlSuccess = true;
                    break;
                } catch (SqlValidationException e) {
                    lastError = e.getMessage();
                    if (attempt >= maxRetries) {
                        throw e;
                    }
                    sql = sqlGenerationService.fixSql(userMessage, sql, lastError, context);
                } catch (DataAccessException e) {
                    lastError = e.getMostSpecificCause().getMessage();
                    log.warn("SQL execution failed (attempt {}): {}", attempt + 1, lastError);
                    if (attempt >= maxRetries) {
                        throw new SqlValidationException("Exécution SQL échouée : " + lastError);
                    }
                    sql = sqlGenerationService.fixSql(userMessage, sql, lastError, context);
                }
            }

            if (result == null) {
                throw new SqlValidationException("Impossible d'exécuter la requête.");
            }

            String exposedSql = aiProperties.getSql().isExposeSqlToUser() ? sql : null;
            sink.onData(result, exposedSql);
            sink.onStatus("FORMATTING");

            AtomicInteger promptTokens = new AtomicInteger();
            AtomicInteger completionTokens = new AtomicInteger();
            String reply = stream
                    ? consumeStream(sqlGenerationService.streamDataAnswer(userMessage, result), sink, promptTokens, completionTokens)
                    : sqlGenerationService.formatDataAnswer(userMessage, result);

            Map<String, Object> metadata = new HashMap<>();
            metadata.put("rowCount", result.getRowCount());
            metadata.put("columns", result.getColumns());
            metadata.put("preview", result.getRows());
            if (exposedSql != null) {
                metadata.put("sql", exposedSql);
            }
            conversationService.appendMessage(conversationId, context.getUserId(),
                    AiMessageRole.ASSISTANT, reply, AiIntent.DATA.name(), metadata);

            var usage = buildUsage(promptTokens.get(), completionTokens.get());
            metricsService.recordTokenUsage(usage.provider(), usage.model(), usage.promptTokens(), usage.completionTokens());
            queryLogService.logSuccess(context.getUserId(), context.getUsername(), conversationId,
                    userMessage, AiIntent.DATA, sql, System.currentTimeMillis() - startMs,
                    result.getRowCount(), null, usage);
            metricsService.recordQueryStatus("SUCCESS");

            return AiChatResponse.builder()
                    .conversationId(conversationId)
                    .reply(reply)
                    .intent(AiIntent.DATA)
                    .rowCount(result.getRowCount())
                    .columns(result.getColumns())
                    .preview(result.getRows())
                    .sql(exposedSql)
                    .build();
        } catch (Exception e) {
            if (findBillingDenial(e) == null) {
                queryLogService.logFailure(context.getUserId(), context.getUsername(), conversationId,
                        userMessage, AiIntent.DATA, sql, e.getMessage(), System.currentTimeMillis() - startMs);
                metricsService.recordQueryStatus("REJECTED_SQL");
            }
            throw e;
        } finally {
            metricsService.recordSqlLatency(sqlTimer, sqlSuccess);
        }
    }

    private AiQueryLogService.TokenUsage buildUsage(int promptTokens, int completionTokens) {
        var active = providerConfigService != null ? providerConfigService.getActiveProvider() : null;
        String provider = active != null ? active.provider() : aiProperties.getProvider();
        String model = active != null ? active.model() : aiProperties.getModel();
        return new AiQueryLogService.TokenUsage(
                provider, model, promptTokens, completionTokens, promptTokens + completionTokens, BigDecimal.ZERO);
    }

    private static String consumeStream(Flux<ChatResponse> flux, StreamSink sink,
                                        AtomicInteger promptTokens, AtomicInteger completionTokens) {
        StringBuilder sb = new StringBuilder();
        flux.toIterable().forEach(resp -> {
            extractUsage(resp, promptTokens, completionTokens);
            String chunk = extractText(resp);
            if (chunk != null && !chunk.isEmpty()) {
                sb.append(chunk);
                sink.onToken(chunk);
            }
        });
        return sb.toString();
    }

    private static String extractText(ChatResponse resp) {
        if (resp == null || resp.getResult() == null || resp.getResult().getOutput() == null) {
            return null;
        }
        return resp.getResult().getOutput().getText();
    }

    private static void extractUsage(ChatResponse resp, AtomicInteger promptTokens, AtomicInteger completionTokens) {
        if (resp == null || resp.getMetadata() == null || resp.getMetadata().getUsage() == null) {
            return;
        }
        Usage usage = resp.getMetadata().getUsage();
        if (usage.getPromptTokens() != null && usage.getPromptTokens() > 0) {
            promptTokens.set(usage.getPromptTokens());
        }
        if (usage.getCompletionTokens() != null && usage.getCompletionTokens() > 0) {
            completionTokens.set(usage.getCompletionTokens());
        }
    }

    private AiChatResponse replyBillingUnavailable(UUID conversationId, AiUserContext context, String userMessage,
                                                   AiIntent intent, AiBillingUnavailableException billing,
                                                   long startMs) {
        String reply = billing.getMessage();
        conversationService.appendMessage(conversationId, context.getUserId(),
                AiMessageRole.ASSISTANT, reply, intent != null ? intent.name() : null, null);
        queryLogService.logProviderFailure(context.getUserId(), context.getUsername(), conversationId,
                userMessage, intent, rootCauseMessage(billing), System.currentTimeMillis() - startMs);
        metricsService.recordQueryStatus("BILLING_BLOCKED");
        return AiChatResponse.builder()
                .conversationId(conversationId)
                .reply(reply)
                .intent(intent)
                .build();
    }

    private static AiBillingUnavailableException findBillingDenial(Throwable error) {
        Throwable cause = error;
        for (int depth = 0; cause != null && depth < MAX_CAUSE_DEPTH; depth++) {
            if (cause instanceof AiBillingUnavailableException billing) {
                return billing;
            }
            Throwable next = cause.getCause();
            cause = next == cause ? null : next;
        }
        return null;
    }

    private static String rootCauseMessage(Throwable error) {
        Throwable cause = error;
        for (int depth = 0; cause.getCause() != null && cause.getCause() != cause && depth < MAX_CAUSE_DEPTH; depth++) {
            cause = cause.getCause();
        }
        return cause.getMessage();
    }
}
