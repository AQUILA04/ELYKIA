package com.optimize.elykia.core.service.tontine.board;

import com.optimize.common.entities.exception.CustomValidationException;

import java.util.Locale;

/** Catégories d'information du board téléchargeables en PDF. */
public enum TontineDeliveryBoardPdfSection {
    SUMMARY("Synthèse des livraisons", "synthese", null),
    COMMERCIALS("Avancement par commercial", "par-commercial", null),
    REQUESTS("Demandes de sortie de la phase", "demandes-de-sortie", null),
    ARTICLES("Marchandises sorties et remises", "marchandises", null),
    REMAINING("Membres restant à livrer", "restants", "REMAINING"),
    NO_ORDER("Membres sans commande", "sans-commande", "NO_ORDER"),
    ORDERED("Commandes sans demande de sortie", "commandes-sans-demande", "ORDERED"),
    REQUESTED("Stock demandé, pas encore sorti", "stock-demande", "REQUESTED"),
    WITH_COMMERCIAL("Marchandise chez le commercial", "chez-le-commercial", "WITH_COMMERCIAL"),
    DELIVERED("Membres livrés", "livres", "DELIVERED"),
    DIRECT("Livraisons directes", "livraisons-directes", "DIRECT");

    private final String title;
    private final String fileSlug;
    private final String memberStage;

    TontineDeliveryBoardPdfSection(String title, String fileSlug, String memberStage) {
        this.title = title;
        this.fileSlug = fileSlug;
        this.memberStage = memberStage;
    }

    public String title() {
        return title;
    }

    public String fileSlug() {
        return fileSlug;
    }

    /** Filtre d'étape de la liste de membres, null pour les sections chiffrées. */
    public String memberStage() {
        return memberStage;
    }

    public boolean isMemberList() {
        return memberStage != null;
    }

    public static TontineDeliveryBoardPdfSection parse(String value) {
        if (value == null || value.isBlank()) {
            throw new CustomValidationException("Choisissez la catégorie à télécharger.");
        }
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new CustomValidationException("Catégorie de téléchargement inconnue : " + value);
        }
    }
}
