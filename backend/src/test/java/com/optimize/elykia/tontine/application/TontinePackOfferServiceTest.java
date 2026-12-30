package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.application.CatalogPackService;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackHistoryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TontinePackOfferServiceTest {

    private static final long SESSION = 1L;
    private static final long NEXT_SESSION = 2L;
    private static final long CATALOG = 501L;

    @Mock private TontinePackRepository packRepository;
    @Mock private TontinePackHistoryRepository historyRepository;
    @Mock private TontineSessionRepository sessionRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private TontinePriceGridService priceGridService;
    @Mock private TontineSettings settings;
    @Mock private CatalogPackService catalogPackService;

    private TontinePackOfferService service;
    private CatalogPack catalog;
    private CatalogPackVersion version;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneOffset.UTC);
        TontinePackCatalogService packService = new TontinePackCatalogService(
                packRepository, historyRepository, sessionRepository,
                articlesRepository, priceGridService, settings, clock, catalogPackService);
        service = new TontinePackOfferService(packRepository, sessionRepository, articlesRepository,
                catalogPackService, packService, settings, clock);

        catalog = new CatalogPack();
        catalog.setId(CATALOG);
        catalog.setCode("PACK-FAM");
        catalog.setName("Pack Famille");
        catalog.setStatus(CatalogPackStatus.ACTIVE);
        catalog.setCurrentVersionId(601L);
        catalog.setUsages(new HashSet<>(Set.of(CatalogPackUsage.TONTINE)));
        version = new CatalogPackVersion();
        version.setId(601L);
        version.setVersionNumber(1);
        version.getItems().add(item(10L, "Riz", 1));
        version.getItems().add(item(11L, "Huile", 1));

        when(catalogPackService.requirePack(CATALOG)).thenReturn(catalog);
        when(catalogPackService.requireCurrentVersion(catalog)).thenReturn(version);
        when(articlesRepository.findById(10L)).thenReturn(Optional.of(article(10L, "Riz", 30000)));
        when(articlesRepository.findById(11L)).thenReturn(Optional.of(article(11L, "Huile", 10000)));
        when(priceGridService.findPrice(any(), any())).thenReturn(Optional.empty());
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("100"));
        when(sessionRepository.findById(SESSION)).thenReturn(Optional.of(session(SESSION, TontineSessionStatus.ACTIVE)));
        when(sessionRepository.findById(NEXT_SESSION))
                .thenReturn(Optional.of(session(NEXT_SESSION, TontineSessionStatus.ACTIVE)));
        when(packRepository.save(any(TontinePack.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static CatalogPackItem item(Long articleId, String name, int quantity) {
        CatalogPackItem item = new CatalogPackItem();
        item.setArticleId(articleId);
        item.setArticleName(name);
        item.setSalePackMode("UNIT");
        item.setUnitsPerPack(1);
        item.setQuantity(quantity);
        return item;
    }

    private static Articles article(Long id, String name, double price) {
        Articles a = new Articles();
        a.setId(id);
        a.setName(name);
        a.setSellingPrice(price);
        a.setCreditSalePrice(price);
        a.setPurchasePrice(price / 2);
        return a;
    }

    private static TontineSession session(long id, TontineSessionStatus status) {
        TontineSession s = new TontineSession();
        s.setId(id);
        s.setStatus(status);
        s.setStartDate(LocalDate.of(2027, 1, 1));
        s.setEndDate(LocalDate.of(2027, 11, 30));
        return s;
    }

    private static TontinePackDtos.SaveOfferRequest request(String price, String stake) {
        return new TontinePackDtos.SaveOfferRequest(SESSION, CATALOG, new BigDecimal(price),
                stake == null ? null : new BigDecimal(stake), true, Set.of(), null, null, null);
    }

    @Test
    void proposedStakeIsRoundedUpToTheNextHundred() {
        assertEquals(new BigDecimal("100.00"), TontinePackAllocator.computeAssociatedDailyStake(
                new BigDecimal("30000"), new BigDecimal("100")));
        assertEquals(new BigDecimal("200.00"), TontinePackAllocator.computeAssociatedDailyStake(
                new BigDecimal("30100"), new BigDecimal("100")));
    }

    @Test
    void offerCopiesTheCatalogCompositionAndTakesTheProposedStake() {
        TontinePackDtos.PackView view = service.createOffer(request("30100", null));

        assertEquals("PACK-FAM", view.code());
        assertEquals(2, view.items().size());
        assertEquals(601L, view.catalogPackVersionId());
        assertEquals(new BigDecimal("200.00"), view.associatedDailyStake());
    }

    @Test
    void stakeBelowTheProposalOrOffStepIsRefused() {
        assertThrows(CustomValidationException.class, () -> service.createOffer(request("30100", "100")));
        assertThrows(CustomValidationException.class, () -> service.createOffer(request("30100", "250")));
        verify(packRepository, never()).save(any());
    }

    @Test
    void zeroPriceIsRefused() {
        assertThrows(CustomValidationException.class, () -> service.createOffer(request("0", null)));
    }

    @Test
    void draftOrNonTontineCatalogPackCannotBeOffered() {
        catalog.setStatus(CatalogPackStatus.DRAFT);
        assertThrows(CustomValidationException.class, () -> service.createOffer(request("30000", null)));
        catalog.setStatus(CatalogPackStatus.ACTIVE);
        catalog.setUsages(new HashSet<>(Set.of(CatalogPackUsage.CASH)));
        assertThrows(CustomValidationException.class, () -> service.createOffer(request("30000", null)));
    }

    @Test
    void sameCatalogPackIsNotOfferedTwiceInOneEdition() {
        when(packRepository.existsByTontineSessionIdAndCatalogPackIdAndStatusNot(
                SESSION, CATALOG, TontinePackStatus.ARCHIVED)).thenReturn(true);
        assertThrows(CustomValidationException.class, () -> service.createOffer(request("30000", null)));
    }

    @Test
    void closedEditionRefusesNewOffers() {
        when(sessionRepository.findById(SESSION)).thenReturn(Optional.of(session(SESSION, TontineSessionStatus.CLOSED)));
        assertThrows(CustomValidationException.class, () -> service.createOffer(request("30000", null)));
    }

    @Test
    void enrollmentWindowOutsideTheEditionIsRefused() {
        var request = new TontinePackDtos.SaveOfferRequest(SESSION, CATALOG, new BigDecimal("30000"), null, true,
                Set.of(), null, LocalDate.of(2026, 12, 1), null);
        assertThrows(CustomValidationException.class, () -> service.createOffer(request));
    }

    @Test
    void publishingKeepsTheVersionOfTheDraftEvenWhenTheCatalogMovedOn() {
        TontinePack draft = draftOffer("200.00");
        catalog.setCurrentVersionId(602L);
        TontinePackCatalogService packService = new TontinePackCatalogService(
                packRepository, historyRepository, sessionRepository, articlesRepository,
                priceGridService, settings, Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneOffset.UTC),
                catalogPackService);
        when(packRepository.findById(9L)).thenReturn(Optional.of(draft));

        var view = packService.publishPack(9L);

        assertEquals(TontinePackStatus.PUBLISHED, view.status());
        assertEquals(601L, view.catalogPackVersionId());
        verify(catalogPackService, never()).syncFromTontineOffer(any(), any(), any(), any(), any(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void publishingAStakeThatDoesNotCoverThePriceIsRefused() {
        TontinePack draft = draftOffer("100.00");
        TontinePackCatalogService packService = new TontinePackCatalogService(
                packRepository, historyRepository, sessionRepository, articlesRepository,
                priceGridService, settings, Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneOffset.UTC),
                catalogPackService);
        when(packRepository.findById(9L)).thenReturn(Optional.of(draft));

        assertThrows(CustomValidationException.class, () -> packService.publishPack(9L));
        assertEquals(TontinePackStatus.DRAFT, draft.getStatus());
    }

    private TontinePack draftOffer(String stake) {
        TontinePack draft = new TontinePack();
        draft.setId(9L);
        draft.setTontineSessionId(SESSION);
        draft.setCatalogPackId(CATALOG);
        draft.setCatalogPackVersionId(601L);
        draft.setCode("PACK-FAM");
        draft.setName("Pack Famille");
        draft.setStatus(TontinePackStatus.DRAFT);
        draft.setPackPrice(new BigDecimal("40000.00"));
        draft.setAssociatedDailyStake(new BigDecimal(stake));
        for (long articleId : new long[]{10L, 11L}) {
            TontinePackItem item = new TontinePackItem();
            item.setArticleId(articleId);
            item.setQuantity(1);
            item.setEstimatedUnitCost(BigDecimal.ZERO);
            draft.getItems().add(item);
        }
        return draft;
    }

    @Test
    void publishedOfferIsFrozen() {
        TontinePack published = new TontinePack();
        published.setId(9L);
        published.setStatus(TontinePackStatus.PUBLISHED);
        when(packRepository.findById(9L)).thenReturn(Optional.of(published));
        assertThrows(CustomValidationException.class, () -> service.updateOffer(9L, request("30000", null)));
    }

    @Test
    void carryOverCreatesDraftsAtCurrentPricesAndLeavesTheSourceUntouched() {
        TontinePack source = new TontinePack();
        source.setId(7L);
        source.setTontineSessionId(SESSION);
        source.setCatalogPackId(CATALOG);
        source.setCatalogPackVersionId(600L);
        source.setCode("PACK-FAM");
        source.setName("Pack Famille");
        source.setStatus(TontinePackStatus.PUBLISHED);
        source.setPackPrice(new BigDecimal("45000.00"));
        source.setAssociatedDailyStake(new BigDecimal("200.00"));
        source.setQuota(30);
        when(packRepository.findByTontineSessionIdOrderByPackPriceAsc(SESSION)).thenReturn(List.of(source));

        var result = service.carryOver(new TontinePackDtos.CarryOverRequest(SESSION, NEXT_SESSION));

        assertEquals(1, result.created().size());
        var offer = result.created().getFirst();
        assertEquals(TontinePackStatus.DRAFT, offer.status());
        assertEquals(new BigDecimal("40000.00"), offer.packPrice());
        assertEquals(601L, offer.catalogPackVersionId());
        assertEquals(30, offer.quota());
        assertEquals(new BigDecimal("45000.00"), source.getPackPrice());
    }

    @Test
    void carryOverReportsOffersItCannotRepeat() {
        catalog.setStatus(CatalogPackStatus.ARCHIVED);
        TontinePack source = new TontinePack();
        source.setTontineSessionId(SESSION);
        source.setCatalogPackId(CATALOG);
        source.setCode("PACK-FAM");
        source.setName("Pack Famille");
        source.setStatus(TontinePackStatus.PUBLISHED);
        when(packRepository.findByTontineSessionIdOrderByPackPriceAsc(SESSION)).thenReturn(List.of(source));

        var result = service.carryOver(new TontinePackDtos.CarryOverRequest(SESSION, NEXT_SESSION));

        assertTrue(result.created().isEmpty());
        assertEquals(1, result.skipped().size());
    }
}
