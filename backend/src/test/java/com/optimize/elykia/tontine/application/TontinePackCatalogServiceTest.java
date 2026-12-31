package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackHistoryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TontinePackCatalogServiceTest {

    @Mock private TontinePackRepository packRepository;
    @Mock private TontinePackHistoryRepository historyRepository;
    @Mock private TontineSessionRepository sessionRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private TontinePriceGridService priceGridService;
    @Mock private TontineSettings settings;
    @Mock private com.optimize.elykia.inventory.application.CatalogPackService catalogPackService;

    private TontinePackCatalogService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneOffset.UTC);
        service = new TontinePackCatalogService(
                packRepository, historyRepository, sessionRepository,
                articlesRepository, priceGridService, settings, clock, catalogPackService);
        com.optimize.elykia.inventory.domain.CatalogPack catalog = new com.optimize.elykia.inventory.domain.CatalogPack();
        catalog.setId(501L);
        catalog.setCode("PACK-FAM");
        catalog.setCurrentVersionId(601L);
        org.mockito.Mockito.lenient().when(catalogPackService.ensureForTontineOffer(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyBoolean()))
                .thenReturn(catalog);
        org.mockito.Mockito.lenient().when(packRepository.existsByTontineSessionIdAndCatalogPackIdAndStatusNot(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(false);
    }

    private static Articles article(Long id, String name, double sell, double cost) {
        Articles a = new Articles();
        a.setId(id);
        a.setName(name);
        a.setSellingPrice(sell);
        a.setCreditSalePrice(sell);
        a.setPurchasePrice(cost);
        return a;
    }

    @Test
    void createPack_rejectsLessThanTwoArticles() {
        var req = new TontinePackDtos.SavePackRequest(
                1L, "PACK-1", "Pack Solo", null, null, true, Set.of(),
                new BigDecimal("10000"), 10,
                List.of(new TontinePackDtos.PackItemRequest(1L, "UNIT", null, 1, 2)));
        assertThrows(CustomValidationException.class, () -> service.createPack(req));
    }

    @Test
    void createPack_computesProrataDiscountMarginAndMasksFinancialsWhenRequested() {
        when(sessionRepository.existsById(1L)).thenReturn(true);
        when(packRepository.existsByTontineSessionIdAndCodeIgnoreCaseAndStatusNot(1L, "PACK-FAM", TontinePackStatus.ARCHIVED)).thenReturn(false);
        when(articlesRepository.findById(10L)).thenReturn(Optional.of(article(10L, "Riz 25kg", 20000, 15000)));
        when(articlesRepository.findById(11L)).thenReturn(Optional.of(article(11L, "Huile 5L", 10000, 7000)));
        when(priceGridService.findPrice(any(), any())).thenReturn(Optional.empty());
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("200"));
        when(packRepository.save(any(TontinePack.class))).thenAnswer(inv -> {
            TontinePack p = inv.getArgument(0);
            p.setId(99L);
            return p;
        });

        var req = new TontinePackDtos.SavePackRequest(
                1L, "pack-fam", "Pack Famille", "Essentiels", null, true, Set.of(),
                new BigDecimal("27000"), 50,
                List.of(
                        new TontinePackDtos.PackItemRequest(10L, "UNIT", null, 1, 1),
                        new TontinePackDtos.PackItemRequest(11L, "UNIT", null, 1, 1)));

        TontinePackDtos.PackView view = service.createPack(req);

        assertEquals("PACK-FAM", view.code());
        assertEquals(new BigDecimal("30000.00"), view.retailValue());
        assertEquals(new BigDecimal("27000.00"), view.packPrice());
        assertEquals(new BigDecimal("3000.00"), view.discountAmount());
        assertEquals(new BigDecimal("22000.00"), view.estimatedCost());
        assertEquals(new BigDecimal("5000.00"), view.estimatedMargin());
        BigDecimal allocatedSum = view.items().stream()
                .map(TontinePackDtos.PackItemView::allocatedLineAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, view.packPrice().compareTo(allocatedSum));

        // RG-48 : masquage strict hors ROLE_TONTINE_PACK_MANAGE
        TontinePack saved = new TontinePack();
        saved.setId(99L);
        saved.setTontineSessionId(1L);
        saved.setCode("PACK-FAM");
        saved.setName("Pack Famille");
        saved.setRetailValue(new BigDecimal("30000.00"));
        saved.setPackPrice(new BigDecimal("27000.00"));
        saved.setEstimatedCost(new BigDecimal("22000.00"));
        saved.setEstimatedMargin(new BigDecimal("5000.00"));
        TontinePackDtos.PackView publicView = service.toView(saved, false);
        assertNull(publicView.estimatedCost());
        assertNull(publicView.estimatedMargin());
    }

    @Test
    void createPack_rejectsVariantWithAnotherTontinePrice() {
        stubVariantArticles(21000);

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.createPack(variantRequest()));

        assertTrue(error.getMessage().contains("Poste « Riz »"), error.getMessage());
    }

    @Test
    void createPack_freezesSlotVariantsAndPricesOnDefaultArticle() {
        stubVariantArticles(20000);
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("200"));
        when(packRepository.save(any(TontinePack.class))).thenAnswer(inv -> inv.getArgument(0));

        TontinePackDtos.PackView view = service.createPack(variantRequest());

        TontinePackDtos.PackItemView rice = view.items().get(0);
        assertEquals("Riz", rice.slotLabel());
        assertTrue(rice.customizable());
        assertEquals(List.of(10L, 12L),
                rice.variants().stream().map(TontinePackDtos.PackVariantView::articleId).toList());
        assertEquals(new BigDecimal("30000.00"), view.retailValue());
        assertEquals(1, view.items().get(1).variants().size());
        assertEquals(false, view.items().get(1).customizable());
    }

    @Test
    void publishPack_rejectsVariantPriceThatDivergedSinceTheDraft() {
        stubVariantArticles(20000);
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("200"));
        List<TontinePack> saved = new java.util.ArrayList<>();
        when(packRepository.save(any(TontinePack.class))).thenAnswer(inv -> {
            saved.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        service.createPack(variantRequest());
        TontinePack draft = saved.get(0);
        draft.setId(99L);
        draft.setCatalogPackVersionId(null);
        when(packRepository.findById(99L)).thenReturn(Optional.of(draft));
        when(articlesRepository.findById(12L)).thenReturn(Optional.of(article(12L, "Riz local", 22000, 15000)));

        assertThrows(CustomValidationException.class, () -> service.publishPack(99L));
    }

    private void stubVariantArticles(double variantPrice) {
        org.mockito.Mockito.lenient().when(sessionRepository.existsById(1L)).thenReturn(true);
        org.mockito.Mockito.lenient().when(articlesRepository.findById(10L)).thenReturn(Optional.of(article(10L, "Rizizia", 20000, 15000)));
        org.mockito.Mockito.lenient().when(articlesRepository.findById(11L))
                .thenReturn(Optional.of(article(11L, "Huile 5L", 10000, 7000)));
        org.mockito.Mockito.lenient().when(articlesRepository.findById(12L))
                .thenReturn(Optional.of(article(12L, "Riz local", variantPrice, 15000)));
        org.mockito.Mockito.lenient().when(priceGridService.findPrice(any(), any())).thenReturn(Optional.empty());
    }

    private static TontinePackDtos.SavePackRequest variantRequest() {
        return new TontinePackDtos.SavePackRequest(
                1L, "pack-fam", "Pack Famille", null, null, true, Set.of(), new BigDecimal("27000"), null,
                List.of(
                        new TontinePackDtos.PackItemRequest(10L, "UNIT", null, 1, 1, "Riz", List.of(12L)),
                        new TontinePackDtos.PackItemRequest(11L, "UNIT", null, 1, 1)));
    }

    @Test
    void deleteOrArchivePack_blocksWhenMembersEnrolled() {
        TontinePack pack = new TontinePack();
        pack.setId(5L);
        pack.setEnrolledCount(3);
        pack.setStatus(TontinePackStatus.PUBLISHED);
        when(packRepository.findById(5L)).thenReturn(Optional.of(pack));

        assertThrows(CustomValidationException.class, () -> service.deleteOrArchivePack(5L));
    }

    @Test
    void listPublishedShowcase_returnsPublicFieldsOnly() {
        com.optimize.elykia.tontine.domain.TontineSession session = new com.optimize.elykia.tontine.domain.TontineSession();
        session.setId(7L);
        when(sessionRepository.findFirstByStatusOrderByYearDesc(
                com.optimize.elykia.tontine.domain.TontineSessionStatus.ACTIVE))
                .thenReturn(Optional.of(session));

        TontinePack pack = new TontinePack();
        pack.setId(3L);
        pack.setName("Pack Famille");
        pack.setDescription("Pour la maison");
        pack.setImageObjectKey("packs/famille.jpg");
        pack.setEstimatedCost(new BigDecimal("12000"));
        pack.setEstimatedMargin(new BigDecimal("3000"));
        pack.setPackPrice(new BigDecimal("27000"));
        when(packRepository.findByTontineSessionIdAndStatusOrderByPackPriceAsc(7L, TontinePackStatus.PUBLISHED))
                .thenReturn(List.of(pack));

        var showcase = service.listPublishedShowcase();
        assertEquals(1, showcase.size());
        assertEquals("Pack Famille", showcase.get(0).name());
        assertEquals("Pour la maison", showcase.get(0).description());
        assertEquals("packs/famille.jpg", showcase.get(0).imageObjectKey());
    }

    @Test
    void listPublishedShowcase_emptyWhenNoActiveSession() {
        when(sessionRepository.findFirstByStatusOrderByYearDesc(
                com.optimize.elykia.tontine.domain.TontineSessionStatus.ACTIVE))
                .thenReturn(Optional.empty());
        assertTrue(service.listPublishedShowcase().isEmpty());
    }
}
