package com.optimize.elykia.ai.application;

import com.optimize.elykia.ai.domain.AiQueryLog;
import com.optimize.elykia.ai.infrastructure.persistence.AiQueryLogRepository;
import com.optimize.elykia.ai.web.dto.AiAdminStatsDto;
import com.optimize.elykia.ai.web.dto.FrequentQuestionDto;
import com.optimize.elykia.ai.web.dto.RejectedSqlDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AiAdminStatsService {

    private final AiQueryLogRepository queryLogRepository;
    private final AiProviderConfigService providerConfigService;
    private final Clock clock;

    public AiAdminStatsDto getStats(int days) {
        LocalDateTime since = LocalDateTime.now(clock).minusDays(days);
        List<FrequentQuestionDto> frequentQuestions = queryLogRepository.findFrequentQuestions(since, 15)
                .stream()
                .map(row -> FrequentQuestionDto.builder()
                        .question((String) row[0])
                        .count(((Number) row[1]).longValue())
                        .build())
                .toList();

        List<RejectedSqlDto> rejectedSql = queryLogRepository
                .findTop50ByStatusInAndCreatedAtAfterOrderByCreatedAtDesc(
                        List.of("REJECTED_SQL", "FAILED"), since)
                .stream()
                .map(this::toRejectedSql)
                .toList();

        Map<String, Long> intentDistribution = new LinkedHashMap<>();
        for (Object[] row : queryLogRepository.countByIntentSince(since)) {
            String intent = row[0] != null ? row[0].toString() : "UNKNOWN";
            intentDistribution.put(intent, ((Number) row[1]).longValue());
        }

        Double avgLatency = queryLogRepository.averageDataLatencySince(since);

        long promptTokens = 0L;
        long completionTokens = 0L;
        long totalTokens = 0L;
        BigDecimal totalCost = BigDecimal.ZERO;
        Object[] usage = queryLogRepository.sumUsageSince(since);
        if (usage != null && usage.length > 0 && usage[0] instanceof Object[] inner) {
            usage = inner;
        }
        if (usage != null && usage.length >= 4) {
            promptTokens = usage[0] instanceof Number n ? n.longValue() : 0L;
            completionTokens = usage[1] instanceof Number n ? n.longValue() : 0L;
            totalTokens = usage[2] instanceof Number n ? n.longValue() : 0L;
            if (usage[3] instanceof BigDecimal bd) {
                totalCost = bd;
            } else if (usage[3] instanceof Number n) {
                totalCost = BigDecimal.valueOf(n.doubleValue());
            }
        }

        var active = providerConfigService.getActiveProvider();

        return AiAdminStatsDto.builder()
                .periodDays(days)
                .frequentQuestions(frequentQuestions)
                .rejectedSql(rejectedSql)
                .intentDistribution(intentDistribution)
                .averageDataLatencyMs(avgLatency != null ? avgLatency.longValue() : 0L)
                .totalPromptTokens(promptTokens)
                .totalCompletionTokens(completionTokens)
                .totalTokens(totalTokens)
                .totalEstimatedCostUsd(totalCost)
                .activeProvider(active.provider())
                .activeModel(active.model())
                .build();
    }

    private RejectedSqlDto toRejectedSql(AiQueryLog log) {
        return RejectedSqlDto.builder()
                .question(log.getQuestion())
                .sql(log.getSqlText())
                .error(log.getErrorMessage())
                .username(log.getUsername())
                .createdAt(log.getCreatedAt())
                .build();
    }
}
