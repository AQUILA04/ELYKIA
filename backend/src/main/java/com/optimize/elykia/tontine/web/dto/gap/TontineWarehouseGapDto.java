package com.optimize.elykia.tontine.web.dto.gap;

import java.time.LocalDate;
import java.util.List;

public record TontineWarehouseGapDto(
        LocalDate date,
        boolean unplanned,
        List<String> statuses,
        boolean truncated,
        int requestedQuantity,
        int requestedShortage,
        int preventiveShortage,
        List<TontineWarehouseGapLineDto> requested,
        List<TontineWarehouseGapLineDto> preventive,
        List<TontineOpenRequestDto> openRequests) {
}
