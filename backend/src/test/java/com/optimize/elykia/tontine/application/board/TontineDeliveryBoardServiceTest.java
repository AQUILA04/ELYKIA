package com.optimize.elykia.tontine.application.board;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardMemberDto;
import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardSummaryDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TontineDeliveryBoardServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    @Mock private TontineSessionRepository sessionRepository;
    @Mock private TontineDeliveryBoardQuery query;
    @Mock private UserService userService;

    private TontineDeliveryBoardService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-28T08:00:00Z"), ZoneOffset.UTC);
        service = new TontineDeliveryBoardService(sessionRepository, query, userService, clock);
        when(userService.getCurrentUser()).thenReturn(null);
        TontineSession session = new TontineSession();
        session.setStatus(TontineSessionStatus.CLOSED);
        when(sessionRepository.findByYear(2026)).thenReturn(Optional.of(session));
        when(query.members(2026)).thenReturn(List.of(
                row(1L, "Afi", "Koffi", "com.a", "Tokoin", TontineMemberDeliveryStatus.PENDING, null, null),
                row(2L, "Ama", "Mensah", "com.b", "Bè", TontineMemberDeliveryStatus.VALIDATED, 20L, TODAY),
                row(3L, "Abla", "Doe", "com.a", "Tokoin", TontineMemberDeliveryStatus.DELIVERED, 30L, TODAY.minusDays(1))));
        when(query.links(2026)).thenReturn(List.of(
                new BoardLinkRow(30L, 300L, "TRQ-300", StockRequestStatus.DELIVERED, "com.a",
                        TODAY.minusDays(3), TODAY.minusDays(2))));
        when(query.items(2026)).thenReturn(List.of(new BoardItemRow(30L, "Riz", 2)));
    }

    @Test
    void summaryFiltersLocalityAndKeepsSessionStatus() {
        TontineDeliveryBoardSummaryDto summary = service.summary(2026, "all", "Tokoin");
        assertEquals("CLOSED", summary.sessionStatus());
        assertEquals(2, summary.totals().members());
        assertEquals(List.of("Bè", "Tokoin"), summary.localities());
    }

    @Test
    void membersPageSearchAndPromoterScope() {
        Page<TontineDeliveryBoardMemberDto> page = service.members(
                2026, "REMAINING", null, null, "ama", TODAY, TODAY, PageRequest.of(0, 10));
        assertEquals(1, page.getTotalElements());
        assertEquals("Mensah Ama", page.getContent().get(0).clientName());

        User promoter = mock(User.class);
        when(promoter.is(UserProfilConstant.PROMOTER)).thenReturn(true);
        when(promoter.getUsername()).thenReturn("com.a");
        when(userService.getCurrentUser()).thenReturn(promoter);
        Page<TontineDeliveryBoardMemberDto> own = service.members(
                null, "ALL", "com.b", "all", null, null, null, PageRequest.of(0, 10));
        assertEquals(2, own.getTotalElements());
        assertEquals("com.a", own.getContent().get(0).commercial());
    }

    @Test
    void missingSessionIsRejected() {
        when(sessionRepository.findByYear(2025)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.summary(2025, null, null));
    }

    private static BoardMemberRow row(Long id, String first, String last, String commercial, String quarter,
                                      TontineMemberDeliveryStatus status, Long deliveryId, LocalDate planned) {
        return new BoardMemberRow(id, id, "C" + id, first, last, "90", quarter, commercial, status,
                1000.0, 50.0, deliveryId, deliveryId == null ? null : 8000.0, planned,
                status == TontineMemberDeliveryStatus.DELIVERED ? TODAY.atTime(9, 0) : null,
                deliveryId == null ? null : "LIV-" + deliveryId);
    }
}
