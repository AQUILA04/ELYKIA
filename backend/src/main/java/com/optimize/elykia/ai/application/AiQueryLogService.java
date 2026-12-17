package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiIntent;
import com.optimize.elykia.ai.domain.AiQueryLog;
import com.optimize.elykia.ai.infrastructure.persistence.AiQueryLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AiQueryLogService {

    private final AiQueryLogRepository repository;

    public record TokenUsage(String provider, String model, int promptTokens, int completionTokens,
                             int totalTokens, BigDecimal estimatedCostUsd) {
        public static TokenUsage empty(String provider, String model) {
            return new TokenUsage(provider, model, 0, 0, 0, BigDecimal.ZERO);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logSuccess(Long userId, String username, UUID conversationId, String question,
                           AiIntent intent, String sql, long durationMs, Integer rowCount, Integer sourcesHit) {
        logSuccess(userId, username, conversationId, question, intent, sql, durationMs, rowCount, sourcesHit, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logSuccess(Long userId, String username, UUID conversationId, String question,
                           AiIntent intent, String sql, long durationMs, Integer rowCount, Integer sourcesHit,
                           TokenUsage usage) {
        AiQueryLog log = baseLog(userId, username, conversationId, question, intent);
        log.setStatus("SUCCESS");
        log.setSqlText(sql);
        log.setDurationMs(durationMs);
        log.setRowCount(rowCount);
        log.setSourcesHit(sourcesHit);
        applyUsage(log, usage);
        repository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logFailure(Long userId, String username, UUID conversationId, String question,
                           AiIntent intent, String sql, String errorMessage, long durationMs) {
        AiQueryLog log = baseLog(userId, username, conversationId, question, intent);
        log.setStatus(intent == AiIntent.DATA ? "REJECTED_SQL" : "FAILED");
        log.setSqlText(sql);
        log.setErrorMessage(errorMessage);
        log.setDurationMs(durationMs);
        repository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logProviderFailure(Long userId, String username, UUID conversationId, String question,
                                   AiIntent intent, String errorMessage, long durationMs) {
        AiQueryLog log = baseLog(userId, username, conversationId, question, intent);
        log.setStatus("FAILED");
        log.setErrorMessage(errorMessage);
        log.setDurationMs(durationMs);
        repository.save(log);
    }

    private static void applyUsage(AiQueryLog log, TokenUsage usage) {
        if (usage == null) {
            return;
        }
        log.setProvider(usage.provider());
        log.setModel(usage.model());
        log.setPromptTokens(usage.promptTokens());
        log.setCompletionTokens(usage.completionTokens());
        log.setTotalTokens(usage.totalTokens());
        log.setEstimatedCostUsd(usage.estimatedCostUsd());
    }

    private AiQueryLog baseLog(Long userId, String username, UUID conversationId,
                               String question, AiIntent intent) {
        AiQueryLog log = new AiQueryLog();
        log.setUserId(userId);
        log.setUsername(username);
        log.setConversationId(conversationId);
        log.setQuestion(question);
        log.setIntent(intent != null ? intent.name() : null);
        return log;
    }
}
