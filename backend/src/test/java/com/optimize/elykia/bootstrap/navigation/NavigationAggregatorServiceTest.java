package com.optimize.elykia.bootstrap.navigation;

import com.optimize.elykia.shared.navigation.AttentionPointProvider;
import com.optimize.elykia.shared.navigation.FeatureBadgeProvider;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class NavigationAggregatorServiceTest {

    @Test
    void aggregatesSortsAndIsolatesFailingProviders() {
        AttentionPointProvider infoProvider = ctx -> List.of(
                new NavigationContracts.AttentionPointDto("i1", "admin", "info", "Info", "detail", 1L, "/parameters", "Voir")
        );
        AttentionPointProvider lateProvider = ctx -> List.of(
                new NavigationContracts.AttentionPointDto("l1", "ventes", "late", "Retards", "detail", 5L, "/credit/late", "Voir")
        );
        AttentionPointProvider failingProvider = ctx -> {
            throw new IllegalStateException("Simulated module failure");
        };

        FeatureBadgeProvider badgesA = ctx -> Map.of("ventes.retards", 5L, "zero.key", 0L);
        FeatureBadgeProvider badgesB = ctx -> Map.of("stock.demandes", 3L);

        NavigationAggregatorService service = new NavigationAggregatorService(
                List.of(infoProvider, failingProvider, lateProvider),
                List.of(badgesA, badgesB)
        );

        NavigationContracts.NavigationUserContext ctx = new NavigationContracts.NavigationUserContext(
                "gest.user", 1L, Set.of("ROLE_CONSULT_CREDIT")
        );

        List<NavigationContracts.AttentionPointDto> points = service.getAttentionPoints(ctx);
        assertEquals(2, points.size());
        assertEquals("l1", points.get(0).id());
        assertEquals("i1", points.get(1).id());

        Map<String, Long> badges = service.getBadges(ctx);
        assertEquals(5L, badges.get("ventes.retards"));
        assertEquals(3L, badges.get("stock.demandes"));
        assertFalse(badges.containsKey("zero.key"));
    }
}
