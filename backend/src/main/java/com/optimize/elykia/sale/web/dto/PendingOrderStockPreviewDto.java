package com.optimize.elykia.sale.web.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class PendingOrderStockPreviewDto {
    private int orderCount;
    private List<Group> groups;

    @Data
    @Builder
    public static class Group {
        private String collector;
        private List<Long> orderIds;
        private List<ArticleLine> articles;
    }

    @Data
    @Builder
    public static class ArticleLine {
        private String name;
        /** Quantité en unités, pour la sortie magasin. */
        private int quantity;
        /** UNIT, WHOLESALE, HALF_WHOLESALE ou CUSTOM. Plusieurs lignes possibles pour le même article. */
        private String salePackMode;
        private String packLabel;
        private Integer packCount;
        private Integer unitsPerPack;
        private Double packPrice;
        private Double lineAmount;
    }
}
