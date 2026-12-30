package com.optimize.elykia.inventory.web.dto;

import com.optimize.elykia.inventory.domain.Articles;

public record ArticleSubstituteDto(
        Long articleId,
        String code,
        String name,
        String commercialName,
        String type,
        Double sellingPrice,
        Double creditSalePrice,
        Double purchasePrice,
        int availableQuantity,
        boolean coversRequestedQuantity,
        int sortOrder
) {
    public static ArticleSubstituteDto of(Articles article, int availableQuantity, int requestedQuantity, int sortOrder) {
        return new ArticleSubstituteDto(
                article.getId(),
                article.getCode(),
                article.getName(),
                article.getCommercialName(),
                article.getType(),
                article.getSellingPrice(),
                article.getCreditSalePrice(),
                article.getPurchasePrice(),
                availableQuantity,
                availableQuantity >= Math.max(1, requestedQuantity),
                sortOrder
        );
    }

    /** Pour un client : sans le prix d'achat. */
    public ArticleSubstituteDto withoutPurchasePrice() {
        return new ArticleSubstituteDto(articleId, code, name, commercialName, type, sellingPrice,
                creditSalePrice, null, availableQuantity, coversRequestedQuantity, sortOrder);
    }
}
