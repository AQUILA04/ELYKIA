package com.optimize.elykia.bootstrap.navigation;

import com.optimize.elykia.shared.cache.CacheNames;
import com.optimize.elykia.shared.navigation.AttentionPointProvider;
import com.optimize.elykia.shared.navigation.FeatureBadgeProvider;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregates attention points and feature badge counters from all business modules
 * implementing {@link AttentionPointProvider} and {@link FeatureBadgeProvider}.
 * Cached per user and agency to keep navigation requests fast.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NavigationAggregatorService {

    private static final Map<String, Integer> SEVERITY_RANK = Map.of(
            "late", 0,
            "warn", 1,
            "info", 2
    );

    private final List<AttentionPointProvider> attentionProviders;
    private final List<FeatureBadgeProvider> badgeProviders;

    @Cacheable(
            value = CacheNames.NAVIGATION_ATTENTION,
            key = "(#context.username() ?: 'anon') + ':' + (#context.agencyId() ?: 'all')"
    )
    public List<NavigationContracts.AttentionPointDto> getAttentionPoints(
            NavigationContracts.NavigationUserContext context
    ) {
        List<NavigationContracts.AttentionPointDto> collected = new ArrayList<>();
        for (AttentionPointProvider provider : attentionProviders) {
            try {
                List<NavigationContracts.AttentionPointDto> items = provider.provideAttentionPoints(context);
                if (items != null) {
                    collected.addAll(items);
                }
            } catch (Exception ex) {
                log.warn("AttentionPointProvider {} failed: {}", provider.getClass().getSimpleName(), ex.getMessage());
            }
        }
        collected.sort(Comparator.comparingInt(item -> SEVERITY_RANK.getOrDefault(item.severity(), 99)));
        return List.copyOf(collected);
    }

    @Cacheable(
            value = CacheNames.NAVIGATION_BADGES,
            key = "(#context.username() ?: 'anon') + ':' + (#context.agencyId() ?: 'all')"
    )
    public Map<String, Long> getBadges(NavigationContracts.NavigationUserContext context) {
        Map<String, Long> merged = new LinkedHashMap<>();
        for (FeatureBadgeProvider provider : badgeProviders) {
            try {
                Map<String, Long> entries = provider.provideBadges(context);
                if (entries != null) {
                    entries.forEach((key, count) -> {
                        if (key != null && count != null && count > 0) {
                            merged.merge(key, count, Long::sum);
                        }
                    });
                }
            } catch (Exception ex) {
                log.warn("FeatureBadgeProvider {} failed: {}", provider.getClass().getSimpleName(), ex.getMessage());
            }
        }
        return Map.copyOf(merged);
    }
}
