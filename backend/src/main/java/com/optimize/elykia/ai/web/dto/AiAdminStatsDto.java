package com.optimize.elykia.ai.web.dto;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Getter
@Builder
public class AiAdminStatsDto {
    private int periodDays;
    private List<FrequentQuestionDto> frequentQuestions;
    private List<RejectedSqlDto> rejectedSql;
    private Map<String, Long> intentDistribution;
    private long averageDataLatencyMs;
    private long totalPromptTokens;
    private long totalCompletionTokens;
    private long totalTokens;
    private BigDecimal totalEstimatedCostUsd;
    private String activeProvider;
    private String activeModel;
}
