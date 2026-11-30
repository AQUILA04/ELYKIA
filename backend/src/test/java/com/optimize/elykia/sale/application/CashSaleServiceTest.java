package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.finance.api.CashSalesRegisterPort;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.CreditDto;
import com.optimize.elykia.sale.web.dto.CreditRespDto;
import com.optimize.elykia.sale.web.mapper.CreditMapper;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.monitoring.BusinessMetricsPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CashSaleServiceTest {

    @Mock private CreditRepository creditRepository;
    @Mock private CreditMapper creditMapper;
    @Mock private ClientService clientService;
    @Mock private ArticlesService articlesService;
    @Mock private CreditArticlesService creditArticlesService;
    @Mock private BusinessMetricsPublisher metricsPublisher;
    @Mock private CashSalesRegisterPort cashSalesRegisterPort;
    @Mock private StockRequestService stockRequestService;
    @Mock private com.optimize.elykia.sale.api.CreditRecoveryUseCase creditRecoveryUseCase;
    @Mock private com.optimize.elykia.inventory.api.WarehouseStockPort warehouseStockPort;

    private CashSaleService service;

    @BeforeEach
    void setUp() {
        service = new CashSaleService(
                creditRepository,
                creditMapper,
                clientService,
                articlesService,
                creditArticlesService,
                Optional.empty(),
                Optional.of(metricsPublisher),
                stockRequestService,
                creditRecoveryUseCase);
        service.setWarehouseStockPort(warehouseStockPort);
        service.setCashSalesRegisterPort(cashSalesRegisterPort);
    }

    @Test
    void createCashSale_isRefusedInFavourOfThePointOfSale() {
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.createCashSale(new CreditDto()));
        assertTrue(error.getMessage().contains("point de vente"));
    }

    @Test
    void updateCashSale_alwaysRejectsModification() {
        assertThrows(CustomValidationException.class, () -> service.updateCashSale(new CreditDto(), 1L));
    }

    @Test
    void settleCashSaleOnDelivery_closesSaleWithoutTouchingCommercialStock() {
        Articles article = new Articles(7L);
        article.setName("Huile");
        article.setSellingPrice(2_500.0);
        CreditArticles line = new CreditArticles();
        line.setId(30L);
        line.setArticles(article);
        line.setQuantity(2);
        line.setUnitPrice(2_500.0);

        Credit sale = Credit.newCashSale(new Client(), "COM001", null, Set.of(line), LocalDate.now());
        sale.setId(50L);
        sale.setReference("CSH-50");
        when(creditRepository.findById(50L)).thenReturn(Optional.of(sale));

        service.settleCashSaleOnDelivery(50L);

        assertEquals(CreditStatus.SETTLED, sale.getStatus());
        assertFalse(sale.isPendingWarehouseDelivery());
        verify(creditRepository).saveAndFlush(sale);
        verify(metricsPublisher).creditSettled("COM001");
    }

    @Test
    void settleCashSaleOnDelivery_rejectsSaleNotPendingDelivery() {
        Credit sale = new Credit();
        sale.setId(51L);
        sale.setType(OperationType.CASH);
        sale.setPendingWarehouseDelivery(false);
        when(creditRepository.findById(51L)).thenReturn(Optional.of(sale));

        assertThrows(CustomValidationException.class, () -> service.settleCashSaleOnDelivery(51L));
    }

    @Test
    void cancelPendingCashSale_releasesReservationAndCancelsLinkedArtifacts() {
        Articles article = new Articles(8L);
        CreditArticles line = new CreditArticles();
        line.setArticles(article);
        line.setQuantity(3);
        line.setUnitPrice(1_000.0);

        Credit sale = Credit.newCashSale(new Client(), "COM002", null, Set.of(line), LocalDate.now());
        sale.setId(60L);
        when(creditRepository.findById(60L)).thenReturn(Optional.of(sale));

        service.cancelPendingCashSale(60L);

        assertEquals(CreditStatus.CANCELLED, sale.getStatus());
        assertFalse(sale.isPendingWarehouseDelivery());
        assertNull(sale.getEffectiveEndDate());
        verify(warehouseStockPort).releaseReservationsForReference(
                eq(com.optimize.elykia.inventory.domain.WarehouseReservationType.CASH_SALE), eq(60L), any());
        verify(stockRequestService).cancelLinkedCashSaleRequest(60L);
        verify(creditRecoveryUseCase).reverseCollectionsForCancelledCashSale(sale);
        verify(creditRepository).saveAndFlush(sale);
    }

    @Test
    void cancelPendingCashSale_rejectsNonPendingOrCreditSale() {
        Credit credit = new Credit();
        credit.setId(61L);
        credit.setType(OperationType.CREDIT);
        credit.setStatus(CreditStatus.VALIDATED);
        when(creditRepository.findById(61L)).thenReturn(Optional.of(credit));

        assertThrows(CustomValidationException.class, () -> service.cancelPendingCashSale(61L));
    }
}
