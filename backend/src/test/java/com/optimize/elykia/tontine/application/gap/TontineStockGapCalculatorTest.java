package com.optimize.elykia.tontine.application.gap;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TontineStockGapCalculatorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 28);

    @Test
    void gapKeepsPromisedStockAndNeverGoesNegative() {
        assertEquals(4, TontineStockGapCalculator.gap(10, 8, 2));
        assertEquals(0, TontineStockGapCalculator.gap(3, 10, 1));
        assertEquals(5, TontineStockGapCalculator.gap(5, -2, -1));
        assertEquals(7, TontineStockGapCalculator.gapAtLeastUnlinked(3, 7));
        assertEquals(4, TontineStockGapCalculator.gapAtLeastUnlinked(4, 1));
        assertEquals(2, TontineStockGapCalculator.requestable(6, 3, 1));
        assertEquals(0, TontineStockGapCalculator.requestable(2, 2, 1));
        assertEquals(3, TontineStockGapCalculator.uncoveredAgainstRequest(8, 5));
        assertEquals(2, TontineStockGapCalculator.warehouseShortage(5, 3));
        assertTrue(TontineStockGapCalculator.staleOpenRequest(7));
        assertFalse(TontineStockGapCalculator.staleOpenRequest(6));
        assertTrue(TontineStockGapCalculator.countsAsPending("CREATED"));
        assertTrue(TontineStockGapCalculator.countsAsValidated("VALIDATED"));
        assertFalse(TontineStockGapCalculator.countsAsPending("VALIDATED"));
    }

    @Test
    void normalizeStatusesAcceptsDefaultsAndRejectsUnknown() {
        assertEquals(TontineStockGapCalculator.DEFAULT_STATUSES, TontineStockGapCalculator.normalizeStatuses(null));
        assertEquals(TontineStockGapCalculator.DEFAULT_STATUSES, TontineStockGapCalculator.normalizeStatuses("  "));
        assertEquals(Set.of("PENDING"), TontineStockGapCalculator.normalizeStatuses("pending"));
        assertEquals(Set.of("PENDING", "VALIDATED"), TontineStockGapCalculator.normalizeStatuses("PENDING, validated"));
        assertThrows(IllegalArgumentException.class, () -> TontineStockGapCalculator.normalizeStatuses("READY"));
        assertThrows(IllegalArgumentException.class, () -> TontineStockGapCalculator.normalizeStatuses(",,"));
    }

    @Test
    void computePromisesEarlierDatesAndIgnoresOtherCommercials() {
        List<TontineStockGapCalculator.Slice> orders = List.of(
                new TontineStockGapCalculator.Slice("com.a", 1L, "Riz", "PENDING", DAY.minusDays(1), 3, false),
                new TontineStockGapCalculator.Slice("com.a", 1L, "Riz", "VALIDATED", DAY, 6, false),
                new TontineStockGapCalculator.Slice("com.a", 1L, "Riz", "PENDING", DAY, 2, true),
                new TontineStockGapCalculator.Slice("com.b", 1L, "Riz", "PENDING", DAY, 9, false),
                new TontineStockGapCalculator.Slice("com.a", 1L, "Riz", "READY", DAY, 4, false),
                new TontineStockGapCalculator.Slice(null, 1L, "Riz", "PENDING", DAY, 1, false),
                new TontineStockGapCalculator.Slice("com.a", 2L, "Huile", "PENDING", null, 5, false));
        List<TontineStockGapCalculator.Stock> stocks = List.of(
                new TontineStockGapCalculator.Stock("com.a", 1L, 5),
                new TontineStockGapCalculator.Stock("com.b", 1L, 1),
                new TontineStockGapCalculator.Stock("  ", 1L, 8));
        List<TontineStockGapCalculator.Transit> transits = List.of(
                new TontineStockGapCalculator.Transit("com.a", 1L, "CREATED", 1),
                new TontineStockGapCalculator.Transit("com.a", 1L, "VALIDATED", 2),
                new TontineStockGapCalculator.Transit("com.a", 1L, "DELIVERED", 4),
                new TontineStockGapCalculator.Transit("com.b", 1L, "CREATED", 3));

        TontineStockGapCalculator.Report report = TontineStockGapCalculator.compute(
                orders, stocks, transits, DAY, false, "com.a", Set.of("PENDING", "VALIDATED"), false);

        assertEquals(1, report.lines().size());
        TontineStockGapCalculator.Line line = report.lines().get(0);
        assertEquals("com.a", line.commercial());
        assertEquals(8, line.need());
        assertEquals(5, line.available());
        assertEquals(3, line.promisedBefore());
        assertEquals(1, line.pending());
        assertEquals(2, line.validated());
        assertEquals(6, line.gap());
        assertEquals(6, report.totalGap());
        assertFalse(report.truncated());
    }

    @Test
    void computeUnplannedAndPreventiveNeedSkipLinkedOrders() {
        List<TontineStockGapCalculator.Slice> orders = List.of(
                new TontineStockGapCalculator.Slice("com.a", 1L, "Riz", "PENDING", DAY, 4, false),
                new TontineStockGapCalculator.Slice("com.a", 1L, "Riz", "PENDING", null, 3, true),
                new TontineStockGapCalculator.Slice("com.a", 1L, "Riz", "PENDING", null, 2, false));
        TontineStockGapCalculator.Report unplanned = TontineStockGapCalculator.compute(
                orders, List.of(), List.of(), null, true, null, null, true);
        assertEquals(1, unplanned.lines().size());
        assertEquals(2, unplanned.lines().get(0).need());
        assertEquals(4, unplanned.lines().get(0).promisedBefore());
        assertEquals(2, unplanned.totalGap());
    }

    @Test
    void fromAggregatesRebuildsGapAndDropsEmptyRows() {
        TontineStockGapCalculator.Report report = TontineStockGapCalculator.fromAggregates(List.of(
                new TontineStockGapCalculator.Line(" com.a ", 1L, "Riz", 10, 4, 2, 1, 0, 0),
                new TontineStockGapCalculator.Line("com.a", 2L, null, 0, 1, 0, 0, 0, 0),
                new TontineStockGapCalculator.Line(" ", 3L, "Sel", 4, 0, 0, 0, 0, 0)));
        assertEquals(1, report.lines().size());
        assertEquals(8, report.lines().get(0).gap());
        assertEquals("Riz", report.lines().get(0).articleName());
        assertEquals(8, report.totalGap());
        assertEquals(0, TontineStockGapCalculator.fromAggregates(null).totalGap());
    }

    @Test
    void allocateAndAttributeShortageFollowOrderWithoutExceedingNeed() {
        List<TontineStockGapCalculator.Allocation> allocations = TontineStockGapCalculator.allocate(
                Map.of(1L, 5, 2L, 0),
                List.of(
                        new TontineStockGapCalculator.Contribution(10L, 100L, 1L, 3, 1000),
                        new TontineStockGapCalculator.Contribution(11L, 101L, 1L, 4, 1100),
                        new TontineStockGapCalculator.Contribution(12L, 102L, 2L, 2, 500),
                        new TontineStockGapCalculator.Contribution(13L, 103L, 1L, 0, 900)));
        assertEquals(1, allocations.size());
        assertEquals(5, allocations.get(0).quantity());
        assertEquals(2, allocations.get(0).slices().size());
        assertEquals(3, allocations.get(0).slices().get(0).quantity());
        assertEquals(2, allocations.get(0).slices().get(1).quantity());

        List<TontineStockGapCalculator.MemberShare> shares = TontineStockGapCalculator.attributeShortage(
                5, 2,
                List.of(
                        new TontineStockGapCalculator.MemberLine(1L, 1L, "L1", 1L, "A", "com.a", "PENDING", DAY, 2),
                        new TontineStockGapCalculator.MemberLine(2L, 2L, "L2", 2L, "B", "com.a", "PENDING", DAY, 4),
                        new TontineStockGapCalculator.MemberLine(3L, 3L, "L3", 3L, "C", "com.a", "PENDING", DAY, 0)));
        assertEquals(1, shares.size());
        assertEquals(3, shares.get(0).uncovered());
        assertTrue(TontineStockGapCalculator.attributeShortage(1, 0, null).isEmpty());
    }

    @Test
    void warehouseAndUnplannedOrdersKeepMembersStillShort() {
        List<TontineStockGapCalculator.OrderArticleLine> lines = List.of(
                line(1L, 11L, 1L, "Riz", 4),
                line(1L, 12L, 2L, "Huile", 2),
                line(2L, 21L, 1L, "Riz", 3),
                line(3L, 31L, 1L, "Riz", 0));
        List<TontineStockGapCalculator.ShortOrder> shorts = TontineStockGapCalculator.warehouseShortOrders(
                Map.of(1L, 5, 2L, 0), lines);
        assertEquals(2, shorts.size());
        assertEquals(1L, shorts.get(0).deliveryId());
        assertEquals(1, shorts.get(0).missingArticleCount());
        assertEquals(2L, shorts.get(1).deliveryId());
        assertEquals(2, shorts.get(1).articles().get(0).missing());

        List<TontineStockGapCalculator.ShortOrder> unplanned = TontineStockGapCalculator.unplannedOrders(
                shorts, lines, Set.of(1L));
        assertEquals(2, unplanned.size());
        assertEquals(1, unplanned.get(0).missingArticleCount());
        assertEquals(1, unplanned.get(1).missingArticleCount());
    }

    @Test
    void computeTruncatesOversizedReports() {
        List<TontineStockGapCalculator.Slice> orders = new ArrayList<>();
        for (int i = 0; i < TontineStockGapCalculator.MAX_ROWS + 2; i++) {
            orders.add(new TontineStockGapCalculator.Slice("com.a", i + 1L, "A" + i, "PENDING", DAY, 1, false));
        }
        TontineStockGapCalculator.Report report = TontineStockGapCalculator.compute(
                orders, List.of(), List.of(), DAY, false, null, Set.of("PENDING"), false);
        assertTrue(report.truncated());
        assertEquals(TontineStockGapCalculator.MAX_ROWS, report.lines().size());
        assertEquals(TontineStockGapCalculator.MAX_ROWS, report.totalGap());
    }

    private static TontineStockGapCalculator.OrderArticleLine line(
            long deliveryId, long itemId, long articleId, String name, int qty) {
        return new TontineStockGapCalculator.OrderArticleLine(
                deliveryId, itemId, articleId, name, "LIV-" + deliveryId, deliveryId,
                "Membre " + deliveryId, "com.a", "PENDING", DAY, qty);
    }
}
