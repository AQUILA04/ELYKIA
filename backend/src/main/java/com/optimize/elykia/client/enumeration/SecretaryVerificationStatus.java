package com.optimize.elykia.client.enumeration;

/**
 * Statut de vérification par le secrétariat (ou gestionnaire / admin en appui)
 * pour les nouveaux clients créés lorsque {@code CLIENT_SECRETARY_VERIFICATION_REQUIRED} est actif.
 */
public enum SecretaryVerificationStatus {
    /** Client historique ou créé alors que la vérification était désactivée. */
    NOT_REQUIRED,
    /** Nouveau client en attente de vérification. */
    PENDING,
    /** Client vérifié : validation de commande et vente autorisées. */
    VERIFIED,
    /** Client rejeté avec motif : validation de commande et vente bloquées. */
    REJECTED
}
