package com.optimize.elykia.core.dto.tontine.gap;

import java.time.LocalDate;

public record TontineOpenRequestDto(
        long id,
        String reference,
        String status,
        LocalDate requestDate,
        int ageDays,
        boolean stale) {
}
