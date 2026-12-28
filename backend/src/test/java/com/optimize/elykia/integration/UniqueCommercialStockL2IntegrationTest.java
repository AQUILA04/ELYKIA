package com.optimize.elykia.integration;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.api.StockInCommand;
import com.optimize.elykia.commercialstock.domain.CommercialStockRequest;
import com.optimize.elykia.commercialstock.infrastructure.persistence.CommercialStockRequestRepository;
import com.optimize.elykia.inventory.application.WarehouseStockService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UniqueCommercialStockL2IntegrationTest extends IntegrationTestSupport {

    @Autowired private CommercialStockFacade commercialStockFacade;
    @Autowired private CommercialStockRequestFacade requestFacade;
    @Autowired private CommercialStockRequestRepository requestRepository;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private WarehouseStockService warehouseStockService;

    @Test
    void creditSalePositionsDoNotIncludeTontineStock() {
        Articles article = persistArticle("L2-CREDIT-TONTINE");
        stockIn("COM-L2", article, StockActivityType.CREDIT, 4);
        stockIn("COM-L2", article, StockActivityType.TONTINE, 9);

        var credit = commercialStockFacade.getPositions("COM-L2", StockActivityType.CREDIT, true);
        var tontine = commercialStockFacade.getPositions("COM-L2", StockActivityType.TONTINE, true);

        assertEquals(1, credit.size());
        assertEquals(4, credit.get(0).quantityOnHand());
        assertEquals(1, tontine.size());
        assertEquals(9, tontine.get(0).quantityOnHand());
        assertEquals(4, commercialStockFacade.availableQuantity("COM-L2", article.getId(), StockActivityType.CREDIT));
        assertEquals(9, commercialStockFacade.availableQuantity("COM-L2", article.getId(), StockActivityType.TONTINE));
    }

    @Test
    void disabledArticleCannotEnterAStockRequest() {
        Articles article = persistArticle("L2-DISABLED");
        article.setState(State.DISABLED);
        articlesRepository.saveAndFlush(article);

        CustomValidationException error = assertThrows(CustomValidationException.class, () ->
                requestFacade.createRequest(new CommercialStockRequestFacade.CreateRequestCommand(
                        warehouseStockService.resolveAgencyId(null),
                        "COM-L2",
                        StockActivityType.CREDIT,
                        null,
                        "disabled",
                        null,
                        null,
                        List.of(new CommercialStockRequestFacade.RequestLineInput(article.getId(), 1, 1500.0, 800.0)))));
        assertTrue(error.getMessage().contains("désactivé"));
    }

    @Test
    void clientRequestIdIsUniqueOnPostgres() {
        Articles article = persistArticle("L2-IDEMPOTENT");
        var first = requestFacade.createRequest(new CommercialStockRequestFacade.CreateRequestCommand(
                warehouseStockService.resolveAgencyId(null),
                "COM-L2",
                StockActivityType.TONTINE,
                null,
                "first",
                null,
                null,
                List.of(new CommercialStockRequestFacade.RequestLineInput(article.getId(), 2, 1500.0, 800.0)),
                "client-l2-1"));
        var replay = requestFacade.createRequest(new CommercialStockRequestFacade.CreateRequestCommand(
                warehouseStockService.resolveAgencyId(null),
                "COM-L2",
                StockActivityType.TONTINE,
                null,
                "replay",
                null,
                null,
                List.of(new CommercialStockRequestFacade.RequestLineInput(article.getId(), 2, 1500.0, 800.0)),
                "client-l2-1"));
        assertEquals(first.id(), replay.id());

        CommercialStockRequest duplicate = new CommercialStockRequest();
        duplicate.setReference("TRQ-L2-DUP");
        duplicate.setAgencyId(warehouseStockService.resolveAgencyId(null));
        duplicate.setCommercialUsername("COM-L2");
        duplicate.setActivityType(StockActivityType.TONTINE);
        duplicate.setRequestDate(LocalDate.now());
        duplicate.setClientRequestId("client-l2-1");
        duplicate.setTotalSalePrice(0.0);
        duplicate.setTotalPurchasePrice(0.0);
        assertThrows(DataIntegrityViolationException.class, () -> requestRepository.saveAndFlush(duplicate));
    }

    private Articles persistArticle(String name) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("L2");
        article.setPurchasePrice(800.0);
        article.setSellingPrice(1500.0);
        article.setCreditSalePrice(1600.0);
        article.setState(State.ENABLED);
        return articlesRepository.saveAndFlush(article);
    }

    private void stockIn(String collector, Articles article, StockActivityType activity, int quantity) {
        commercialStockFacade.stockIn(new StockInCommand(
                collector,
                article.getId(),
                activity,
                quantity,
                800.0,
                1500.0,
                CommercialStockReferenceType.STOCK_REQUEST,
                null,
                "L2-SEED",
                null,
                LocalDate.now(),
                "test"));
    }
}
