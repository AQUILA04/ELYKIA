package com.optimize.elykia.tontine.web.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TontineDeliveryItemDto {
    
    private Long id;
    private Long articleId;
    private String articleName;
    private String articleCode;
    private Integer quantity;
    private Double unitPrice;
    private Double totalPrice;
    /** Conditionnement vendu (UNIT, WHOLESALE…) : sert à reprendre la ligne en modification. */
    private String salePackMode;
    private String packLabel;
    private Integer packCount;
    private Integer unitsPerPack;
    private Double packPrice;
    private Long substitutedFromArticleId;
}
