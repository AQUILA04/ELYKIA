package com.optimize.elykia.client.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.repository.ClientRenewalAnomalyRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.shared.navigation.AttentionPointProvider;
import com.optimize.elykia.shared.navigation.FeatureBadgeProvider;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Points d'attention et badges du module Clients : clients dormants à renouveler/archiver
 * et anomalies de renouvellement hors ligne en attente de vérification (RG-39).
 */
@Component
@RequiredArgsConstructor
public class ClientsNavigationProvider implements AttentionPointProvider, FeatureBadgeProvider {

    static final String[] ARCHIVE_PERMISSIONS = {"ROLE_CLIENT_ARCHIVE_DORMANT", "ROLE_ADMIN"};
    static final String[] SETTINGS_PERMISSIONS = {"ROLE_CLIENT_VALIDATION_SETTINGS", "ROLE_ADMIN"};

    private final ClientRepository clientRepository;
    private final ClientRenewalAnomalyRepository renewalAnomalyRepository;

    @Override
    public List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> points = new ArrayList<>();
        if (context.hasAnyAuthority(ARCHIVE_PERMISSIONS)) {
            long dormant = clientRepository.countByActivationStatusAndStateNot(
                    ClientActivationStatus.DORMANT, State.DELETED);
            if (dormant > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "clients-dormant",
                        "clients",
                        NavigationContracts.AttentionSeverity.WARN.code(),
                        "Clients dormants",
                        dormant + " fiche(s) dormante(s) à renouveler ou archiver par agence.",
                        dormant,
                        "/client/archive",
                        "Ouvrir l'archivage"
                ));
            }
        }
        if (context.hasAnyAuthority(SETTINGS_PERMISSIONS)) {
            long anomalies = renewalAnomalyRepository.count();
            if (anomalies > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "clients-renewal-anomalies",
                        "clients",
                        NavigationContracts.AttentionSeverity.WARN.code(),
                        "Anomalies de renouvellement",
                        anomalies + " renouvellement(s) hors ligne signalé(s) à vérifier.",
                        anomalies,
                        "/client/validation-settings",
                        "Consulter"
                ));
            }
        }
        return points;
    }

    @Override
    public Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> badges = new LinkedHashMap<>();
        if (context.hasAnyAuthority(ARCHIVE_PERMISSIONS)) {
            long dormant = clientRepository.countByActivationStatusAndStateNot(
                    ClientActivationStatus.DORMANT, State.DELETED);
            if (dormant > 0) {
                badges.put("clients.archive", dormant);
            }
        }
        return badges;
    }
}
