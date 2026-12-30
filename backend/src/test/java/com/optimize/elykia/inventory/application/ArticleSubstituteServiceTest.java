package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.inventory.api.WarehouseStockPort;
import com.optimize.elykia.inventory.domain.ArticleSubstitute;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleSubstituteRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.spi.CommercialSubstituteAvailabilityPort;
import com.optimize.elykia.inventory.web.dto.ArticleSubstituteDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

class ArticleSubstituteServiceTest {

    private ArticleSubstituteRepository substituteRepository;
    private ArticlesRepository articlesRepository;
    private WarehouseStockPort warehouseStockPort;
    private CommercialSubstituteAvailabilityPort commercialPort;
    private ArticleSubstituteService service;

    @BeforeEach
    void setUp() {
        substituteRepository = mock(ArticleSubstituteRepository.class);
        articlesRepository = mock(ArticlesRepository.class);
        warehouseStockPort = mock(WarehouseStockPort.class);
        commercialPort = mock(CommercialSubstituteAvailabilityPort.class);
        service = new ArticleSubstituteService(substituteRepository, articlesRepository, warehouseStockPort);
        service.setCommercialAvailabilityPort(commercialPort);
        AgencyContext.setCurrentAgencyId(1L);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void replaceSubstitutes_rejectsDifferentArticleType() {
        Articles rice = article(1L, "RIZ", "Riz 25kg", 15000.0, 17000.0);
        Articles oil = article(2L, "HUILE", "Huile 5L", 8000.0, 9000.0);
        when(articlesRepository.findById(1L)).thenReturn(Optional.of(rice));
        when(articlesRepository.findById(2L)).thenReturn(Optional.of(oil));

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service.replaceSubstitutes(1L, List.of(2L)));
        assertTrue(ex.getMessage().contains("même type"));
        verify(substituteRepository, never()).saveAllAndFlush(anyList());
    }

    @Test
    void replaceSubstitutes_rejectsSelfReference() {
        Articles rice = article(1L, "RIZ", "Riz 25kg", 15000.0, 17000.0);
        when(articlesRepository.findById(1L)).thenReturn(Optional.of(rice));

        assertThrows(CustomValidationException.class,
                () -> service.replaceSubstitutes(1L, List.of(1L)));
    }

    @Test
    void findAvailableSubstitutes_warehouseChannel_excludesOutOfStockAndKeepsOwnPrices() {
        Articles riceA = article(1L, "RIZ", "Riz A", 15000.0, 17000.0);
        Articles riceB = article(2L, "riz ", "Riz B", 16000.0, 18500.0);
        Articles riceC = article(3L, "RIZ", "Riz C", 14000.0, 16000.0);
        Articles riceZero = article(4L, "RIZ", "Riz Rupture", 15500.0, 17500.0);

        when(articlesRepository.findById(1L)).thenReturn(Optional.of(riceA));
        when(substituteRepository.findByArticleIdOrdered(1L)).thenReturn(List.of(
                new ArticleSubstitute(riceA, riceB, 0),
                new ArticleSubstitute(riceA, riceZero, 1),
                new ArticleSubstitute(riceA, riceC, 2)
        ));
        when(warehouseStockPort.getAvailableQuantity(1L, 2L)).thenReturn(5);
        when(warehouseStockPort.getAvailableQuantity(1L, 4L)).thenReturn(0);
        when(warehouseStockPort.getAvailableQuantity(1L, 3L)).thenReturn(2);

        List<ArticleSubstituteDto> result = service.findAvailableSubstitutes(1L, "WAREHOUSE", null, 3);

        assertEquals(2, result.size());
        assertEquals(2L, result.get(0).articleId());
        assertEquals(18500.0, result.get(0).creditSalePrice());
        assertTrue(result.get(0).coversRequestedQuantity());
        assertEquals(3L, result.get(1).articleId());
        assertEquals(16000.0, result.get(1).creditSalePrice());
        assertFalse(result.get(1).coversRequestedQuantity());
    }

    @Test
    void findAvailableSubstitutes_requestedAgencyWinsOverWorkingAgency() {
        Articles riceA = article(1L, "RIZ", "Riz A", 15000.0, 17000.0);
        Articles riceB = article(2L, "RIZ", "Riz B", 16000.0, 18500.0);
        when(articlesRepository.findById(1L)).thenReturn(Optional.of(riceA));
        when(substituteRepository.findByArticleIdOrdered(1L))
                .thenReturn(List.of(new ArticleSubstitute(riceA, riceB, 0)));
        when(warehouseStockPort.getAvailableQuantity(7L, 2L)).thenReturn(4);

        List<ArticleSubstituteDto> result = service.findAvailableSubstitutes(1L, "WAREHOUSE", null, 1, 7L);

        assertEquals(1, result.size());
        assertEquals(4, result.get(0).availableQuantity());
        assertNull(result.get(0).withoutPurchasePrice().purchasePrice());
    }

    @Test
    void findAvailableSubstitutes_commercialChannel_readsCommercialStockNotWarehouse() {
        Articles riceA = article(1L, "RIZ", "Riz A", 15000.0, 17000.0);
        Articles riceB = article(2L, "RIZ", "Riz B", 16000.0, 18500.0);

        when(articlesRepository.findById(1L)).thenReturn(Optional.of(riceA));
        when(substituteRepository.findByArticleIdOrdered(1L)).thenReturn(List.of(
                new ArticleSubstitute(riceA, riceB, 0)
        ));
        when(commercialPort.availableForSale("com001", 2L, "CREDIT")).thenReturn(4);

        List<ArticleSubstituteDto> result = service.findAvailableSubstitutes(1L, "CREDIT", "com001", 2);

        assertEquals(1, result.size());
        assertEquals(4, result.get(0).availableQuantity());
        verify(warehouseStockPort, never()).getAvailableQuantity(any(), eq(2L));
    }

    @Test
    void assertTypeChangeCompatible_blocksWhenSubstitutesExist() {
        when(substituteRepository.existsByArticle_IdOrSubstituteArticle_Id(1L, 1L)).thenReturn(true);

        assertThrows(CustomValidationException.class,
                () -> service.assertTypeChangeCompatible(1L, "RIZ", "HUILE"));
    }

    private static Articles article(Long id, String type, String name, double sellingPrice, double creditPrice) {
        Articles a = new Articles();
        a.setId(id);
        a.setType(type);
        a.setName(name);
        a.setSellingPrice(sellingPrice);
        a.setCreditSalePrice(creditPrice);
        a.setPurchasePrice(sellingPrice * 0.8);
        a.setState(State.ENABLED);
        return a;
    }
}
