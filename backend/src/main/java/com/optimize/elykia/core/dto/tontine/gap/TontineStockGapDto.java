package com.optimize.elykia.core.dto.tontine.gap;

import java.time.LocalDate;
import java.util.List;

public record TontineStockGapDto(
        LocalDate date,
        boolean unplanned,
        String commercial,
        List<String> statuses,
        int year,
        boolean truncated,
        int totalGap,
        int totalRequestable,
        List<TontineStockGapLineDto> lines,
        List<TontineOpenRequestDto> openRequests,
        String openRequestMessage) {
}
