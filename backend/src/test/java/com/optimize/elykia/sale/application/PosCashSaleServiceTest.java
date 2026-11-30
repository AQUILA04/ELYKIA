package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.finance.api.CashSalesRegisterPort;
import com.optimize.elykia.inventory.api.WarehouseStockPort;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.SaleChannel;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.PosCashSaleRequest;
import com.optimize.elykia.sale.web.dto.PosCashSaleResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PosCashSaleServiceTest {

    @Mock private CreditRepository creditRepository;
    @Mock private ClientService clientService;
    @Mock private ArticlesService articlesService;
    @Mock private CreditArticlesService creditArticlesService;
    @Mock private UserService userService;
    @Mock private CashSalesRegisterPort cashSalesRegisterPort;
    @Mock private WarehouseStockPort warehouseStockPort;

    private PosCashSaleService service;

    @BeforeEach
    void setUp() {
        AgencyContext.setCurrentAgencyId(4L);
        User cashier = new User("Awa", "Caisse", "F", "awa@elykia.test", "77000000", "cashier", "secret1");
        when(userService.getCurrentUser()).thenReturn(cashier);
        service = new PosCashSaleService(
                creditRepository, clientService, articlesService, creditArticlesService, userService, cashSalesRegisterPort);
        service.setWarehouseStockPort(warehouseStockPort);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void sell_walkIn_reservesWarehouseAndSplitsPaymentsWithoutCommercialRequest() {
        Articles article = new Articles();
        article.setId(5L);
        article.setName("Savon");
        article.setSellingPrice(1000);
        article.setPurchasePrice(400);
        when(articlesService.getById(5L)).thenReturn(article);
        when(creditRepository.existsByAuthenticityCode(anyString())).thenReturn(false);
        when(creditRepository.saveAndFlush(any(Credit.class))).thenAnswer(invocation -> {
            Credit saved = invocation.getArgument(0);
            saved.setId(99L);
            return saved;
        });

        PosCashSaleRequest request = new PosCashSaleRequest(
                null,
                "Client comptoir",
                "77001122",
                200.0,
                List.of(new PosCashSaleRequest.Line(5L, 2)),
                List.of(
                        new PosCashSaleRequest.Payment("CASH", 1000.0, null),
                        new PosCashSaleRequest.Payment("MOBILE_MONEY", 800.0, "MM-88")));

        PosCashSaleResponse response = service.sell(request);

        assertEquals(99L, response.id());
        assertEquals(1800.0, response.totalAmount());
        assertEquals("Client comptoir", response.clientName());
        assertTrue(response.reference().startsWith("CSH-"));
        assertTrue(response.authenticityCode().startsWith("ELY-"));

        ArgumentCaptor<Credit> creditCaptor = ArgumentCaptor.forClass(Credit.class);
        verify(creditRepository).saveAndFlush(creditCaptor.capture());
        Credit saved = creditCaptor.getValue();
        assertEquals(SaleChannel.CASH_DESK, saved.getSaleChannel());
        assertEquals(200.0, saved.getDiscountAmount());
        verify(warehouseStockPort).reserveStock(
                eq(4L), eq(5L), eq(WarehouseReservationType.CASH_SALE), eq(99L),
                anyString(), eq("Client comptoir"), eq(2), eq(true), eq("cashier"));
        verify(cashSalesRegisterPort).recordPosPayments(
                eq(99L), anyString(), eq(null), eq("Client comptoir"), eq(null),
                any(), eq(4L), any());
    }

    @Test
    void sell_rejectsPaymentThatDoesNotCoverTheNet() {
        Articles article = new Articles();
        article.setId(5L);
        article.setSellingPrice(1000);
        article.setPurchasePrice(400);
        when(articlesService.getById(5L)).thenReturn(article);

        PosCashSaleRequest request = new PosCashSaleRequest(
                null, "Awa", null, 0.0,
                List.of(new PosCashSaleRequest.Line(5L, 1)),
                List.of(new PosCashSaleRequest.Payment("CASH", 100.0, null)));

        assertThrows(CustomValidationException.class, () -> service.sell(request));
    }

    @Test
    void sell_requiresABuyerNameWhenNoClientFile() {
        PosCashSaleRequest request = new PosCashSaleRequest(
                null, "  ", null, 0.0,
                List.of(new PosCashSaleRequest.Line(5L, 1)),
                List.of(new PosCashSaleRequest.Payment("CASH", 1000.0, null)));
        assertThrows(CustomValidationException.class, () -> service.sell(request));
    }
}
