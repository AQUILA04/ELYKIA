package com.optimize.elykia.inventory.application.document;

import java.util.List;

/**
 * Modèle neutre d'un document du stock magasin (bon de commande, bon de transfert, bon d'ajustement,
 * feuille de comptage, rapport d'inventaire, rapport de clôture). Un seul gabarit PDF
 * ({@code templates/stock-document.html}) et un seul rendu Excel consomment ce modèle : chaque
 * document ne fait que le remplir.
 *
 * @param fileBaseName nom de fichier sans extension (ex. {@code BC-2026-00042})
 * @param title        titre affiché (ex. « Bon de commande fournisseur »)
 * @param reference    numéro du document
 * @param statusLabel  statut en clair
 * @param cards        cartes d'information (au plus 3 par ligne)
 * @param sections     tableaux du document
 * @param totals       lignes de totaux (libellé, valeur)
 * @param grandTotal   total principal en bandeau marine, ou {@code null}
 * @param notes        commentaire ou motif, ou {@code null}
 * @param signatures   libellés des cadres de signature
 * @param generatedAt  date d'édition en clair
 */
public record StockDocument(
        String fileBaseName,
        String title,
        String reference,
        String statusLabel,
        List<Card> cards,
        List<Section> sections,
        List<Total> totals,
        Total grandTotal,
        String notes,
        List<String> signatures,
        String generatedAt) {

    public record Card(String label, String strong, List<String> lines) {
    }

    /**
     * @param emptyMessage texte affiché si {@code rows} est vide
     */
    public record Section(String title, List<Column> columns, List<List<String>> rows, String emptyMessage) {
    }

    /**
     * @param numeric aligne à droite (quantités, montants)
     * @param blank   colonne à remplir à la main (feuille de comptage)
     */
    public record Column(String label, boolean numeric, boolean blank) {
        public static Column text(String label) {
            return new Column(label, false, false);
        }

        public static Column number(String label) {
            return new Column(label, true, false);
        }

        public static Column handwritten(String label) {
            return new Column(label, true, true);
        }
    }

    public record Total(String label, String value) {
    }
}
