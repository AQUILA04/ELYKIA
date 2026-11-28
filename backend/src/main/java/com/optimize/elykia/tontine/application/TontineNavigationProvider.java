package com.optimize.elykia.tontine.application;

import com.optimize.elykia.shared.navigation.AttentionPointProvider;
import com.optimize.elykia.shared.navigation.DashboardPeriod;
import com.optimize.elykia.shared.navigation.FeatureBadgeProvider;
import com.optimize.elykia.shared.navigation.ModuleDashboardBuilder;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import com.optimize.elykia.tontine.domain.TontineDeliveryConflictOutcome;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryConflictRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Doublons de livraison tontine du mois en cours. Le journal des doublons ne porte pas d'agence :
 * rien n'est renvoyé à un utilisateur limité à une agence.
 */
@Component
@RequiredArgsConstructor
public class TontineNavigationProvider implements AttentionPointProvider, FeatureBadgeProvider {

    private static final String[] CONFLICT_PERMISSIONS = {"ROLE_ADMIN", "ROLE_DEL_TONTINE"};

    private final TontineDeliveryConflictRepository conflictRepository;

    @Override
    public List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> points = new ArrayList<>();
        if (!canSeeConflicts(context)) {
            return points;
        }
        long rejected = conflictRepository.countByOutcomeAndFirstSeenAtGreaterThanEqual(
                TontineDeliveryConflictOutcome.REJECTED, monthStart());
        if (rejected > 0) {
            points.add(new NavigationContracts.AttentionPointDto(
                    "tontine-conflicts", "tontine", NavigationContracts.AttentionSeverity.LATE.code(),
                    "Livraisons tontine rejetées en doublon",
                    rejected + " livraison(s) rejetée(s) ce mois-ci, à vérifier avec les commerciaux.",
                    rejected, "/tontine/doublons", "Examiner"));
        }
        return points;
    }

    @Override
    public Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> badges = new LinkedHashMap<>();
        if (canSeeConflicts(context)) {
            long conflicts = conflictRepository.countByFirstSeenAtGreaterThanEqual(monthStart());
            if (conflicts > 0) {
                badges.put("tontine.doublons", conflicts);
            }
        }
        return badges;
    }

    private static boolean canSeeConflicts(NavigationContracts.NavigationUserContext context) {
        return !context.isAgencyScoped() && context.hasAnyAuthority(CONFLICT_PERMISSIONS);
    }

    private static LocalDateTime monthStart() {
        return DashboardPeriod.MONTH.startDateTime(ModuleDashboardBuilder.today());
    }
}
