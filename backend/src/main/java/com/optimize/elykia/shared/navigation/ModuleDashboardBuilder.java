package com.optimize.elykia.shared.navigation;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Assemble un {@link NavigationContracts.ModuleDashboardDto} sans répéter le constructeur à 10 arguments
 * dans chaque module. Les montants sont formatés « 48 600 000 F » et les nombres « 1 250 ».
 */
public final class ModuleDashboardBuilder {

    private final String moduleId;
    private final DashboardPeriod period;
    private final List<NavigationContracts.DashboardKpiDto> kpis = new ArrayList<>();
    private final List<NavigationContracts.AttentionPointDto> attentionPoints = new ArrayList<>();
    private final List<NavigationContracts.DashboardPanelRowDto> panelRows = new ArrayList<>();
    private final List<NavigationContracts.DashboardTableRowDto> tableRows = new ArrayList<>();
    private String panelTitle;
    private String tableTitle;
    private List<String> tableColumns = List.of("Fonctionnalité", "Description");

    private ModuleDashboardBuilder(String moduleId, DashboardPeriod period) {
        this.moduleId = moduleId;
        this.period = period;
    }

    public static ModuleDashboardBuilder forModule(String moduleId, DashboardPeriod period) {
        return new ModuleDashboardBuilder(moduleId, period);
    }

    public static LocalDate today() {
        return LocalDate.now(Clock.systemDefaultZone());
    }

    public ModuleDashboardBuilder kpi(String id, String label, String value, String subtext, String tone, String permission) {
        kpis.add(new NavigationContracts.DashboardKpiDto(moduleId + "." + id, label, value, subtext, tone, permission));
        return this;
    }

    /** Ajoute un point d'attention seulement si {@code count > 0}. */
    public ModuleDashboardBuilder attentionIfAny(String id, NavigationContracts.AttentionSeverity severity, String title,
                                                 String detail, long count, String route, String actionLabel) {
        if (count > 0) {
            attentionPoints.add(new NavigationContracts.AttentionPointDto(
                    moduleId + "-" + id, moduleId, severity.code(), title, detail, count, route, actionLabel));
        }
        return this;
    }

    public ModuleDashboardBuilder panel(String title) {
        this.panelTitle = title;
        return this;
    }

    /** Ligne du panneau ; la barre vaut {@code part / total} en pourcentage. */
    public ModuleDashboardBuilder panelRow(String label, long part, long total, String tone) {
        panelRows.add(new NavigationContracts.DashboardPanelRowDto(label, count(part), ratio(part, total), tone));
        return this;
    }

    public ModuleDashboardBuilder panelRow(String label, String value, int ratio, String tone) {
        panelRows.add(new NavigationContracts.DashboardPanelRowDto(label, value, Math.max(0, Math.min(100, ratio)), tone));
        return this;
    }

    public ModuleDashboardBuilder table(String title, String... columns) {
        this.tableTitle = title;
        if (columns.length > 0) {
            this.tableColumns = List.of(columns);
        }
        return this;
    }

    public ModuleDashboardBuilder link(String id, String label, String description, String route) {
        tableRows.add(new NavigationContracts.DashboardTableRowDto(id, label, null, description, null, null, route));
        return this;
    }

    public NavigationContracts.ModuleDashboardDto build() {
        return new NavigationContracts.ModuleDashboardDto(
                moduleId,
                period.name(),
                Instant.now().toString(),
                List.copyOf(kpis),
                List.copyOf(attentionPoints),
                panelTitle,
                List.copyOf(panelRows),
                tableTitle,
                tableColumns,
                List.copyOf(tableRows)
        );
    }

    public static String amount(Double value) {
        return formatter().format(value == null ? 0d : value) + " F";
    }

    public static String count(long value) {
        return formatter().format(value);
    }

    public static int ratio(long part, long total) {
        if (total <= 0 || part <= 0) {
            return 0;
        }
        return (int) Math.min(100, Math.round(part * 100.0 / total));
    }

    private static DecimalFormat formatter() {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        return new DecimalFormat("#,##0", symbols);
    }
}
