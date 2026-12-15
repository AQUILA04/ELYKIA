package com.optimize.elykia.core.service.tontine.gap;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TontineStockGapCalculatorTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 14);
    private static final LocalDate BEFORE = LocalDate.of(2026, 12, 13);

    @Test
    void exampleTenMinusOneMinusTwoIsSeven() {
        assertEquals(7, TontineStockGapCalculator.gap(10, 4, 3, 2));

        TontineStockGapCalculator.Report report = TontineStockGapCalculator.compute(
                List.of(
                        slice("COM1", 1, "YADAH", "PENDING", DAY, 10, false),
                        slice("COM1", 1, "YADAH", "PENDING", BEFORE, 3, false)),
                List.of(new TontineStockGapCalculator.Stock("COM1", 1, 4)),
                List.of(new TontineStockGapCalculator.Transit("COM1", 1, "CREATED", 2)),
                DAY, false, "COM1", Set.of("PENDING", "VALIDATED"), false);

        assertEquals(1, report.lines().size());
        TontineStockGapCalculator.Line line = report.lines().get(0);
        assertEquals(10, line.need());
        assertEquals(4, line.available());
        assertEquals(3, line.promisedBefore());
        assertEquals(2, line.inTransit());
        assertEquals(7, line.gap());
        assertEquals(7, report.totalGap());
    }

    @Test
    void deliveredRequestIsNotAddedOnTopOfStock() {
        assertFalse(TontineStockGapCalculator.countsAsInTransit("DELIVERED"));
        assertTrue(TontineStockGapCalculator.countsAsInTransit("VALIDATED"));
        assertTrue(TontineStockGapCalculator.countsAsInTransit("CREATED"));

        TontineStockGapCalculator.Report report = TontineStockGapCalculator.compute(
                List.of(slice("COM1", 1, "YADAH", "PENDING", DAY, 10, false)),
                List.of(new TontineStockGapCalculator.Stock("COM1", 1, 4)),
                List.of(
                        new TontineStockGapCalculator.Transit("COM1", 1, "DELIVERED", 9),
                        new TontineStockGapCalculator.Transit("COM1", 1, "VALIDATED", 2)),
                DAY, false, null, Set.of("PENDING", "VALIDATED"), false);

        TontineStockGapCalculator.Line line = report.lines().get(0);
        assertEquals(2, line.inTransit());
        // 10 − max(0, 4 − 0) − 2 = 4. Les 9 unités déjà livrées ne sont pas retirées une seconde fois
        // (sinon l'en route vaudrait 11 et le manque tomberait à 0).
        assertEquals(4, line.gap());
    }

    @Test
    void statusFilterDropsValidatedOrders() {
        TontineStockGapCalculator.Report report = TontineStockGapCalculator.compute(
                List.of(
                        slice("COM1", 1, "YADAH", "PENDING", DAY, 10, false),
                        slice("COM1", 1, "YADAH", "VALIDATED", DAY, 5, false),
                        slice("COM1", 1, "YADAH", "VALIDATED", BEFORE, 8, false)),
                List.of(new TontineStockGapCalculator.Stock("COM1", 1, 0)),
                List.of(),
                DAY, false, "COM1", Set.of("PENDING"), false);

        assertEquals(10, report.lines().get(0).need());
        assertEquals(0, report.lines().get(0).promisedBefore());
        assertEquals(10, report.lines().get(0).gap());
    }

    @Test
    void unplannedIsServedLast() {
        TontineStockGapCalculator.Report report = TontineStockGapCalculator.compute(
                List.of(
                        slice("COM1", 1, "YADAH", "PENDING", null, 6, false),
                        slice("COM1", 1, "YADAH", "VALIDATED", DAY, 4, false)),
                List.of(new TontineStockGapCalculator.Stock("COM1", 1, 5)),
                List.of(),
                null, true, "COM1", Set.of("PENDING", "VALIDATED"), false);

        TontineStockGapCalculator.Line line = report.lines().get(0);
        assertEquals(6, line.need());
        assertEquals(4, line.promisedBefore());
        assertEquals(5, line.gap());
    }

    @Test
    void datedDayDoesNotTreatUnplannedAsEarlier() {
        TontineStockGapCalculator.Report report = TontineStockGapCalculator.compute(
                List.of(
                        slice("COM1", 1, "YADAH", "PENDING", DAY, 10, false),
                        slice("COM1", 1, "YADAH", "PENDING", null, 20, false)),
                List.of(new TontineStockGapCalculator.Stock("COM1", 1, 3)),
                List.of(),
                DAY, false, null, Set.of("PENDING"), false);

        assertEquals(10, report.lines().get(0).need());
        assertEquals(0, report.lines().get(0).promisedBefore());
        assertEquals(7, report.lines().get(0).gap());
    }

    @Test
    void preventiveNeedIgnoresOrdersThatAlreadyHaveARequest() {
        TontineStockGapCalculator.Report report = TontineStockGapCalculator.compute(
                List.of(
                        slice("COM1", 1, "YADAH", "PENDING", DAY, 10, true),
                        slice("COM1", 1, "YADAH", "PENDING", DAY, 4, false)),
                List.of(new TontineStockGapCalculator.Stock("COM1", 1, 0)),
                List.of(),
                DAY, false, "COM1", Set.of("PENDING"), true);

        assertEquals(4, report.lines().get(0).need());
        assertEquals(4, report.lines().get(0).gap());
    }

    @Test
    void aggregatesUseTheSameFormula() {
        TontineStockGapCalculator.Report report = TontineStockGapCalculator.fromAggregates(List.of(
                new TontineStockGapCalculator.Line("COM1", 1, "YADAH", 10, 4, 3, 2, 0)));
        assertEquals(7, report.lines().get(0).gap());
    }

    @Test
    void memberAppearsWhenWarehouseCannotCoverOneArticle() {
        Map<Long, Integer> warehouse = Map.of(1L, 2, 2L, 10);
        List<TontineStockGapCalculator.ShortOrder> orders = TontineStockGapCalculator.warehouseShortOrders(
                warehouse,
                List.of(
                        new TontineStockGapCalculator.OrderArticleLine(10, 1, 1, "YADAH", "LIV-A", 7, "Awa", "COM1",
                                "VALIDATED", LocalDate.of(2026, 12, 14), 3),
                        new TontineStockGapCalculator.OrderArticleLine(10, 2, 2, "Sel", "LIV-A", 7, "Awa", "COM1",
                                "VALIDATED", LocalDate.of(2026, 12, 14), 1),
                        new TontineStockGapCalculator.OrderArticleLine(11, 3, 1, "YADAH", "LIV-B", 8, "Kofi", "COM1",
                                "PENDING", LocalDate.of(2026, 12, 14), 2)));
        assertEquals(2, orders.size());
        assertEquals(1, orders.get(0).missingArticleCount());
        assertEquals(1, orders.get(0).articles().get(0).missing());
        assertEquals("LIV-A", orders.get(0).reference());
        assertEquals(2, orders.get(1).articles().get(0).missing());
    }

    @Test
    void shortageIsAttributedToLaterOrdersFirstCovered() {
        List<TontineStockGapCalculator.MemberShare> shares = TontineStockGapCalculator.attributeShortage(
                4, 3, 2,
                List.of(
                        new TontineStockGapCalculator.MemberLine(10, 1, "LIV-A", 1, "Awa", "COM1", "PENDING",
                                LocalDate.of(2026, 12, 14), 4),
                        new TontineStockGapCalculator.MemberLine(11, 2, "LIV-B", 2, "Kofi", "COM1", "VALIDATED",
                                LocalDate.of(2026, 12, 14), 6)));
        assertEquals(2, shares.size());
        assertEquals(1, shares.get(0).uncovered());
        assertEquals("LIV-A", shares.get(0).line().reference());
        assertEquals(6, shares.get(1).uncovered());
        assertEquals(7, shares.stream().mapToInt(TontineStockGapCalculator.MemberShare::uncovered).sum());
    }

    @Test
    void allocationTakesOnlyTheShortage() {
        List<TontineStockGapCalculator.Allocation> allocations = TontineStockGapCalculator.allocate(
                Map.of(1L, 7),
                List.of(
                        new TontineStockGapCalculator.Contribution(10, 100, 1, 4, 1000),
                        new TontineStockGapCalculator.Contribution(11, 101, 1, 10, 1000),
                        new TontineStockGapCalculator.Contribution(12, 102, 2, 3, 500)));
        assertEquals(1, allocations.size());
        assertEquals(7, allocations.get(0).quantity());
        assertEquals(2, allocations.get(0).slices().size());
        assertEquals(4, allocations.get(0).slices().get(0).quantity());
        assertEquals(3, allocations.get(0).slices().get(1).quantity());
        assertEquals(11, allocations.get(0).slices().get(1).deliveryId());
    }

    @Test
    void unlinkedQuantityRaisesTheGapWithoutDoublingALargerShortage() {
        assertEquals(10, TontineStockGapCalculator.gapAtLeastUnlinked(0, 10));
        assertEquals(16, TontineStockGapCalculator.gapAtLeastUnlinked(16, 10));
        assertEquals(6, TontineStockGapCalculator.gapAtLeastUnlinked(6, 0));
    }

    @Test
    void unplannedListKeepsOrdersThatHaveARequestAndNoWarehouseShortage() {
        TontineStockGapCalculator.OrderArticleLine covered = line(10, "LIV-A", 1);
        TontineStockGapCalculator.OrderArticleLine bare = line(11, "LIV-B", 2);
        List<TontineStockGapCalculator.ShortOrder> orders = TontineStockGapCalculator.unplannedOrders(
                List.of(),
                List.of(covered, bare),
                Set.of(10L));
        assertEquals(2, orders.size());
        assertEquals(0, orders.get(0).missingArticleCount());
        assertEquals(1, orders.get(1).missingArticleCount());
        assertEquals(2, orders.get(1).articles().get(0).missing());
    }

    private static TontineStockGapCalculator.OrderArticleLine line(long deliveryId, String reference, int quantity) {
        return new TontineStockGapCalculator.OrderArticleLine(deliveryId, deliveryId, 1L, "Riz", reference,
                deliveryId, "Membre", "com005", "VALIDATED", null, quantity);
    }

    private static TontineStockGapCalculator.Slice slice(String commercial, long article, String name,
                                                         String status, LocalDate planned, int qty, boolean linked) {
        return new TontineStockGapCalculator.Slice(commercial, article, name, status, planned, qty, linked);
    }
}
