package com.optimize.elykia.core.service.sale;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.mapper.CreditMapper;
import com.optimize.elykia.core.repository.CommercialMonthlyStockRepository;
import com.optimize.elykia.core.repository.CreditCollectorHistoryRepository;
import com.optimize.elykia.core.repository.CreditDailyStakeHistoryRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.service.accounting.DailyAccountancyService;
import com.optimize.elykia.core.service.store.ArticlesService;
import com.optimize.elykia.core.service.tontine.TontineStockService;
import com.optimize.common.securities.security.services.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditServiceCreateTontineCreditTest {

    @Mock private CreditRepository creditRepository;
    @Mock private CreditMapper creditMapper;
    @Mock private ClientService clientService;
    @Mock private ArticlesService articlesService;
    @Mock private CreditArticlesService creditArticlesService;
    @Mock private UserService userService;
    @Mock private DailyAccountancyService dailyAccountancyService;
    @Mock private CommercialMonthlyStockRepository commercialMonthlyStockRepository;
    @Mock private CreditCollectorHistoryRepository creditCollectorHistoryRepository;
    @Mock private CreditDailyStakeHistoryRepository creditDailyStakeHistoryRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private TontineStockService tontineStockService;
    @Mock private CreditTimelineService creditTimelineService;

    private CreditService creditService;

    @BeforeEach
    void setUp() {
        creditService = new CreditService(
                creditRepository, creditMapper, clientService, articlesService, creditArticlesService,
                userService, dailyAccountancyService, commercialMonthlyStockRepository,
                creditCollectorHistoryRepository, creditDailyStakeHistoryRepository, eventPublisher);
        creditService.setTontineStockService(tontineStockService);
        creditService.setCreditTimelineService(creditTimelineService);
    }

    @Test
    void createTontineCredit_checksAndDeductsTheTontineCommercialStock() {
        TontineDelivery delivery = splitCollectorDelivery();
        when(creditRepository.save(any(Credit.class))).thenAnswer(invocation -> {
            Credit credit = invocation.getArgument(0);
            credit.setId(90L);
            return credit;
        });

        creditService.createTontineCredit(delivery);

        ArgumentCaptor<Credit> saved = ArgumentCaptor.forClass(Credit.class);
        verify(creditRepository).save(saved.capture());
        assertEquals("COM011", saved.getValue().getCollector());

        verify(tontineStockService).validateTontineStockAvailability(any(), eq("COM011"));
        verify(tontineStockService, never()).validateTontineStockAvailability(any(), eq("COM009"));
        verify(tontineStockService).deductTontineStockForDelivery(
                any(), eq("COM011"), eq(90L), anyString(), eq(delivery));
        verify(tontineStockService, never()).deductTontineStockForDelivery(
                any(), eq("COM009"), any(), any(), any());
        verify(creditTimelineService).recordInitialSaleRecovery(any(Credit.class), any());
    }

    @Test
    void createTontineCredit_refusesWhenTheTontineCommercialHasNoStockEvenIfTheCreditCommercialDoes() {
        TontineDelivery delivery = splitCollectorDelivery();
        doThrow(new CustomValidationException("Stock tontine insuffisant pour l'article Riz"))
                .when(tontineStockService)
                .validateTontineStockAvailability(any(), eq("COM011"));

        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> creditService.createTontineCredit(delivery));

        assertEquals("Stock tontine insuffisant pour l'article Riz", error.getMessage());
        verify(creditRepository, never()).save(any());
        verify(tontineStockService, never()).deductTontineStockForDelivery(any(), any(), any(), any(), any());
        verify(tontineStockService, never()).validateTontineStockAvailability(any(), eq("COM009"));
    }

    private static TontineDelivery splitCollectorDelivery() {
        Client client = new Client();
        client.setId(44L);
        client.setFirstname("Awa");
        client.setLastname("Koffi");
        client.setCollector("COM009");
        client.setTontineCollector("COM011");

        TontineMember member = new TontineMember();
        member.setClient(client);

        Articles article = new Articles();
        article.setId(7L);
        article.setName("Riz");
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("25KG");
        article.setPurchasePrice(2_000.0);

        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(article);
        item.setQuantity(1);
        item.setUnitPrice(6_000.0);

        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(734L);
        delivery.setTontineMember(member);
        delivery.setCommercialUsername("COM011");
        delivery.setTotalAmount(6_000.0);
        delivery.setReference("LIV-2026-12-896CE8E9");
        delivery.addItem(item);
        return delivery;
    }
}
