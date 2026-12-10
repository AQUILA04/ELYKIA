package com.optimize.elykia.core.dto.tontine.board;

import java.util.List;

/** Modèle générique d'un PDF du board : cartes d'en-tête, barre de total et blocs de tableaux. */
public record TontineDeliveryBoardPdfDto(
        String title,
        String pill,
        List<Card> cards,
        String totalLabel,
        String totalValue,
        List<Block> blocks) {

    public record Card(String label, String value) {
    }

    /** Alignement : l (gauche), r (droite), c (centre). Largeur en pourcentage. */
    public record Column(String label, String align, int widthPercent) {
    }

    public record Block(String title,
                        String hint,
                        List<Column> columns,
                        List<List<String>> rows,
                        List<String> footer,
                        String emptyMessage) {
    }
}
