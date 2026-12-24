package com.optimize.elykia.sale.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.finance.api.CashSalesRegisterPort;
import com.optimize.elykia.inventory.api.WarehouseStockPort;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.inventory.web.dto.FifoConsumptionResult;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.SaleChannel;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.PosCashSaleRequest;
import com.optimize.elykia.sale.web.dto.PosCashSaleResponse;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PosCashSaleServiceTest {

    @Mock private CreditRepository creditRepository;
    @Mock private ClientService clientService;
    @Mock private ArticlesService articlesService;
    @Mock private CreditArticlesService creditArticlesService;
    @Mock private UserService userService;
    @Mock private CashSalesRegisterPort cashSalesRegisterPort;
    @Mock private WarehouseStockPort warehouseStockPort;
    @Mock private SaleSettings settings;

    private PosCashSaleService service;

    @BeforeEach
    void setUp() {
        AgencyContext.setCurrentAgencyId(4L);
        User cashier = new User("Awa", "Caisse", "F", "awa@elykia.test", "77000000", "cashier", "secret1");
        when(userService.getCurrentUser()).thenReturn(cashier);
        when(settings.paymentModes()).thenReturn(Set.of("CASH", "FLOOZ", "MIXX_BY_YAS"));
        when(settings.mixedPaymentAllowed()).thenReturn(true);
        when(settings.discountMaxPercent()).thenReturn(10.0);
        when(settings.allowBelowCost()).thenReturn(false);
        service = new PosCashSaleService(
                creditRepository, clientService, articlesService, creditArticlesService, userService, cashSalesRegisterPort);
        service.setWarehouseStockPort(warehouseStockPort);
        service.setSettings(settings);
        when(creditRepository.existsByAuthenticityCode(anyString())).thenReturn(false);
        when(creditRepository.saveAndFlush(any(Credit.class))).thenAnswer(invocation -> {
            Credit saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(99L);
            }
            return saved;
        });
        Articles article = new Articles();
        article.setId(5L);
        article.setName("Savon");
        article.setSellingPrice(1000);
        article.setPurchasePrice(400);
        when(articlesService.getById(5L)).thenReturn(article);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void sell_walkIn_reservesWarehouseAndSplitsPaymentsWithoutCommercial() {
        PosCashSaleResponse response = service.sell(request(0.0, null, List.of(
                new PosCashSaleRequest.Payment("CASH", 1000.0, null),
                new PosCashSaleRequest.Payment("FLOOZ", 1000.0, "FZ-88"))));

        assertEquals(99L, response.id());
        assertEquals(2000.0, response.totalAmount());
        assertTrue(response.reference().startsWith("CSH-"));
        assertTrue(response.authenticityCode().startsWith("ELY-"));
        Credit saved = savedCredit();
        assertEquals(SaleChannel.CASH_DESK, saved.getSaleChannel());
        assertNull(saved.getCollector());
        assertNull(saved.getDiscountAmount());
        verify(warehouseStockPort).reserveStock(
                eq(4L), eq(5L), eq(WarehouseReservationType.CASH_SALE), eq(99L),
                anyString(), eq("Client comptoir"), eq(2), eq(true), eq("cashier"));
        verify(cashSalesRegisterPort).recordPosPayments(
                eq(99L), anyString(), eq(null), eq("Client comptoir"), eq(null),
                any(), eq(4L), any(), eq(0.0));
    }

    @Test
    void sell_withDiscount_requiresThePermission() {
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> service.sell(request(100.0, "Client fidèle", cash(1900.0))));
        assertTrue(error.getMessage().contains("permission"));
    }

    @Test
    void sell_withDiscount_requiresAReason() {
        grant(UserPermissionConstant.CASH_SALE_DISCOUNT);
        assertThrows(CustomValidationException.class, () -> service.sell(request(100.0, " ", cash(1900.0))));
    }

    @Test
    void sell_ticketDiscount_isCarriedByTheLineAndReportedNet() {
        grant(UserPermissionConstant.CASH_SALE_DISCOUNT);

        PosCashSaleResponse response = service.sell(request(150.0, "Client fidèle", cash(1850.0)));

        assertEquals(1850.0, response.totalAmount());
        Credit saved = savedCredit();
        assertEquals(150.0, saved.getDiscountAmount());
        CreditArticles line = saved.getArticles().iterator().next();
        assertEquals(150.0, line.getDiscountAmount());
        assertEquals("Client fidèle", line.getDiscountReason());
        assertEquals("cashier", line.getDiscountBy());
        assertEquals(1850.0, line.getSaleLine().getLineAmount());
        assertEquals(1050.0, line.getSaleLine().getLineMargin());
        verify(cashSalesRegisterPort).recordPosPayments(
                eq(99L), anyString(), eq(null), anyString(), eq(null), any(), eq(4L), any(), eq(150.0));
    }

    @Test
    void sell_rejectsDiscountAboveTheCap() {
        grant(UserPermissionConstant.CASH_SALE_DISCOUNT);
        assertThrows(CustomValidationException.class,
                () -> service.sell(request(300.0, "Négociation", cash(1700.0))));
    }

    @Test
    void sell_rejectsDiscountBelowPurchaseCost() {
        grant(UserPermissionConstant.CASH_SALE_DISCOUNT);
        when(settings.discountMaxPercent()).thenReturn(100.0);
        assertThrows(CustomValidationException.class,
                () -> service.sell(request(1300.0, "Déstockage", cash(700.0))));
    }

    @Test
    void sell_rejectsMixedPaymentWhenDisabled() {
        when(settings.mixedPaymentAllowed()).thenReturn(false);
        assertThrows(CustomValidationException.class, () -> service.sell(request(0.0, null, List.of(
                new PosCashSaleRequest.Payment("CASH", 1000.0, null),
                new PosCashSaleRequest.Payment("MIXX_BY_YAS", 1000.0, "MX-1")))));
    }

    @Test
    void sell_rejectsUnknownPaymentMode() {
        assertThrows(CustomValidationException.class, () -> service.sell(request(0.0, null, List.of(
                new PosCashSaleRequest.Payment("MOBILE_MONEY", 2000.0, "MM-1")))));
    }

    @Test
    void sell_rejectsPaymentThatDoesNotCoverTheNet() {
        assertThrows(CustomValidationException.class, () -> service.sell(request(0.0, null, cash(100.0))));
    }

    @Test
    void sell_requiresABuyerNameWhenNoClientFile() {
        PosCashSaleRequest request = new PosCashSaleRequest(
                null, "  ", null, 0.0, null,
                List.of(new PosCashSaleRequest.Line(5L, 1)),
                cash(1000.0));
        assertThrows(CustomValidationException.class, () -> service.sell(request));
    }

    @Test
    void sell_refusesAClientStillWaitingForSecretaryVerification() {
        com.optimize.elykia.client.entity.Client pending = new com.optimize.elykia.client.entity.Client();
        pending.setId(12L);
        pending.setFirstname("Afi");
        pending.setLastname("Pending");
        when(clientService.getById(12L)).thenReturn(pending);
        com.optimize.elykia.client.service.ClientSecretaryVerificationGuard guard =
                mock(com.optimize.elykia.client.service.ClientSecretaryVerificationGuard.class);
        org.mockito.Mockito.doThrow(new CustomValidationException("Ce client doit d'abord être vérifié."))
                .when(guard).assertCanValidateOrSell(pending);
        service.setSecretaryVerificationGuard(guard);

        PosCashSaleRequest sale = new PosCashSaleRequest(
                12L, null, null, 0.0, null,
                List.of(new PosCashSaleRequest.Line(5L, 1)),
                cash(1000.0));

        assertThrows(CustomValidationException.class, () -> service.sell(sale));
        verify(creditRepository, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    @Test
    void pendingDeliveries_usesTheSignedInAgencyWhenTheRequestHasNoScope() {
        AgencyContext.clear();
        UserDetailsImpl details = new UserDetailsImpl(
                1L, "ges003", "ges@elykia.test", "secret",
                List.of(new SimpleGrantedAuthority("ROLE_STOCK_MANAGEMENT")),
                "GESTIONNAIRE", 4L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities()));
        when(creditRepository.findAwaitingWarehouseDelivery(eq(4L), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());

        service.pendingDeliveries(org.springframework.data.domain.PageRequest.of(0, 20));

        verify(creditRepository).findAwaitingWarehouseDelivery(eq(4L), any());
    }

    @Test
    void deliver_releasesFifoStockRecordsTheRealCostAndSettlesTheSale() {
        Credit sale = pendingSale();
        when(creditRepository.findById(77L)).thenReturn(Optional.of(sale));
        when(warehouseStockPort.getOpenReservedQuantity(WarehouseReservationType.CASH_SALE, 77L, 5L)).thenReturn(2);
        when(warehouseStockPort.releaseStockWithFifo(eq(4L), eq(5L), eq(2), eq(2), anyString(), eq("CASH_SALE"),
                eq(77L), anyString(), anyString(), anyString(), eq("cashier")))
                .thenReturn(FifoConsumptionResult.builder().quantityConsumed(2).totalCost(900.0).averageUnitCost(450.0).build());

        service.deliver(77L);

        CreditArticles line = sale.getArticles().iterator().next();
        assertEquals(450.0, line.getUnitPurchaseCost());
        assertEquals(1100.0, line.getSaleLine().getLineMargin());
        assertEquals(CreditStatus.SETTLED, sale.getStatus());
        assertFalse(sale.awaitingWarehouseDelivery());
        verify(warehouseStockPort).fulfillReservations(WarehouseReservationType.CASH_SALE, 77L, 5L, 2, "cashier");
    }

    @Test
    void deliver_refusesASaleOfAnotherAgency() {
        Credit sale = pendingSale();
        sale.setAgencyId(9L);
        when(creditRepository.findById(77L)).thenReturn(Optional.of(sale));
        assertThrows(CustomValidationException.class, () -> service.deliver(77L));
        verify(warehouseStockPort, org.mockito.Mockito.never()).releaseStockWithFifo(
                any(), any(), anyInt(), anyInt(), any(), any(), any(), any(), any(), any(), any());
    }

    private Credit pendingSale() {
        Credit sale = new Credit();
        sale.setId(77L);
        sale.setAgencyId(4L);
        sale.setType(OperationType.CASH);
        sale.setReference("CSH-77");
        sale.setCounterCustomerName("Client comptoir");
        CreditArticles row = new CreditArticles();
        row.setArticles(articlesService.getById(5L));
        row.setQuantity(2);
        row.setUnitPrice(1000.0);
        row.getSaleLine().setLineAmount(2000.0);
        sale.setArticles(new HashSet<>(List.of(row)));
        sale.initializeAsPendingCashSale(LocalDate.now());
        return sale;
    }

    private Credit savedCredit() {
        ArgumentCaptor<Credit> captor = ArgumentCaptor.forClass(Credit.class);
        verify(creditRepository).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    private static PosCashSaleRequest request(double discount, String reason, List<PosCashSaleRequest.Payment> payments) {
        return new PosCashSaleRequest(
                null, "Client comptoir", "77001122", discount, reason,
                List.of(new PosCashSaleRequest.Line(5L, 2)),
                payments);
    }

    private static List<PosCashSaleRequest.Payment> cash(double amount) {
        return List.of(new PosCashSaleRequest.Payment("CASH", amount, null));
    }

    private static void grant(String authority) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "cashier", null, List.of(new SimpleGrantedAuthority(authority))));
    }
}
