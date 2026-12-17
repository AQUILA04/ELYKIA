package com.optimize.elykia.inventory.web.dto;

import java.util.List;

public record ArticleReservationsDto(
        long articleId,
        int reservedTotal,
        List<ArticleReservationLineDto> lines) {
}
