package com.optimize.elykia.tontine.web.dto.gap;

import java.time.LocalDate;

public record TontineOpenRequestDto(
        long id,
        String reference,
        String status,
        LocalDate requestDate,
        int ageDays,
        boolean stale) {
}
