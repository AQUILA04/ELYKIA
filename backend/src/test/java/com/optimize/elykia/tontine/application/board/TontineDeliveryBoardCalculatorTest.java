package com.optimize.elykia.tontine.application.board;

import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardMemberDto;
import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardSummaryDto;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TontineDeliveryBoardCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    @Test
    void classifyPlacesEachMemberOnTheFurthestStage() {
        assertEquals(TontineDeliveryBoardStage.NO_ORDER,
                TontineDeliveryBoardStage.classify(false, false, List.of()));
        assertEquals(TontineDeliveryBoardStage.ORDERED,
                TontineDeliveryBoardStage.classify(true, false, List.of()));
        assertEquals(TontineDeliveryBoardStage.REQUESTED,
                TontineDeliveryBoardStage.classify(true, false, List.of(StockRequestStatus.CREATED)));
        assertEquals(TontineDeliveryBoardStage.WITH_COMMERCIAL,
                TontineDeliveryBoardStage.classify(true, false, List.of(StockRequestStatus.DELIVERED)));
        assertEquals(TontineDeliveryBoardStage.DELIVERED,
                TontineDeliveryBoardStage.classify(true, true, List.of()));
        assertTrue(TontineDeliveryBoardStage.isDirect(true, List.of()));
        assertFalse(TontineDeliveryBoardStage.isDirect(true, List.of(StockRequestStatus.DELIVERED)));
        assertFalse(TontineDeliveryBoardStage.isDirect(false, List.of()));
    }

    @Test
    void summarizeCountsStagesAlertsAndRhythm() {
        List<TontineDeliveryBoardCalculator.Classified> members = TontineDeliveryBoardCalculator.classify(
                List.of(
                        member(1L, "Afi", "Koffi", "com.a", "Tokoin", TontineMemberDeliveryStatus.PENDING,
                                null, null, null, null),
                        member(2L, "Ama", "Mensah", "com.a", "Bè", TontineMemberDeliveryStatus.VALIDATED,
                                20L, 10000.0, TODAY, null),
                        member(3L, "Kossi", "Adjo", "com.b", "Tokoin", TontineMemberDeliveryStatus.VALIDATED,
                                30L, 8000.0, TODAY.minusDays(1), null),
                        member(4L, "Yao", "Sena", "com.b", "Tokoin", TontineMemberDeliveryStatus.READY,
                                40L, 12000.0, TODAY, null),
                        member(5L, "Abla", "Doe", "com.a", "Tokoin", TontineMemberDeliveryStatus.DELIVERED,
                                50L, 9000.0, TODAY.minusDays(2), TODAY.minusDays(1).atTime(10, 0)),
                        member(6L, "Komi", "Ali", "com.a", "Tokoin", TontineMemberDeliveryStatus.DELIVERED,
                                60L, 7000.0, TODAY.minusDays(3), TODAY.atTime(9, 0))),
                List.of(
                        link(30L, 300L, "TRQ-300", StockRequestStatus.CREATED, TODAY.minusDays(2), null),
                        link(40L, 400L, "TRQ-400", StockRequestStatus.DELIVERED, TODAY.minusDays(10), TODAY.minusDays(9)),
                        link(50L, 500L, "TRQ-500", StockRequestStatus.DELIVERED, TODAY.minusDays(4), TODAY.minusDays(3))));

        TontineDeliveryBoardSummaryDto summary = TontineDeliveryBoardCalculator.summarize(
                2026, "CLOSED", null, List.of("Tokoin", "Bè"), members,
                List.of(new BoardItemRow(40L, "Riz", 2), new BoardItemRow(50L, "Riz", 3),
                        new BoardItemRow(60L, "Huile", 1), new BoardItemRow(99L, "Sel", 4)),
                TODAY);

        assertEquals(6, summary.totals().members());
        assertEquals(4, summary.totals().orders());
        assertEquals(1, summary.alerts().staleWithCommercial());
        assertEquals(1, summary.alerts().requestsToValidate());
        assertEquals(1, summary.alerts().ordersWithoutRequest());
        assertEquals(2, summary.alerts().plannedToday());
        assertEquals(2, summary.totals().membersDelivered());
        assertEquals(1, summary.totals().membersDeliveredDirect());
        assertFalse(summary.requests().isEmpty());
        assertFalse(summary.articles().isEmpty());
        assertEquals(12, summary.rhythm().days().size());
        assertTrue(TontineDeliveryBoardCalculator.isWorkingDay(TODAY));
        assertFalse(TontineDeliveryBoardCalculator.isWorkingDay(LocalDate.of(2026, 12, 27)));
        assertEquals(LocalDate.of(2026, 12, 29), TontineDeliveryBoardCalculator.addWorkingDays(TODAY, 1));
    }

    @Test
    void filtersSearchAndOrderMembers() {
        List<TontineDeliveryBoardCalculator.Classified> members = TontineDeliveryBoardCalculator.classify(
                List.of(
                        member(1L, "Afi", "Koffi", "com.a", "Tokoin", TontineMemberDeliveryStatus.PENDING,
                                null, null, null, null),
                        member(2L, "Ama", "Mensah", "com.a", "Bè", TontineMemberDeliveryStatus.VALIDATED,
                                20L, 10000.0, TODAY, null),
                        member(5L, "Abla", "Doe", "com.a", "Tokoin", TontineMemberDeliveryStatus.DELIVERED,
                                50L, 9000.0, TODAY.minusDays(2), TODAY.atTime(9, 0))),
                List.of(link(50L, 500L, "TRQ-500", StockRequestStatus.DELIVERED, TODAY, TODAY)));

        assertEquals(2, members.stream().filter(TontineDeliveryBoardCalculator.stageFilter(null)).count());
        assertEquals(3, members.stream().filter(TontineDeliveryBoardCalculator.stageFilter("ALL")).count());
        assertEquals(0, members.stream().filter(TontineDeliveryBoardCalculator.stageFilter("DIRECT")).count());
        assertEquals(1, members.stream().filter(TontineDeliveryBoardCalculator.stageFilter("ORDERED")).count());
        assertEquals(1, members.stream().filter(TontineDeliveryBoardCalculator.searchFilter("abla")).count());
        assertEquals(1, members.stream().filter(TontineDeliveryBoardCalculator.searchFilter("TRQ-500")).count());
        assertEquals(3, members.stream().filter(TontineDeliveryBoardCalculator.searchFilter(" ")).count());
        assertEquals(1, members.stream().filter(TontineDeliveryBoardCalculator.plannedDateFilter(TODAY, TODAY)).count());
        assertEquals(3, members.stream().filter(TontineDeliveryBoardCalculator.plannedDateFilter(null, null)).count());

        List<TontineDeliveryBoardCalculator.Classified> ordered = members.stream()
                .sorted(TontineDeliveryBoardCalculator.memberOrder(TODAY))
                .toList();
        assertEquals(2L, ordered.get(0).row().memberId());
        List<TontineDeliveryBoardCalculator.Classified> byDate = members.stream()
                .sorted(TontineDeliveryBoardCalculator.plannedDateOrder(TODAY))
                .toList();
        assertEquals(5L, byDate.get(0).row().memberId());

        TontineDeliveryBoardMemberDto dto = TontineDeliveryBoardCalculator.toDto(members.get(2), TODAY);
        assertEquals("Doe Abla", dto.clientName());
        assertEquals(TontineDeliveryBoardStage.DELIVERED, dto.stage());
        assertFalse(dto.direct());
        assertEquals("koffi afi", TontineDeliveryBoardCalculator.fold("  Koffi   Áfi "));
        assertEquals(0.0, TontineDeliveryBoardCalculator.value(null));
    }

    private static BoardMemberRow member(Long id, String first, String last, String commercial, String quarter,
                                         TontineMemberDeliveryStatus status, Long deliveryId, Double amount,
                                         LocalDate planned, LocalDateTime deliveredAt) {
        return new BoardMemberRow(id, id, "C" + id, first, last, "90" + id, quarter, commercial, status,
                1000.0, 100.0, deliveryId, amount, planned, deliveredAt, deliveryId == null ? null : "LIV-" + deliveryId);
    }

    private static BoardLinkRow link(Long deliveryId, Long requestId, String ref, StockRequestStatus status,
                                     LocalDate requestDate, LocalDate deliveryDate) {
        return new BoardLinkRow(deliveryId, requestId, ref, status, "com.a", requestDate, deliveryDate);
    }
}
