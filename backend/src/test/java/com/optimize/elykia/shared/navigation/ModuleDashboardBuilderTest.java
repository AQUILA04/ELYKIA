package com.optimize.elykia.shared.navigation;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModuleDashboardBuilderTest {

    @Test
    void periodStartsOnTodayMondayOrFirstOfMonth() {
        LocalDate thursday = LocalDate.of(2026, 11, 26);

        assertEquals(thursday, DashboardPeriod.DAY.startDate(thursday));
        assertEquals(LocalDate.of(2026, 11, 23), DashboardPeriod.WEEK.startDate(thursday));
        assertEquals(LocalDate.of(2026, 11, 1), DashboardPeriod.MONTH.startDate(thursday));
        assertEquals(DashboardPeriod.MONTH, DashboardPeriod.parse("n'importe quoi"));
        assertEquals(DashboardPeriod.WEEK, DashboardPeriod.parse(" week "));
    }

    @Test
    void formatsAmountsCountsAndRatios() {
        assertEquals("48 600 000 F", ModuleDashboardBuilder.amount(48_600_000d));
        assertEquals("0 F", ModuleDashboardBuilder.amount(null));
        assertEquals("1 250", ModuleDashboardBuilder.count(1250));
        assertEquals(25, ModuleDashboardBuilder.ratio(1, 4));
        assertEquals(0, ModuleDashboardBuilder.ratio(3, 0));
    }

    @Test
    void addsAttentionPointOnlyWhenThereIsSomethingToDo() {
        var dto = ModuleDashboardBuilder.forModule("stock", DashboardPeriod.DAY)
                .kpi("out", "Ruptures", "0", null, "ok", null)
                .attentionIfAny("out", NavigationContracts.AttentionSeverity.LATE, "Ruptures", "", 0, "/x", "Voir")
                .attentionIfAny("low", NavigationContracts.AttentionSeverity.WARN, "Sous le seuil", "", 2, "/y", "Voir")
                .build();

        assertEquals("DAY", dto.period());
        assertEquals("stock.out", dto.kpis().get(0).id());
        assertEquals(1, dto.attentionPoints().size());
        assertEquals("stock-low", dto.attentionPoints().get(0).id());
        assertTrue(dto.tableRows().isEmpty());
    }
}
