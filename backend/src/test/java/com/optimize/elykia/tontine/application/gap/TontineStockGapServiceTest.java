package com.optimize.elykia.tontine.application.gap;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserProfilConstant;
import com.optimize.elykia.tontine.application.StockTontineRequestService;
import com.optimize.elykia.tontine.application.gap.TontineStockGapQuery.Agg;
import com.optimize.elykia.tontine.application.gap.TontineStockGapQuery.ArticleQty;
import com.optimize.elykia.tontine.application.gap.TontineStockGapQuery.OpenRequest;
import com.optimize.elykia.tontine.application.gap.TontineStockGapQuery.StatusQty;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.tontine.web.dto.gap.TontineStockGapDto;
import com.optimize.elykia.tontine.web.dto.gap.TontineStockGapMembersDto;
import com.optimize.elykia.tontine.web.dto.gap.TontineWarehouseGapDto;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TontineStockGapServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 28);

    @Mock private TontineStockGapQuery query;
    @Mock private UserService userService;
    @Mock private com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade commercialStockRequestFacade;
    @Mock private com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository articlesRepository;
    @Mock private StockTontineRequestDeliveryLinkRepository linkRepository;
    @Mock private EntityManager entityManager;

    private TontineStockGapService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-28T08:00:00Z"), ZoneOffset.UTC);
        service = new TontineStockGapService(query, clock, userService, commercialStockRequestFacade,
                articlesRepository, linkRepository, entityManager);
        when(userService.getCurrentUser()).thenReturn(null);
    }

    @Test
    void gapBuildsLinesAndOpenRequestsForTheChosenDay() {
        when(query.need(eq(DAY), eq(false), eq("com.a"), anyCollection(), eq(false), anyInt()))
                .thenReturn(List.of(new Agg("com.a", 1L, "Riz", 10)));
        when(query.promisedBefore(eq(DAY), eq(false), eq("com.a"), anyCollection()))
                .thenReturn(List.of(new Agg("com.a", 1L, "Riz", 2)));
        when(query.stock(eq(2026), eq("com.a"))).thenReturn(List.of(new Agg("com.a", 1L, null, 4)));
        when(query.openByStatus("com.a")).thenReturn(List.of(
                new StatusQty("com.a", 1L, "CREATED", 1),
                new StatusQty("com.a", 1L, "VALIDATED", 2)));
        when(query.warehouse(anyCollection())).thenReturn(List.of(new ArticleQty(1L, "Riz", 3)));
        when(query.openRequests("com.a")).thenReturn(List.of(
                new OpenRequest(9L, "", "CREATED", DAY.minusDays(8), "com.a")));

        TontineStockGapDto dto = service.gap(DAY, false, "com.a", "PENDING,VALIDATED");

        assertEquals(1, dto.lines().size());
        assertEquals(8, dto.totalGap());
        assertEquals(5, dto.totalRequestable());
        assertEquals(3, dto.lines().get(0).warehouseAvailable());
        assertEquals("TRQ-9", dto.openRequests().get(0).reference());
        assertTrue(dto.openRequests().get(0).stale());
        assertTrue(dto.openRequestMessage().contains("livrer"));
    }

    @Test
    void promoterSeesOnlyOwnCommercialAndMissingDateIsRejected() {
        User promoter = mock(User.class);
        when(promoter.is(UserProfilConstant.PROMOTER)).thenReturn(true);
        when(promoter.getUsername()).thenReturn("com.promo");
        when(userService.getCurrentUser()).thenReturn(promoter);
        when(query.need(eq(DAY), eq(false), eq("com.promo"), anyCollection(), eq(false), anyInt()))
                .thenReturn(List.of());
        when(query.promisedBefore(eq(DAY), eq(false), eq("com.promo"), anyCollection())).thenReturn(List.of());
        when(query.stock(eq(2026), eq("com.promo"))).thenReturn(List.of());
        when(query.openByStatus("com.promo")).thenReturn(List.of());
        when(query.openRequests("com.promo")).thenReturn(List.of());

        TontineStockGapDto dto = service.gap(DAY, false, "other", null);
        assertEquals("com.promo", dto.commercial());
        assertThrows(CustomValidationException.class, () -> service.gap(null, false, "com.a", null));
        assertThrows(CustomValidationException.class, () -> service.gap(DAY, false, "com.a", "READY"));
    }

    @Test
    void warehouseAndShortMembersUseStoreStock() {
        when(query.toShip(eq(DAY), eq(false), anyCollection()))
                .thenReturn(List.of(new ArticleQty(1L, "Riz", 6), new ArticleQty(1L, "Riz", 1)));
        when(query.need(eq(DAY), eq(false), eq(""), anyCollection(), eq(true), anyInt()))
                .thenReturn(List.of(new Agg("com.a", 2L, "Huile", 4)));
        when(query.promisedBefore(eq(DAY), eq(false), eq(""), anyCollection())).thenReturn(List.of());
        when(query.stock(eq(2026), eq(""))).thenReturn(List.of());
        when(query.openByStatus("")).thenReturn(List.of());
        when(query.warehouse(anyCollection())).thenReturn(List.of(
                new ArticleQty(1L, "Riz", 2),
                new ArticleQty(2L, "Huile", 1)));
        when(query.openRequests(isNull())).thenReturn(List.of());

        TontineWarehouseGapDto warehouse = service.warehouse(DAY, false, null);
        assertEquals(1, warehouse.requested().size());
        assertEquals(7, warehouse.requested().get(0).quantity());
        assertEquals(5, warehouse.requested().get(0).shortage());
        assertEquals(1, warehouse.preventive().size());
        assertEquals(3, warehouse.preventive().get(0).shortage());

        when(query.orderLines(eq(DAY), eq(false), eq(""), anyCollection())).thenReturn(List.of(
                new TontineStockGapCalculator.OrderArticleLine(
                        20L, 200L, 1L, "Riz", "LIV-20", 2L, "Ama Mensah", "com.a", "VALIDATED", DAY, 6)));
        when(query.warehouseSubstitutes()).thenReturn(List.of(new ArticleQty(3L, "Sel", 4)));
        when(linkRepository.findActiveDeliveryIds(any(), any())).thenReturn(List.of());

        TontineStockGapMembersDto members = service.shortMembers(DAY, false, "all", null, 0, 20);
        assertEquals(1, members.total());
        assertEquals("Validée", members.orders().get(0).status());
        assertEquals(4, members.orders().get(0).articles().get(0).missingQuantity());
        assertEquals(1, members.available().size());

        TontineStockGapMembersDto all = service.shortMembersAll(DAY, false, "", null);
        assertEquals(1, all.orders().size());
    }

    @Test
    void createRefusesWhenNothingLeftToRequest() {
        when(query.need(eq(DAY), eq(false), eq(""), anyCollection(), eq(false), anyInt())).thenReturn(List.of());
        when(query.promisedBefore(eq(DAY), eq(false), eq(""), anyCollection())).thenReturn(List.of());
        when(query.stock(eq(2026), eq(""))).thenReturn(List.of());
        when(query.openByStatus("")).thenReturn(List.of());

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.create(DAY, false, "all", null));
        assertTrue(ex.getMessage().contains("Aucun manque"));
    }
}
