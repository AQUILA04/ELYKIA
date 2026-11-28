package com.optimize.elykia.shared.navigation;

import java.util.Set;

/**
 * Shared SPI contracts for cross-module navigation attention points, feature counters,
 * and module dashboard read models. Declared in {@code shared} (OPEN) so each business
 * module can implement them without introducing inter-module Spring Modulith dependencies.
 */
public final class NavigationContracts {
    private NavigationContracts() {
    }

    public enum AttentionSeverity {
        LATE("late"),
        WARN("warn"),
        INFO("info");

        private final String code;

        AttentionSeverity(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    public record AttentionPointDto(
            String id,
            String moduleId,
            String severity,
            String title,
            String detail,
            Long count,
            String route,
            String actionLabel
    ) {
    }

    public record NavigationUserContext(
            String username,
            Long agencyId,
            Set<String> authorities
    ) {
        /**
         * True for a field user restricted to one agency. Counters that are not agency-scoped
         * must not be returned to such a user.
         */
        public boolean isAgencyScoped() {
            return agencyId != null;
        }

        public boolean hasAnyAuthority(String... candidates) {
            if (authorities == null || authorities.isEmpty()) {
                return false;
            }
            for (String candidate : candidates) {
                if (authorities.contains(candidate)) {
                    return true;
                }
            }
            return false;
        }
    }

    public record DashboardKpiDto(
            String id,
            String label,
            String value,
            String subtext,
            String tone,
            String requiredPermission
    ) {
    }

    public record DashboardPanelRowDto(
            String label,
            String value,
            Integer ratio,
            String tone
    ) {
    }

    public record DashboardTableRowDto(
            String id,
            String primary,
            String secondary,
            String metric,
            String status,
            String statusTone,
            String route
    ) {
    }

    public record ModuleDashboardDto(
            String moduleId,
            String period,
            String generatedAt,
            java.util.List<DashboardKpiDto> kpis,
            java.util.List<AttentionPointDto> attentionPoints,
            String panelTitle,
            java.util.List<DashboardPanelRowDto> panelRows,
            String tableTitle,
            java.util.List<String> tableColumns,
            java.util.List<DashboardTableRowDto> tableRows
    ) {
    }
}
