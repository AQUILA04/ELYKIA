package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.application.tools.AiAssistantTools;
import com.optimize.elykia.ai.domain.AiBillingUnavailableException;
import com.optimize.elykia.ai.domain.AiIntent;
import com.optimize.elykia.ai.domain.AiMessage;
import com.optimize.elykia.ai.domain.AiMessageRole;
import com.optimize.elykia.ai.domain.AiUserContext;
import com.optimize.elykia.ai.domain.SqlQueryResult;
import com.optimize.elykia.ai.infrastructure.config.AiProperties;
import com.optimize.elykia.ai.web.dto.AiChatResponse;
import com.optimize.elykia.ai.web.dto.GuideSourceDto;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiOrchestratorServiceTest {

    @Mock private AiUserContextBuilder userContextBuilder;
    @Mock private IntentClassifier intentClassifier;
    @Mock private SqlGenerationService sqlGenerationService;
    @Mock private SqlValidator sqlValidator;
    @Mock private SqlRowLevelFilter sqlRowLevelFilter;
    @Mock private SqlExecutionService sqlExecutionService;
    @Mock private UserGuideRagService userGuideRagService;
    @Mock private UserGuideAnswerFormatter userGuideAnswerFormatter;
    @Mock private AiConversationService conversationService;
    @Mock private AiMetricsService metricsService;
    @Mock private AiQueryLogService queryLogService;
    @Mock private AiProviderConfigService providerConfigService;
    @Mock private ChatClient agentChatClient;
    @Mock private AiAssistantTools assistantTools;

    private AiProperties aiProperties;
    private AiOrchestratorService orchestratorService;

    private final UUID conversationId = UUID.randomUUID();
    private AiUserContext context;

    @BeforeEach
    void setUp() {
        aiProperties = new AiProperties();
        aiProperties.setAgenticMode(false);
        aiProperties.getSql().setMaxRetries(1);
        orchestratorService = new AiOrchestratorService(
                userContextBuilder, intentClassifier, sqlGenerationService, sqlValidator,
                sqlRowLevelFilter, sqlExecutionService, userGuideRagService, userGuideAnswerFormatter,
                conversationService, aiProperties, metricsService, queryLogService,
                providerConfigService, agentChatClient, assistantTools);

        context = AiUserContext.builder()
                .userId(1L)
                .username("manager")
                .profil("GESTIONNAIRE")
                .collectorScoped(false)
                .agencyScoped(false)
                .today(LocalDate.now())
                .build();
        when(userContextBuilder.build()).thenReturn(context);
        when(conversationService.appendMessage(any(), anyLong(), any(), any(), any(), any()))
                .thenReturn(new AiMessage());
        lenient().when(providerConfigService.getActiveProvider())
                .thenReturn(new AiProviderConfigService.ResolvedProvider("stub", "stub", null, null, null, null));
    }

    @Test
    void routesHowToToRag() {
        when(intentClassifier.decide("Comment créer un crédit ?"))
                .thenReturn(new IntentClassifier.IntentDecision(AiIntent.HOW_TO, List.of(), null));
        var chunk = new UserGuideRagService.GuideChunk("1", "Guide", "/user-guide/test.html", List.of("manager"), "Étapes...");
        when(userGuideRagService.searchChunks(anyString(), eq(context))).thenReturn(List.of(chunk));
        when(userGuideRagService.toSources(anyList())).thenReturn(List.of(
                GuideSourceDto.builder().title("Guide").url("/user-guide/test.html").build()));
        when(userGuideRagService.buildContextText(anyList())).thenReturn("Étapes...");
        when(userGuideAnswerFormatter.format(anyString(), anyString())).thenReturn("Voici les étapes...");

        AiChatResponse response = orchestratorService.process(conversationId, "Comment créer un crédit ?");

        assertEquals(AiIntent.HOW_TO, response.getIntent());
        assertNotNull(response.getSources());
        assertEquals(1, response.getSources().size());
        verify(sqlGenerationService, never()).generateSql(anyString(), any(), anySet());
    }

    @Test
    void routesDataToSqlPipeline() {
        when(metricsService.startSqlTimer()).thenReturn(Timer.start(new SimpleMeterRegistry()));
        when(intentClassifier.decide("Chiffre du jour"))
                .thenReturn(new IntentClassifier.IntentDecision(AiIntent.DATA, List.of("credit"), null));
        when(sqlGenerationService.generateSql(anyString(), eq(context), eq(Set.of("credit")))).thenReturn(
                "SELECT SUM(total_amount) FROM credit WHERE date_reg = CURRENT_DATE LIMIT 1");
        when(sqlRowLevelFilter.apply(anyString(), eq(context))).thenReturn(
                "SELECT SUM(total_amount) FROM credit WHERE date_reg = CURRENT_DATE LIMIT 1");
        when(sqlExecutionService.execute(anyString())).thenReturn(SqlQueryResult.builder()
                .columns(List.of("sum"))
                .rows(List.of(Map.of("sum", 1000)))
                .rowCount(1)
                .build());
        when(sqlGenerationService.formatDataAnswer(anyString(), any())).thenReturn("Le chiffre du jour est 1 000 FCFA.");

        AiChatResponse response = orchestratorService.process(conversationId, "Chiffre du jour");

        assertEquals(AiIntent.DATA, response.getIntent());
        assertEquals(1, response.getRowCount());
        verify(sqlValidator).validate(anyString(), eq(context));
    }

    @Test
    void keepsQuestionAndRepliesWhenBillingBlocksClassification() {
        when(intentClassifier.decide("Chiffre du jour")).thenThrow(billingDenied());

        AiChatResponse response = orchestratorService.process(conversationId, "Chiffre du jour");

        assertEquals(BILLING_REPLY, response.getReply());
        assertNull(response.getIntent());
        verify(conversationService).appendMessage(conversationId, 1L, AiMessageRole.USER, "Chiffre du jour", null, null);
        verify(conversationService).appendMessage(conversationId, 1L, AiMessageRole.ASSISTANT, BILLING_REPLY, null, null);
        verify(queryLogService).logProviderFailure(eq(1L), eq("manager"), eq(conversationId), eq("Chiffre du jour"),
                isNull(), contains("dunning"), anyLong());
    }

    @Test
    void keepsQuestionAndRepliesWhenBillingBlocksSqlGeneration() {
        when(metricsService.startSqlTimer()).thenReturn(Timer.start(new SimpleMeterRegistry()));
        when(intentClassifier.decide("Chiffre du jour"))
                .thenReturn(new IntentClassifier.IntentDecision(AiIntent.DATA, List.of("credit"), null));
        when(sqlGenerationService.generateSql(anyString(), eq(context), anySet())).thenThrow(billingDenied());

        AiChatResponse response = orchestratorService.process(conversationId, "Chiffre du jour");

        assertEquals(BILLING_REPLY, response.getReply());
        assertEquals(AiIntent.DATA, response.getIntent());
        verify(conversationService).appendMessage(conversationId, 1L, AiMessageRole.ASSISTANT, BILLING_REPLY,
                AiIntent.DATA.name(), null);
        verify(queryLogService, never()).logFailure(any(), any(), any(), any(), any(), any(), any(), anyLong());
        verify(metricsService, never()).recordQueryStatus("REJECTED_SQL");
    }

    private static final String BILLING_REPLY = "Un problème de facturation empêche l'assistant de répondre.";

    private static AiBillingUnavailableException billingDenied() {
        return new AiBillingUnavailableException(BILLING_REPLY,
                new IllegalStateException("PERMISSION_DENIED: Lightning dunning decision is deny"));
    }
}
