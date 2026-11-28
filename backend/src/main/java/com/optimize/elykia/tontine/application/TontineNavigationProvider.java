package com.optimize.elykia.tontine.application;

import com.optimize.elykia.shared.navigation.AttentionPointProvider;
import com.optimize.elykia.shared.navigation.FeatureBadgeProvider;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryConflictRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class TontineNavigationProvider implements AttentionPointProvider, FeatureBadgeProvider {

    private final TontineDeliveryConflictRepository conflictRepository;

    @Override
    public List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> points = new ArrayList<>();
        if (!context.isAgencyScoped() && context.hasAnyAuthority("ROLE_ADMIN", "ROLE_DEL_TONTINE")) {
            long conflicts = conflictRepository.count();
            if (conflicts > 0) {
                points.add(new NavigationContracts.AttentionPointDto(
                        "tontine-conflicts",
                        "tontine",
                        NavigationContracts.AttentionSeverity.LATE.code(),
                        "Doublons de commandes tontine",
                        conflicts + " conflit(s) multi-appareils journalisé(s).",
                        conflicts,
                        "/tontine/doublons",
                        "Vérifier"
                ));
            }
        }
        return points;
    }

    @Override
    public Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> badges = new LinkedHashMap<>();
        if (!context.isAgencyScoped() && context.hasAnyAuthority("ROLE_ADMIN", "ROLE_DEL_TONTINE")) {
            long conflicts = conflictRepository.count();
            if (conflicts > 0) {
                badges.put("tontine.doublons", conflicts);
            }
        }
        return badges;
    }
}
