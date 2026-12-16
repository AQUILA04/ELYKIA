package com.optimize.elykia.core.service.tontine.gap;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.models.UserProfil;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.core.dto.tontine.gap.TontineStockGapCreatedDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineStockGapDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineWarehouseGapDto;
import com.optimize.elykia.core.entity.stock.StockTontineRequest;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.repository.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.core.service.stock.StockTontineRequestService;
import com.optimize.elykia.core.service.tontine.BusinessCalendar;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapCalculator.Contribution;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapQuery.Agg;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapQuery.ArticleQty;
import com.optimize.elykia.core.service.tontine.gap.TontineStockGapQuery.StatusQty;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineStockGapServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 14);

    @Mock
    private TontineStockGapQuery query;
    @Mock
    private BusinessCalendar calendar;
    @Mock
    private UserService userService;
    @Mock
    private StockTontineRequestService stockTontineRequestService;
    @Mock
    private StockTontineRequestDeliveryLinkRepository linkRepository;
    @Mock
    private EntityManager entityManager;

    private TontineStockGapService service;

    @BeforeEach
    void setUp() {
        service = new TontineStockGapService(query, calendar, userService, stockTontineRequestService,
                linkRepository, entityManager);
    }

    @Test
    void gapAppliesTheFormulaFromAggregates() {
        when(userService.getCurrentUser()).thenReturn(null);
        stubAggregates(10, 4, 3, 2, "YADAH");

        TontineStockGapDto dto = service.gap(DAY, false, "COM1", "VALIDATED,PENDING");

        assertEquals(DAY, dto.date());
        assertEquals("COM1", dto.commercial());
        assertEquals(2026, dto.year());
        assertEquals(9, dto.totalGap());
        assertEquals(7, dto.totalRequestable());
        assertEquals(9, dto.lines().get(0).gap());
        assertEquals(7, dto.lines().get(0).requestable());
        assertEquals(3, dto.lines().get(0).promisedBefore());
        assertEquals(2, dto.lines().get(0).pending());
        assertEquals(List.of("PENDING", "VALIDATED"), dto.statuses());
    }

    @Test
    void pendingRequestsDoNotHideTheStockGap() {
        when(userService.getCurrentUser()).thenReturn(null);
        when(query.need(any(), anyBoolean(), any(), any(), eq(false), anyInt())).thenReturn(List.of(
                new Agg("COM1", 1, "YADAH", 10)));
        when(query.promisedBefore(any(), anyBoolean(), any(), any())).thenReturn(List.of(
                new Agg("COM1", 1, null, 3)));
        when(query.stock(anyInt(), any())).thenReturn(List.of(new Agg("COM1", 1, null, 4)));
        when(query.openByStatus(any())).thenReturn(List.of(new StatusQty("COM1", 1, "CREATED", 2)));

        TontineStockGapDto dto = service.gap(DAY, false, "COM1", "PENDING");

        assertEquals(9, dto.totalGap());
        assertEquals(7, dto.totalRequestable());
    }

    @Test
    void unplannedUsesTheBusinessYearAndDropsABlankName() {
        when(userService.getCurrentUser()).thenReturn(null);
        when(calendar.today()).thenReturn(LocalDate.of(2026, 8, 1));
        stubAggregates(6, 5, 4, 0, null);

        TontineStockGapDto dto = service.gap(null, true, "all", null);

        assertTrue(dto.unplanned());
        assertEquals(2026, dto.year());
        assertEquals("", dto.lines().get(0).articleName());
        assertEquals(5, dto.totalGap());
    }

    @Test
    void promoterIsForcedToSelf() {
        when(userService.getCurrentUser()).thenReturn(promoter("COM009"));
        stubAggregates(1, 0, 0, 0, "Sucre");

        TontineStockGapDto dto = service.gap(DAY, false, "COM001", "PENDING");

        assertEquals("COM009", dto.commercial());
    }

    @Test
    void rejectsAMissingDateAndAnUnknownStatus() {
        assertThrows(CustomValidationException.class, () -> service.gap(null, false, "COM1", "PENDING"));
        assertThrows(CustomValidationException.class, () -> service.gap(DAY, false, "COM1", "DELIVERED"));
    }

    @Test
    void warehouseKeepsTheShortageAndDropsACoveredAlert() {
        when(userService.getCurrentUser()).thenReturn(null);
        when(query.toShip(any(), anyBoolean(), any())).thenReturn(List.of(
                new ArticleQty(1, "YADAH", 4),
                new ArticleQty(1, "", 2),
                new ArticleQty(2, "Sel", 1)));
        when(query.need(any(), anyBoolean(), any(), any(), eq(true), anyInt())).thenReturn(List.of(
                new Agg("COM1", 1, "YADAH", 8),
                new Agg("COM1", 3, "  ", 5)));
        when(query.promisedBefore(any(), anyBoolean(), any(), any())).thenReturn(List.of());
        when(query.stock(anyInt(), any())).thenReturn(List.of());
        when(query.openByStatus(any())).thenReturn(List.of());
        when(query.warehouse(any())).thenReturn(List.of(
                new ArticleQty(1, "YADAH", 3),
                new ArticleQty(2, "Sel", 9),
                new ArticleQty(3, null, 20)));

        TontineWarehouseGapDto dto = service.warehouse(DAY, false, "PENDING,VALIDATED");

        assertEquals(2, dto.requested().size());
        assertEquals(6, dto.requested().stream().filter(line -> line.articleId() == 1).findFirst().orElseThrow().quantity());
        assertEquals(3, dto.requested().stream().filter(line -> line.articleId() == 1).findFirst().orElseThrow().shortage());
        assertEquals(0, dto.requested().stream().filter(line -> line.articleId() == 2).findFirst().orElseThrow().shortage());
        assertEquals(1, dto.preventive().size());
        assertEquals(1, dto.preventive().get(0).articleId());
        assertEquals(5, dto.preventive().get(0).shortage());
    }

    @Test
    void createRefusesWhenNothingIsMissing() {
        when(userService.getCurrentUser()).thenReturn(null);
        stubAggregates(4, 10, 0, 0, "YADAH");

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.create(DAY, false, "COM1", "PENDING"));
        assertTrue(ex.getMessage().contains("Aucun manque"));
    }

    @Test
    void createBuildsOnlyTheShortageAndLinksTheOrders() {
        when(userService.getCurrentUser()).thenReturn(null);
        stubAggregates(10, 4, 3, 2, "YADAH");
        when(query.contributions(any(), anyBoolean(), eq("COM1"), any())).thenReturn(List.of(
                new Contribution(10, 100, 1, 4, 1000),
                new Contribution(11, 101, 1, 10, 1000)));
        when(entityManager.getReference(eq(TontineDeliveryItem.class), any())).thenReturn(new TontineDeliveryItem());
        when(entityManager.getReference(eq(TontineDelivery.class), any())).thenReturn(new TontineDelivery());
        when(stockTontineRequestService.save(any())).thenAnswer(invocation -> {
            StockTontineRequest request = invocation.getArgument(0);
            request.setId(42L);
            request.setReference("TRQ-2026-12-0000002A");
            return request;
        });

        List<TontineStockGapCreatedDto> created = service.create(DAY, false, "COM1", "PENDING,VALIDATED");

        assertEquals(1, created.size());
        assertEquals(42L, created.get(0).id());
        assertEquals(7, created.get(0).units());
        assertEquals(1, created.get(0).articles());
        assertEquals("COM1", created.get(0).commercial());
    }

    @Test
    void createRefusesWhenTheLinesDoNotCoverTheGap() {
        when(userService.getCurrentUser()).thenReturn(null);
        stubAggregates(10, 0, 0, 0, "YADAH");
        when(query.contributions(any(), anyBoolean(), anyString(), any())).thenReturn(List.of(
                new Contribution(10, 100, 1, 2, 500)));

        assertThrows(CustomValidationException.class, () -> service.create(DAY, false, "COM1", "PENDING"));
    }

    @Test
    void createRefusesTooManyContributionLines() {
        when(userService.getCurrentUser()).thenReturn(null);
        stubAggregates(1, 0, 0, 0, "YADAH");
        List<Contribution> lines = new ArrayList<>();
        for (int i = 0; i <= TontineStockGapQuery.CONTRIBUTION_CAP; i++) {
            lines.add(new Contribution(i + 1L, i + 1L, 1, 1, 1));
        }
        when(query.contributions(any(), anyBoolean(), anyString(), any())).thenReturn(lines);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.create(DAY, false, "COM1", "PENDING"));
        assertTrue(ex.getMessage().contains("Trop de lignes"));
    }

    private void stubAggregates(int need, int available, int promised, int inTransit, String name) {
        when(query.need(any(), anyBoolean(), any(), any(), eq(false), anyInt())).thenReturn(List.of(
                new Agg("COM1", 1, name, need)));
        when(query.promisedBefore(any(), anyBoolean(), any(), any())).thenReturn(List.of(
                new Agg("COM1", 1, null, promised)));
        when(query.stock(anyInt(), any())).thenReturn(List.of(new Agg("COM1", 1, null, available)));
        when(query.openByStatus(any())).thenReturn(inTransit <= 0
                ? List.of()
                : List.of(new StatusQty("COM1", 1, "CREATED", inTransit)));
    }

    private static User promoter(String username) {
        UserProfil profil = new UserProfil();
        profil.setName("PROMOTER");
        UserAccount account = new UserAccount();
        account.setUserProfil(profil);
        account.setUsername(username);
        User user = new User();
        user.setUserAccount(account);
        return user;
    }
}
