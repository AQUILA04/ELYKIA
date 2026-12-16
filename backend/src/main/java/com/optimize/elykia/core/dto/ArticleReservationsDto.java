package com.optimize.elykia.core.dto;

import java.util.List;

public record ArticleReservationsDto(
        long articleId,
        int reservedTotal,
        List<ArticleReservationLineDto> lines) {
}
