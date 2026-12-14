package com.optimize.elykia.client.enumeration;

/**
 * Statut d'activation / cycle de vie du dossier client (Validation clients 2027).
 * <ul>
 *   <li>{@link #PENDING} : auto-inscription espace client en attente de validation agence.</li>
 *   <li>{@link #ACTIVE} : client actif du cycle en cours (nouveau ou renouvelé).</li>
 *   <li>{@link #DORMANT} : ancien client des cycles précédents, pas encore renouvelé (opérations en cours maintenues).</li>
 *   <li>{@link #ARCHIVED} : client dormant archivé sans opération en cours (historique conservé).</li>
 *   <li>{@link #REJECTED} : auto-inscription espace client refusée.</li>
 * </ul>
 */
public enum ClientActivationStatus {
    PENDING,
    ACTIVE,
    DORMANT,
    ARCHIVED,
    REJECTED
}
