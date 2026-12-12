package com.optimize.elykia.core.dto.tontine.gap;

import java.time.LocalDate;
import java.util.List;

public record TontineWarehouseGapDto(
        LocalDate date,
        boolean unplanned,
        List<String> statuses,
        boolean truncated,
        List<TontineWarehouseGapLineDto> requested,
        List<TontineWarehouseGapLineDto> preventive) {
}
