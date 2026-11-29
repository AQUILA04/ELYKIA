package com.optimize.elykia.shared.navigation;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleDashboardAccessTest {

    private static NavigationContracts.ModuleDashboardDto sample() {
        return new NavigationContracts.ModuleDashboardDto(
                "ventes",
                "MONTH",
                "2026-11-29T10:00:00Z",
                List.of(
                        new NavigationContracts.DashboardKpiDto("credits", "Crédits", "12", null, "primary", "ROLE_CONSULT_CREDIT"),
                        new NavigationContracts.DashboardKpiDto("orders", "Commandes", "3", null, "late", "ROLE_CONSULT_ORDER")
                ),
                List.of(new NavigationContracts.AttentionPointDto("a", "ventes", "warn", "Commandes", "3", 3L, "/orders", "Ouvrir")),
                "Répartition",
                List.of(new NavigationContracts.DashboardPanelRowDto("Commandes", "3", 30, "warn")),
                "Accès rapides",
                List.of("Fonctionnalité"),
                List.of(new NavigationContracts.DashboardTableRowDto("late", "Retards", "", "", "", "late", "/credit/late"))
        );
    }

    @Test
    void keepsEverythingWhenCallerHoldsEveryPermission() {
        var result = ModuleDashboardAccess.restrict(sample(), Set.of("ROLE_CONSULT_CREDIT", "ROLE_CONSULT_ORDER"), null);

        assertEquals(2, result.kpis().size());
        assertEquals(1, result.attentionPoints().size());
        assertEquals(1, result.panelRows().size());
    }

    @Test
    void removesForbiddenIndicatorsAndTheFiguresThatRepeatThem() {
        var result = ModuleDashboardAccess.restrict(sample(), Set.of("ROLE_CONSULT_CREDIT"), null);

        assertEquals(List.of("credits"), result.kpis().stream().map(NavigationContracts.DashboardKpiDto::id).toList());
        assertTrue(result.attentionPoints().isEmpty());
        assertTrue(result.panelRows().isEmpty());
        assertEquals(1, result.tableRows().size());
    }

    @Test
    void agencyScopedCallerOnlyGetsQuickAccessTable() {
        var result = ModuleDashboardAccess.restrict(sample(), Set.of("ROLE_CONSULT_CREDIT", "ROLE_CONSULT_ORDER"), 7L);

        assertTrue(result.kpis().isEmpty());
        assertTrue(result.attentionPoints().isEmpty());
        assertTrue(result.panelRows().isEmpty());
        assertEquals(1, result.tableRows().size());
    }

    @Test
    void everyModuleDashboardEndpointIsProtected() throws Exception {
        List<String> controllers = List.of(
                "com.optimize.elykia.sale.web.VentesModuleDashboardController",
                "com.optimize.elykia.tontine.web.TontineModuleDashboardController",
                "com.optimize.elykia.client.controller.ClientsModuleDashboardController",
                "com.optimize.elykia.inventory.web.StockModuleDashboardController",
                "com.optimize.elykia.finance.web.FinanceModuleDashboardController",
                "com.optimize.elykia.organization.web.EquipeModuleDashboardController",
                "com.optimize.elykia.reporting.web.PilotageModuleDashboardController",
                "com.optimize.elykia.company.web.AdminModuleDashboardController"
        );
        for (String name : controllers) {
            Method endpoint = Arrays.stream(Class.forName(name).getDeclaredMethods())
                    .filter(m -> m.isAnnotationPresent(GetMapping.class))
                    .findFirst()
                    .orElseThrow();
            PreAuthorize guard = endpoint.getAnnotation(PreAuthorize.class);
            assertNotNull(guard, name + " doit porter @PreAuthorize");
            assertTrue(guard.value().startsWith("hasAnyAuthority("), name);
        }
    }
}
