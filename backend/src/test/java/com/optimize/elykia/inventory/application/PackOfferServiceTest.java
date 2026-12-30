package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.inventory.api.PackTontineReferencePrice;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.PackOfferRepository;
import com.optimize.elykia.inventory.web.dto.PackOfferDtos;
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
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PackOfferServiceTest {

    @Mock private PackOfferRepository offerRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private CatalogPackService catalogPackService;
    @Mock private PackTontineReferencePrice tontinePrice;

    private PackOfferService service;
    private CatalogPack catalog;

    @BeforeEach
    void setUp() {
        service = new PackOfferService(offerRepository, articlesRepository, catalogPackService, tontinePrice,
                Clock.fixed(Instant.parse("2027-01-10T09:00:00Z"), ZoneOffset.UTC));
        catalog = new CatalogPack();
        catalog.setId(5L);
        catalog.setStatus(CatalogPackStatus.ACTIVE);
        catalog.setUsages(new HashSet<>(Set.of(CatalogPackUsage.CREDIT, CatalogPackUsage.CASH)));
        CatalogPackVersion version = new CatalogPackVersion();
        version.setId(6L);
        version.getItems().add(item(10L, 1));
        version.getItems().add(item(11L, 2));
        when(catalogPackService.requirePack(5L)).thenReturn(catalog);
        when(catalogPackService.requireCurrentVersion(catalog)).thenReturn(version);
        when(articlesRepository.findById(10L)).thenReturn(Optional.of(article(10L, 20000, 24000)));
        when(articlesRepository.findById(11L)).thenReturn(Optional.of(article(11L, 3000, 3500)));
    }

    private static CatalogPackItem item(long articleId, int quantity) {
        CatalogPackItem item = new CatalogPackItem();
        item.setArticleId(articleId);
        item.setQuantity(quantity);
        return item;
    }

    private static Articles article(long id, double cash, double credit) {
        Articles article = new Articles();
        article.setId(id);
        article.setName("A" + id);
        article.setSellingPrice(cash);
        article.setCreditSalePrice(credit);
        return article;
    }

    private static PackOfferDtos.SaveRequest request(PackOperation operation, String price) {
        return new PackOfferDtos.SaveRequest(5L, operation, null, null, null, new BigDecimal(price));
    }

    @Test
    void creditAndCashAllocationsUseTheirOwnReferencePriceAndSumToThePackPrice() {
        for (PackOperation operation : new PackOperation[]{PackOperation.CREDIT, PackOperation.CASH}) {
            var allocation = service.allocate(5L, operation, new BigDecimal("25001"), null);
            BigDecimal sum = allocation.lines().stream()
                    .map(PackOfferDtos.AllocationLine::allocatedAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, sum.compareTo(new BigDecimal("25001")));
            assertEquals(0, allocation.referenceValue()
                    .compareTo(new BigDecimal(operation == PackOperation.CREDIT ? "31000" : "26000")));
        }
        verifyNoInteractions(offerRepository);
    }

    @Test
    void publishingACreditOfferIsAlwaysRefused() {
        when(offerRepository.existsById(1L)).thenReturn(true);
        assertThrows(CustomValidationException.class, () -> service.publish(1L));
        verify(offerRepository, never()).save(any());
    }

    @Test
    void unusedOperationTontineAndZeroPriceAreRefused() {
        catalog.setUsages(new HashSet<>(Set.of(CatalogPackUsage.TONTINE)));
        assertThrows(CustomValidationException.class,
                () -> service.createDraft(request(PackOperation.CREDIT, "25000"), null));
        assertThrows(CustomValidationException.class,
                () -> service.createDraft(request(PackOperation.TONTINE, "25000"), null));
        assertThrows(CustomValidationException.class,
                () -> service.createDraft(request(PackOperation.CASH, "0"), null));
        verify(offerRepository, never()).save(any());
    }

    @Test
    void anotherAgencyCannotBeTargeted() {
        assertThrows(CustomValidationException.class,
                () -> service.createDraft(request(PackOperation.CASH, "25000"), 3L));
    }

    @Test
    void sameScopeIsNotCreatedTwice() {
        when(offerRepository.existsSameScope(6L, PackOperation.CASH, null, null)).thenReturn(true);
        assertThrows(CustomValidationException.class,
                () -> service.createDraft(request(PackOperation.CASH, "25000"), null));
    }
}
