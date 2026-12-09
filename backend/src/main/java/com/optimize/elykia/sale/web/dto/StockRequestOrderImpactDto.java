package com.optimize.elykia.sale.web.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * Effet de la modification d'une commande tontine sur les demandes de stock qui la citent.
 */
@Getter
@Builder
public class StockRequestOrderImpactDto {

    /** CANCEL : la demande ne contenait que cette commande, elle est annulée. */
    public static final String CANCEL = "CANCEL";
    /** REMOVE_ORDER : la demande regroupe d'autres commandes, seule celle-ci en sort. */
    public static final String REMOVE_ORDER = "REMOVE_ORDER";
    /** UNCHANGED : la demande est déjà livrée, elle reste telle quelle. */
    public static final String UNCHANGED = "UNCHANGED";

    private Long requestId;
    private String reference;
    private String status;
    private String action;

    @Getter
    @Builder
    public static class Summary {
        private List<StockRequestOrderImpactDto> requests;
        /** Phrase prête à afficher à l'utilisateur, vide quand rien n'est touché. */
        private String message;
    }
}
