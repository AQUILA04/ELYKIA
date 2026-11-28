package com.optimize.elykia.shared.navigation;

import com.optimize.common.securities.security.agency.AgencyContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Server-side restriction of a module dashboard to what the caller may see.
 * <ul>
 *   <li>An indicator whose {@code requiredPermission} the caller lacks is removed from the response
 *       (the browser never receives its value).</li>
 *   <li>When an indicator was removed, the panel and the attention points are removed too, because
 *       they repeat the same figures.</li>
 *   <li>An agency-scoped caller ({@link AgencyContext} set) only receives the quick-access table:
 *       dashboard figures are not agency-scoped yet and would expose other agencies' activity.</li>
 * </ul>
 */
public final class ModuleDashboardAccess {

    private ModuleDashboardAccess() {
    }

    public static NavigationContracts.ModuleDashboardDto restrictToCaller(
            NavigationContracts.ModuleDashboardDto dashboard,
            Authentication authentication
    ) {
        return restrictToCaller(dashboard, authentication, false);
    }

    /**
     * @param figuresScopedToCaller {@code true} when the module already computed the figures on the caller's
     *                              own scope (e.g. a commercial's portfolio): they are then kept for an
     *                              agency-scoped caller.
     */
    public static NavigationContracts.ModuleDashboardDto restrictToCaller(
            NavigationContracts.ModuleDashboardDto dashboard,
            Authentication authentication,
            boolean figuresScopedToCaller
    ) {
        Long scopedAgency = figuresScopedToCaller ? null : AgencyContext.getCurrentAgencyId();
        return restrict(dashboard, authoritiesOf(authentication), scopedAgency);
    }

    /** Same user context as the navigation aggregator (username, agency scope, authorities). */
    public static NavigationContracts.NavigationUserContext contextOf(Authentication authentication) {
        return new NavigationContracts.NavigationUserContext(
                authentication != null ? authentication.getName() : null,
                AgencyContext.getCurrentAgencyId(),
                authoritiesOf(authentication)
        );
    }

    static NavigationContracts.ModuleDashboardDto restrict(
            NavigationContracts.ModuleDashboardDto dashboard,
            Set<String> authorities,
            Long scopedAgencyId
    ) {
        if (scopedAgencyId != null) {
            return copy(dashboard, List.of(), List.of(), List.of());
        }

        List<NavigationContracts.DashboardKpiDto> kpis = dashboard.kpis() == null
                ? List.of()
                : dashboard.kpis().stream()
                        .filter(kpi -> kpi.requiredPermission() == null
                                || kpi.requiredPermission().isBlank()
                                || authorities.contains(kpi.requiredPermission()))
                        .toList();

        boolean somethingHidden = dashboard.kpis() != null && kpis.size() < dashboard.kpis().size();
        if (somethingHidden) {
            return copy(dashboard, kpis, List.of(), List.of());
        }
        return copy(dashboard, kpis, dashboard.attentionPoints(), dashboard.panelRows());
    }

    private static NavigationContracts.ModuleDashboardDto copy(
            NavigationContracts.ModuleDashboardDto source,
            List<NavigationContracts.DashboardKpiDto> kpis,
            List<NavigationContracts.AttentionPointDto> attentionPoints,
            List<NavigationContracts.DashboardPanelRowDto> panelRows
    ) {
        return new NavigationContracts.ModuleDashboardDto(
                source.moduleId(),
                source.period(),
                source.generatedAt(),
                kpis,
                attentionPoints == null ? List.of() : attentionPoints,
                source.panelTitle(),
                panelRows == null ? List.of() : panelRows,
                source.tableTitle(),
                source.tableColumns(),
                source.tableRows()
        );
    }

    private static Set<String> authoritiesOf(Authentication authentication) {
        if (authentication == null || authentication.getAuthorities() == null) {
            return Set.of();
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toUnmodifiableSet());
    }
}
