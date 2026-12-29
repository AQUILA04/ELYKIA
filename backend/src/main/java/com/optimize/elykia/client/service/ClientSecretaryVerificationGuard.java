package com.optimize.elykia.client.service;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.SecretaryVerificationStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Garde métier de vérification secrétaire des nouveaux clients.
 * <ul>
 *     <li>{@link #PARAM_VERIFICATION_REQUIRED} (défaut {@code false}) : active le workflow de vérification.</li>
 *     <li>{@link #PARAM_ORDER_ALLOWED_BEFORE} (défaut {@code true}) : si {@code false}, interdit même la saisie
 *     de commande avant vérification (lu uniquement quand {@link #PARAM_VERIFICATION_REQUIRED} est actif).</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class ClientSecretaryVerificationGuard {

    public static final String PARAM_VERIFICATION_REQUIRED = "CLIENT_SECRETARY_VERIFICATION_REQUIRED";
    public static final String PARAM_ORDER_ALLOWED_BEFORE = "CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION";

    private final ParameterService parameterService;

    public boolean isVerificationRequired() {
        return parameterService != null && parameterService.isEnabled(PARAM_VERIFICATION_REQUIRED);
    }

    /**
     * Retourne {@code true} si la saisie de commande avant vérification est autorisée.
     * Défaut {@code true} lorsque la clé est absente ou non configurée à {@code false}.
     */
    public boolean isOrderAllowedBeforeVerification() {
        if (parameterService == null) {
            return true;
        }
        String raw = parameterService.getValue(PARAM_ORDER_ALLOWED_BEFORE);
        if (raw == null || raw.isBlank()) {
            return true;
        }
        return !"false".equalsIgnoreCase(raw.trim());
    }

    public SecretaryVerificationStatus initialStatusForNewClient() {
        return isVerificationRequired()
                ? SecretaryVerificationStatus.PENDING
                : SecretaryVerificationStatus.NOT_REQUIRED;
    }

    /**
     * Vérifie si une commande peut être créée pour ce client.
     * Un dossier rejeté est toujours bloqué tant qu'il n'a pas été revu.
     * Le paramètre {@link #PARAM_ORDER_ALLOWED_BEFORE} ne règle que les dossiers encore en attente.
     */
    public void assertCanCreateOrder(Client client) {
        if (client == null || !isVerificationRequired()) {
            return;
        }
        if (client.isSecretaryVerificationRejected()) {
            throw new CustomValidationException(buildBlockingMessage(client, "saisir une commande"));
        }
        if (isOrderAllowedBeforeVerification()) {
            return;
        }
        if (client.isSecretaryVerificationPending()) {
            throw new CustomValidationException(buildBlockingMessage(client, "saisir une commande"));
        }
    }

    /**
     * Vérifie si une commande peut être acceptée, passée à prête ou vendue (ou une vente crédit directe effectuée).
     * Bloque dès que la vérification est active et que le client est {@code PENDING} ou {@code REJECTED}.
     */
    public void assertCanValidateOrSell(Client client) {
        if (client == null || !isVerificationRequired()) {
            return;
        }
        if (client.isSecretaryVerificationBlocking()) {
            throw new CustomValidationException(buildBlockingMessage(client, "valider la commande ou effectuer la vente"));
        }
    }

    private static String buildBlockingMessage(Client client, String action) {
        if (client.isSecretaryVerificationRejected()) {
            String note = client.getSecretaryVerificationNote();
            String suffix = (note != null && !note.isBlank()) ? " Motif : " + note.trim() + "." : "";
            return "La vérification du client a été rejetée : impossible de " + action
                    + ". Renvoyez le dossier à la vérification du secrétariat." + suffix;
        }
        return "Ce client n'est pas encore vérifié par le secrétariat : impossible de " + action
                + ". Renvoyez le client à la vérification avant de poursuivre.";
    }
}
