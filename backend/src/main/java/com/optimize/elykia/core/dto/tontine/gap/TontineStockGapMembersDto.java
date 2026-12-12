package com.optimize.elykia.core.dto.tontine.gap;

import java.time.LocalDate;
import java.util.List;

/** Membres dont au moins un article de la commande manque au magasin. */
public record TontineStockGapMembersDto(
        LocalDate date,
        boolean unplanned,
        int page,
        int size,
        long total,
        boolean truncated,
        List<Order> orders,
        List<Available> available) {

    public record Order(
            long deliveryId,
            String reference,
            long memberId,
            String memberName,
            String commercial,
            String status,
            LocalDate plannedDate,
            int missingArticleCount,
            List<Article> articles) {
    }

    public record Article(long articleId, String name, int orderedQuantity, int missingQuantity) {
    }

    public record Available(long articleId, String articleName, int availableQuantity) {
    }
}
