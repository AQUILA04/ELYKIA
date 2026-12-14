package com.optimize.elykia.client.service;

import com.optimize.elykia.client.entity.ClientRolloverRun;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientType;

import java.time.LocalDateTime;

/**
 * Classe une création selon la date de saisie terrain (RG-13, RG-14).
 * Tant qu'aucune bascule n'a tourné, la fiche reste active : la bascule la passera en dormant.
 * Après la bascule, une saisie antérieure à la coupure (synchro du 30/12 le 02/01) naît dormante.
 */
public final class ClientCycleClassifier {

    private ClientCycleClassifier() {
    }

    public static ClientActivationStatus forNewClient(
            LocalDateTime capturedAt, ClientType type, ClientRolloverRun latestRun) {
        if (latestRun == null) {
            return ClientActivationStatus.ACTIVE;
        }
        if (latestRun.isExcludePromoters() && ClientType.PROMOTER.equals(type)) {
            return ClientActivationStatus.ACTIVE;
        }
        if (capturedAt != null && capturedAt.isBefore(latestRun.getCutoffDate().atStartOfDay())) {
            return ClientActivationStatus.DORMANT;
        }
        return ClientActivationStatus.ACTIVE;
    }
}
