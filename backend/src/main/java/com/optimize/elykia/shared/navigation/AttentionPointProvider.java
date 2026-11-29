package com.optimize.elykia.shared.navigation;

import java.util.List;

/**
 * Implemented by each business module on its own read model to surface urgent attention points
 * for the logged-in user (respecting agency and portfolio scope).
 */
public interface AttentionPointProvider {

    List<NavigationContracts.AttentionPointDto> provideAttentionPoints(
            NavigationContracts.NavigationUserContext context
    );
}
