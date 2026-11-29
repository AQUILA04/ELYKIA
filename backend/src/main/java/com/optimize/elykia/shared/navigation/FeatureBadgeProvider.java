package com.optimize.elykia.shared.navigation;

import java.util.Map;

/**
 * Implemented by each business module on its own read model to provide feature badge counters
 * keyed by the frontend registry {@code badgeKey} (e.g. {@code ventes.retards}).
 */
public interface FeatureBadgeProvider {

    Map<String, Long> provideBadges(NavigationContracts.NavigationUserContext context);
}
