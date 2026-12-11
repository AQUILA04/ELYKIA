package com.optimize.elykia.core.service.tontine.board;

import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardSummaryDto;
import com.optimize.elykia.core.enumaration.StockRequestStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.service.tontine.board.TontineDeliveryBoardCalculator.Classified;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static com.optimize.elykia.core.service.tontine.board.TontineDeliveryBoardStage.*;
import static org.junit.jupiter.api.Assertions.*;

class TontineDeliveryBoardCalculatorTest {

    /** Jeudi 10 décembre 2026. */
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    // ---------------------------------------------------------------- étapes

    @Test
    void stageFollowsTheMostAdvancedStep() {
        assertEquals(NO_ORDER, TontineDeliveryBoardStage.classify(false, false, List.of()));
        assertEquals(ORDERED, TontineDeliveryBoardStage.classify(true, false, List.of()));
        assertEquals(REQUESTED, TontineDeliveryBoardStage.classify(true, false, List.of(StockRequestStatus.CREATED)));
        assertEquals(REQUESTED, TontineDeliveryBoardStage.classify(true, false, List.of(StockRequestStatus.VALIDATED)));
        assertEquals(WITH_COMMERCIAL, TontineDeliveryBoardStage.classify(true, false, List.of(StockRequestStatus.DELIVERED)));
        assertEquals(WITH_COMMERCIAL, TontineDeliveryBoardStage.classify(true, false,
                List.of(StockRequestStatus.CREATED, StockRequestStatus.DELIVERED)));
        assertEquals(DELIVERED, TontineDeliveryBoardStage.classify(true, true, List.of(StockRequestStatus.DELIVERED)));
    }

    @Test
    void memberStatusPendingAloneIsNotAnOrder() {
        // Après la clôture tous les membres passent PENDING : sans commande, ils restent « Pas de commande ».
        Classified member = classified(row(1L, "COM1", null, null, TontineMemberDeliveryStatus.PENDING), List.of());
        assertEquals(NO_ORDER, member.stage());
    }

    @Test
    void deliveredWithoutRequestIsADirectDelivery() {
        assertTrue(TontineDeliveryBoardStage.isDirect(true, List.of()));
        assertFalse(TontineDeliveryBoardStage.isDirect(true, List.of(StockRequestStatus.DELIVERED)));
        assertFalse(TontineDeliveryBoardStage.isDirect(false, List.of()));
    }

    // ---------------------------------------------------------------- résumé

    @Test
    void summaryCountsOrdersRequestsAndDeliveriesApart() {
        List<BoardMemberRow> rows = List.of(
                row(1L, "COM1", null, null, TontineMemberDeliveryStatus.PENDING),                   // sans commande (solde 100)
                row(2L, "COM1", 11L, 200.0, TontineMemberDeliveryStatus.PENDING),                  // commandé
                row(3L, "COM1", 12L, 300.0, TontineMemberDeliveryStatus.VALIDATED),                // demande validée
                row(4L, "COM2", 13L, 400.0, TontineMemberDeliveryStatus.VALIDATED),                // chez le commercial
                row(5L, "COM2", 14L, 500.0, TontineMemberDeliveryStatus.DELIVERED),                // livré sur commande
                row(6L, "COM2", 15L, 600.0, TontineMemberDeliveryStatus.DELIVERED));               // livraison directe
        List<BoardLinkRow> links = List.of(
                link(12L, 900L, StockRequestStatus.VALIDATED, null),
                link(13L, 901L, StockRequestStatus.DELIVERED, TODAY.minusDays(9)),
                link(14L, 901L, StockRequestStatus.DELIVERED, TODAY.minusDays(9)));
        List<Classified> members = TontineDeliveryBoardCalculator.classify(rows, links);

        TontineDeliveryBoardSummaryDto summary = TontineDeliveryBoardCalculator.summarize(
                2026, "CLOSED", null, List.of("Bè"), members, List.of(), TODAY);

        var totals = summary.totals();
        assertEquals(6, totals.members());
        assertEquals(4, totals.orders());                 // 2,3,4,5 — la livraison directe est à part
        assertEquals(3, totals.ordersInRequest());        // 3,4,5
        assertEquals(2, totals.ordersSortedOut());        // 4 et 5 sont sortis du magasin
        assertEquals(900.0, totals.sortedOutAmount());
        assertEquals(400.0, totals.inHandAmount());
        assertEquals(2, totals.membersDelivered());
        assertEquals(1, totals.membersDeliveredDirect());
        assertEquals(1100.0, totals.deliveredAmount());
        assertEquals(600.0, totals.deliveredDirectAmount());
        assertEquals(1, totals.requestsServed());
        assertEquals(2, summary.requestCount());

        assertEquals(1, summary.alerts().staleWithCommercial());
        assertEquals(0, summary.alerts().requestsToValidate());
        assertEquals(1, summary.alerts().ordersWithoutRequest());
    }

    @Test
    void societyShareAcquiredOnlyCountsDeliveredMembers() {
        List<BoardMemberRow> rows = List.of(
                rowWithShare(1L, "COM1", 11L, 100.0, TontineMemberDeliveryStatus.DELIVERED, 10.0, 90.0),
                rowWithShare(2L, "COM1", 12L, 100.0, TontineMemberDeliveryStatus.PENDING, 30.0, 70.0));
        List<Classified> members = TontineDeliveryBoardCalculator.classify(rows, List.of());

        var totals = TontineDeliveryBoardCalculator.summarize(
                2026, "CLOSED", null, List.of(), members, List.of(), TODAY).totals();

        assertEquals(40.0, totals.societyShareTotal());
        assertEquals(10.0, totals.societyShareAcquired());
        assertEquals(160.0, totals.sessionTotal());
    }

    @Test
    void commercialsAreRankedByDeliveryRate() {
        List<BoardMemberRow> rows = List.of(
                row(1L, "COM1", 11L, 100.0, TontineMemberDeliveryStatus.DELIVERED),
                row(2L, "COM1", 12L, 100.0, TontineMemberDeliveryStatus.PENDING),
                row(3L, "COM2", 13L, 100.0, TontineMemberDeliveryStatus.DELIVERED));
        var summary = TontineDeliveryBoardCalculator.summarize(2026, "CLOSED", null, List.of(),
                TontineDeliveryBoardCalculator.classify(rows, List.of()), List.of(), TODAY);

        assertEquals("COM2", summary.commercials().get(0).commercial());
        assertEquals(100.0, summary.commercials().get(0).deliveryRate());
        assertEquals(50.0, summary.commercials().get(1).deliveryRate());
    }

    @Test
    void articlesCountOnlyMerchandiseSortedOutOfTheStore() {
        List<BoardMemberRow> rows = List.of(
                row(1L, "COM1", 11L, 100.0, TontineMemberDeliveryStatus.VALIDATED),   // demande servie : en main
                row(2L, "COM1", 12L, 100.0, TontineMemberDeliveryStatus.DELIVERED),   // remis sur commande
                row(3L, "COM1", 13L, 100.0, TontineMemberDeliveryStatus.DELIVERED),   // direct : hors magasin
                row(4L, "COM1", 14L, 100.0, TontineMemberDeliveryStatus.PENDING));    // commandé seulement
        List<BoardLinkRow> links = List.of(
                link(11L, 900L, StockRequestStatus.DELIVERED, TODAY.minusDays(1)),
                link(12L, 900L, StockRequestStatus.DELIVERED, TODAY.minusDays(1)));
        List<BoardItemRow> items = List.of(
                new BoardItemRow(11L, "Riz", 5), new BoardItemRow(12L, "Riz", 3),
                new BoardItemRow(13L, "Riz", 9), new BoardItemRow(14L, "Riz", 7));

        var summary = TontineDeliveryBoardCalculator.summarize(2026, "CLOSED", null, List.of(),
                TontineDeliveryBoardCalculator.classify(rows, links), items, TODAY);

        assertEquals(1, summary.articles().size());
        assertEquals(8, summary.articles().get(0).sortedOut());
        assertEquals(3, summary.articles().get(0).delivered());
    }

    @Test
    void rhythmSkipsSundaysAndEstimatesTheEnd() {
        List<BoardMemberRow> rows = new java.util.ArrayList<>();
        // 6 livrés aujourd'hui (jeudi), 4 restants.
        for (long i = 1; i <= 6; i++) {
            rows.add(delivered(i, LocalDateTime.of(2026, 12, 10, 9, 0)));
        }
        for (long i = 7; i <= 10; i++) {
            rows.add(row(i, "COM1", 100L + i, 50.0, TontineMemberDeliveryStatus.PENDING));
        }
        var rhythm = TontineDeliveryBoardCalculator.summarize(2026, "CLOSED", null, List.of(),
                TontineDeliveryBoardCalculator.classify(rows, List.of()), List.of(), TODAY).rhythm();

        assertEquals(12, rhythm.days().size());
        assertTrue(rhythm.days().stream().noneMatch(d -> d.day().getDayOfWeek() == java.time.DayOfWeek.SUNDAY));
        assertEquals(TODAY, rhythm.days().get(11).day());
        assertEquals(6, rhythm.days().get(11).delivered());
        assertEquals(1.0, rhythm.averagePerDay());          // 6 livrés sur 6 jours ouvrés
        assertEquals(4, rhythm.remaining());
        assertEquals(LocalDate.of(2026, 12, 15), rhythm.estimatedEnd()); // ven 11, sam 12, (dim sauté) lun 14, mar 15
    }

    // ---------------------------------------------------------------- liste

    @Test
    void stageFilterSupportsRemainingDirectAndAll() {
        Classified ordered = classified(row(1L, "COM1", 11L, 10.0, TontineMemberDeliveryStatus.PENDING), List.of());
        Classified direct = classified(row(2L, "COM1", 12L, 10.0, TontineMemberDeliveryStatus.DELIVERED), List.of());
        Classified viaRequest = classified(row(3L, "COM1", 13L, 10.0, TontineMemberDeliveryStatus.DELIVERED),
                List.of(link(13L, 900L, StockRequestStatus.DELIVERED, TODAY)));

        assertTrue(TontineDeliveryBoardCalculator.stageFilter(null).test(ordered));
        assertFalse(TontineDeliveryBoardCalculator.stageFilter("REMAINING").test(direct));
        assertTrue(TontineDeliveryBoardCalculator.stageFilter("DIRECT").test(direct));
        assertFalse(TontineDeliveryBoardCalculator.stageFilter("DIRECT").test(viaRequest));
        assertTrue(TontineDeliveryBoardCalculator.stageFilter("delivered").test(viaRequest));
        assertTrue(TontineDeliveryBoardCalculator.stageFilter("ALL").test(direct));
        assertThrows(IllegalArgumentException.class, () -> TontineDeliveryBoardCalculator.stageFilter("NOPE"));
    }

    @Test
    void searchIgnoresCaseAccentsAndMatchesRequestReference() {
        BoardMemberRow base = new BoardMemberRow(1L, 1L, "C-001", "Élodie", "Akpédjé", "90112233", "Bè", "COM1",
                TontineMemberDeliveryStatus.VALIDATED, 100.0, 10.0, 11L, 100.0, null, null, "TD-1");
        Classified member = classified(base, List.of(link(11L, 900L, StockRequestStatus.VALIDATED, null)));

        assertTrue(TontineDeliveryBoardCalculator.searchFilter("elodie").test(member));
        assertTrue(TontineDeliveryBoardCalculator.searchFilter("9011").test(member));
        assertTrue(TontineDeliveryBoardCalculator.searchFilter("DST-900").test(member));
        assertFalse(TontineDeliveryBoardCalculator.searchFilter("zzz").test(member));
        assertTrue(TontineDeliveryBoardCalculator.searchFilter("  ").test(member));
    }

    @Test
    void oldestMerchandiseInHandComesFirst() {
        Classified fresh = classified(row(1L, "COM1", 11L, 10.0, TontineMemberDeliveryStatus.VALIDATED),
                List.of(link(11L, 900L, StockRequestStatus.DELIVERED, TODAY.minusDays(1))));
        Classified old = classified(row(2L, "COM1", 12L, 10.0, TontineMemberDeliveryStatus.VALIDATED),
                List.of(link(12L, 901L, StockRequestStatus.DELIVERED, TODAY.minusDays(11))));
        Classified ordered = classified(row(3L, "COM1", 13L, 10.0, TontineMemberDeliveryStatus.PENDING), List.of());

        List<Classified> sorted = java.util.stream.Stream.of(ordered, fresh, old)
                .sorted(TontineDeliveryBoardCalculator.memberOrder(TODAY)).toList();

        assertEquals(List.of(2L, 1L, 3L), sorted.stream().map(c -> c.row().memberId()).toList());
        assertEquals(11, TontineDeliveryBoardCalculator.toDto(old, TODAY).daysWithCommercial());
    }

    @Test
    void plannedDateFilterKeepsOrdersPlannedInTheRangeAndSortsByDate() {
        List<Classified> members = TontineDeliveryBoardCalculator.classify(List.of(
                planned(1L, TODAY.plusDays(3)),
                planned(2L, TODAY),
                planned(3L, TODAY.plusDays(1)),
                planned(4L, null),
                planned(5L, TODAY.minusDays(1))), List.of());

        assertEquals(5, members.stream().filter(TontineDeliveryBoardCalculator.plannedDateFilter(null, null)).count());

        List<Long> tomorrow = ids(members, TODAY.plusDays(1), TODAY.plusDays(1));
        assertEquals(List.of(3L), tomorrow);

        // Bornes incluses, tri par date prévue croissante, membre sans date écarté.
        assertEquals(List.of(2L, 3L, 1L), ids(members, TODAY, TODAY.plusDays(3)));
        // Une seule borne suffit.
        assertEquals(List.of(5L, 2L), ids(members, null, TODAY));
        assertEquals(List.of(3L, 1L), ids(members, TODAY.plusDays(1), null));
    }

    private static List<Long> ids(List<Classified> members, LocalDate from, LocalDate to) {
        return members.stream()
                .filter(TontineDeliveryBoardCalculator.plannedDateFilter(from, to))
                .sorted(TontineDeliveryBoardCalculator.plannedDateOrder(TODAY))
                .map(m -> m.row().memberId())
                .toList();
    }

    // ---------------------------------------------------------------- aides

    private static BoardMemberRow planned(long memberId, LocalDate plannedOn) {
        return new BoardMemberRow(memberId, memberId, "C" + memberId, "P" + memberId, "N" + memberId, "90", "Bè", "COM1",
                TontineMemberDeliveryStatus.VALIDATED, 100.0, 0.0, 300L + memberId, 100.0, plannedOn, null,
                "TD-" + memberId);
    }

    private static Classified classified(BoardMemberRow row, List<BoardLinkRow> links) {
        return TontineDeliveryBoardCalculator.classify(List.of(row), links).get(0);
    }

    private static BoardMemberRow row(Long memberId, String commercial, Long deliveryId, Double amount,
                                      TontineMemberDeliveryStatus status) {
        return rowWithShare(memberId, commercial, deliveryId, amount, status, 0.0, 100.0);
    }

    private static BoardMemberRow rowWithShare(Long memberId, String commercial, Long deliveryId, Double amount,
                                               TontineMemberDeliveryStatus status, double share, double available) {
        return new BoardMemberRow(memberId, memberId, "C" + memberId, "Prénom" + memberId, "Nom" + memberId,
                "9000000" + memberId, "Bè", commercial, status, available, share, deliveryId, amount,
                null, null, deliveryId == null ? null : "TD-" + deliveryId);
    }

    private static BoardMemberRow delivered(long memberId, LocalDateTime deliveredAt) {
        return new BoardMemberRow(memberId, memberId, "C" + memberId, "P", "N" + memberId, "90", "Bè", "COM1",
                TontineMemberDeliveryStatus.DELIVERED, 100.0, 0.0, 200L + memberId, 100.0, null, deliveredAt,
                "TD-" + memberId);
    }

    private static BoardLinkRow link(Long deliveryId, Long requestId, StockRequestStatus status, LocalDate sortedOn) {
        return new BoardLinkRow(deliveryId, requestId, "DST-" + requestId, status, "COM1", TODAY.minusDays(12), sortedOn);
    }
}
