package com.optimize.elykia.sale.web.dto;

import java.util.List;

/**
 * Vente au comptoir.
 * La remise se saisit par ligne ou au ticket ({@code discountAmount}, répartie au prorata des lignes) ;
 * elle exige la permission de remise caisse et un motif.
 */
public record PosCashSaleRequest(
        Long clientId,
        String counterCustomerName,
        String counterCustomerPhone,
        Double discountAmount,
        String discountReason,
        List<Line> lines,
        List<Payment> payments) {

    /**
     * Ligne du panier. {@code packMode} : UNIT (défaut), WHOLESALE, HALF_WHOLESALE ou CUSTOM (prix magasin et prix gros).
     */
    public record Line(Long articleId, Integer quantity, String packMode, Integer packCount, Integer unitsPerPack,
                       Double discountAmount, Long substitutedFromArticleId) {
        public Line(Long articleId, Integer quantity) {
            this(articleId, quantity, null, null, null, null, null);
        }
    }

    /** {@code mode} : CASH, FLOOZ ou MIXX_BY_YAS ; la référence de transaction est obligatoire hors espèces. */
    public record Payment(String mode, Double amount, String externalReference) {
    }
}
