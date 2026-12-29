package com.optimize.elykia.integration;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.repository.ParameterRepository;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockReferenceType;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.api.StockInCommand;
import com.optimize.elykia.finance.application.AccountingDayService;
import com.optimize.elykia.finance.domain.CommercialCashCategory;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditTimelineRepository;
import com.optimize.elykia.shared.domain.OperationType;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.application.TontineDeliveredCancellationService;
import com.optimize.elykia.tontine.application.TontineDeliveryService;
import com.optimize.elykia.tontine.application.TontineOverdueCreditSettlementService;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.elykia.tontine.application.TontineSettings;
import com.optimize.elykia.tontine.domain.TontineCreditSettlement;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberAmountHistory;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCreditSettlementRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.CreateDeliveryDto;
import com.optimize.elykia.tontine.web.dto.DeliveryItemDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionDto;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/**
 * G12 / E46 : une remise qui impute un crédit échu, puis l'annulation de cette remise.
 * Table des cas : reste du crédit, extourne unique, double annulation, recréation,
 * registre de caisse, référence unique du recouvrement.
 */
@SpringBootTest
@ActiveProfiles("test")
class G12OverdueCreditReversalIntegrationTest extends IntegrationTestSupport {

    private static final String COLLECTOR = "commercial.g12.overdue";
    private static final double DAILY_STAKE = 1_000.0;
    private static final double COLLECTION_AMOUNT = 31_000.0;
    private static final double AVAILABLE = 30_000.0;
    private static final double OVERDUE_REMAINING = 10_000.0;
    private static final double GOODS_AMOUNT = 20_000.0;

    @Autowired private TontineService tontineService;
    @Autowired private TontineDeliveryService tontineDeliveryService;
    @Autowired private TontineDeliveredCancellationService deliveredCancellationService;
    @Autowired private TontineOverdueCreditSettlementService settlementService;
    @Autowired private ArticlesRepository articlesRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private TontineSessionRepository sessionRepository;
    @Autowired private TontineMemberRepository memberRepository;
    @Autowired private TontineDeliveryRepository deliveryRepository;
    @Autowired private TontineCreditSettlementRepository settlementRepository;
    @Autowired private CreditRepository creditRepository;
    @Autowired private CreditTimelineRepository creditTimelineRepository;
    @Autowired private CommercialCashEntryRepository cashEntryRepository;
    @Autowired private AccountingDayService accountingDayService;
    @Autowired private EntityManager entityManager;
    @Autowired private ParameterRepository parameterRepository;
    @Autowired private CommercialStockFacade commercialStockFacade;
    @Autowired private Clock clock;

    @MockitoBean private UserService userService;
    @MockitoBean private User currentUser;

    @Test
    void deliveredHandoverThatSettledOverdueCredit_cancelRestoresRemainingOnce_andAllowsANewHandover() {
        ensureSocietyShareVersionV3();
        asCollector();

        Client client = persistClient("client.g12.overdue");
        Credit overdue = persistOverdueCredit(client, "CRD-G12-OVERDUE");
        TontineSession session = persistActiveSession(LocalDate.now(clock).getYear());
        TontineMember member = persistMember(session, client);
        Articles article = persistArticle("G12-OVERDUE-ARTICLE", 10, 10_000.0, GOODS_AMOUNT);
        stockInCommercialTontine(article, 2, GOODS_AMOUNT, 10_000.0);
        accountingDayService.ensureAccountingReadyForOperations();

        String previousFactor = setParameter(TontineSettings.COLLECTION_MAX_FACTOR, "31");
        try {
            tontineService.recordCollection(contribution(member.getId(), "COL-G12-001", COLLECTION_AMOUNT));
        } finally {
            setParameter(TontineSettings.COLLECTION_MAX_FACTOR, previousFactor);
        }
        closeSession(session.getId());
        entityManager.clear();

        tontineDeliveryService.distributeTontineDelivery(
                delivery(member.getId(), article.getId(), "LIV-G12-001", GOODS_AMOUNT));
        entityManager.clear();

        Credit settled = creditRepository.findById(overdue.getId()).orElseThrow();
        assertEquals(0.0, settled.getTotalAmountRemaining());
        assertEquals(CreditStatus.SETTLED, settled.getStatus());
        TontineDelivery firstDelivery = deliveryRepository.findByTontineMemberId(member.getId()).orElseThrow();
        List<TontineCreditSettlement> activeAfterHandover =
                settlementRepository.findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(firstDelivery.getId());
        assertEquals(1, activeAfterHandover.size());
        assertEquals(0, TontineMoney.of(OVERDUE_REMAINING).compareTo(activeAfterHandover.get(0).getAmount()));
        assertEquals(TontineMemberDeliveryStatus.DELIVERED,
                memberRepository.findByIdWithClient(member.getId()).orElseThrow().getDeliveryStatus());
        assertFalse(cashEntryRepository.existsByIdempotencyKey(
                "credit-collection:" + activeAfterHandover.get(0).getIdempotencyKey()));

        asAdministrator();
        deliveredCancellationService.cancel(firstDelivery.getId(), "Erreur de remise G12");
        entityManager.clear();

        Credit reopened = creditRepository.findById(overdue.getId()).orElseThrow();
        assertEquals(OVERDUE_REMAINING, reopened.getTotalAmountRemaining());
        assertEquals(OVERDUE_REMAINING, reopened.getTotalAmount() - reopened.getTotalAmountPaid());
        assertEquals(CreditStatus.INPROGRESS, reopened.getStatus());
        assertTrue(settlementRepository.findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(firstDelivery.getId()).isEmpty());
        TontineCreditSettlement reversed = settlementRepository.findById(activeAfterHandover.get(0).getId()).orElseThrow();
        assertTrue(reversed.isReversed());
        assertTrue(reversed.getIdempotencyKey().contains(":REV:"));
        CreditTimeline cancelledRecovery = creditTimelineRepository.findById(reversed.getRecoveryTimelineId()).orElseThrow();
        assertEquals(State.DELETED, cancelledRecovery.getState());
        assertTrue(cancelledRecovery.getReference().contains(":REV:"));
        assertEquals(TontineDeliveryOrderStatus.CANCELLED,
                deliveryRepository.findById(firstDelivery.getId()).orElseThrow().getOrderStatus());
        assertEquals(TontineMemberDeliveryStatus.VALIDATED,
                memberRepository.findByIdWithClient(member.getId()).orElseThrow().getDeliveryStatus());
        assertEquals(0, TontineMoney.of(AVAILABLE).compareTo(
                memberRepository.findByIdWithClient(member.getId()).orElseThrow().getAvailableContribution()));
        assertFalse(cashEntryRepository.existsByIdempotencyKey(
                "credit-collection-cancel:" + activeAfterHandover.get(0).getIdempotencyKey()),
                "L'imputation tontine n'entre pas au registre crédit : l'extourne ne doit pas y écrire une sortie.");
        assertEquals(0, cashEntryRepository.findByCommercialUsernameAndBusinessDateOrderByIdAsc(
                COLLECTOR, LocalDate.now(clock)).stream()
                .filter(entry -> entry.getCategory() == CommercialCashCategory.CREDIT)
                .map(entry -> entry.getAmount())
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .compareTo(BigDecimal.ZERO));

        CustomValidationException secondCancel = assertThrows(CustomValidationException.class,
                () -> deliveredCancellationService.cancel(firstDelivery.getId(), "Deuxième annulation"));
        assertTrue(secondCancel.getMessage().contains("déjà annulée"));
        entityManager.clear();
        Credit afterSecondCancel = creditRepository.findById(overdue.getId()).orElseThrow();
        assertEquals(OVERDUE_REMAINING, afterSecondCancel.getTotalAmountRemaining());
        assertEquals(CreditStatus.INPROGRESS, afterSecondCancel.getStatus());

        BigDecimal restoredAgain = settlementService.reverseSettlementsForDelivery(firstDelivery.getId(), "admin.g12");
        assertEquals(0, TontineMoney.ZERO.compareTo(restoredAgain));
        entityManager.clear();
        assertEquals(OVERDUE_REMAINING, creditRepository.findById(overdue.getId()).orElseThrow().getTotalAmountRemaining());

        asCollector();
        tontineDeliveryService.distributeTontineDelivery(
                delivery(member.getId(), article.getId(), "LIV-G12-002", GOODS_AMOUNT));
        entityManager.clear();

        Credit settledAgain = creditRepository.findById(overdue.getId()).orElseThrow();
        assertEquals(0.0, settledAgain.getTotalAmountRemaining());
        assertEquals(CreditStatus.SETTLED, settledAgain.getStatus());
        TontineDelivery secondDelivery = deliveryRepository.findByTontineMemberId(member.getId()).orElseThrow();
        assertTrue(secondDelivery.getId() > firstDelivery.getId());
        List<TontineCreditSettlement> activeAfterRecreation =
                settlementRepository.findByTontineDeliveryIdAndReversedFalseOrderByIdAsc(secondDelivery.getId());
        assertEquals(1, activeAfterRecreation.size());
        assertEquals("TONTINE-CREDIT-SETTLE:" + member.getId() + ":" + secondDelivery.getId() + ":" + overdue.getId(),
                activeAfterRecreation.get(0).getIdempotencyKey());
        assertEquals(TontineMemberDeliveryStatus.DELIVERED,
                memberRepository.findByIdWithClient(member.getId()).orElseThrow().getDeliveryStatus());
    }

    private void asCollector() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn(COLLECTOR);
        when(currentUser.getPermissions()).thenReturn(Set.of());
        when(currentUser.is("GESTIONNAIRE")).thenReturn(false);
        when(currentUser.is("ADMIN")).thenReturn(false);
    }

    private void asAdministrator() {
        when(userService.getCurrentUser()).thenReturn(currentUser);
        when(currentUser.getUsername()).thenReturn("admin.g12");
        when(currentUser.getPermissions()).thenReturn(Set.of(
                new UserPermission(UserPermissionConstant.CANCEL_TONTINE_DELIVERY, true),
                new UserPermission(UserPermissionConstant.ADMIN, true)));
        when(currentUser.is("ADMIN")).thenReturn(true);
    }

    private void closeSession(Long sessionId) {
        TontineSession sessionToClose = sessionRepository.findById(sessionId).orElseThrow();
        sessionToClose.setStatus(TontineSessionStatus.CLOSED);
        sessionRepository.saveAndFlush(sessionToClose);
    }

    private void ensureSocietyShareVersionV3() {
        parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_VERSION)
                .ifPresentOrElse(existing -> {
                    existing.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V3);
                    parameterRepository.saveAndFlush(existing);
                }, () -> {
                    Parameter parameter = new Parameter();
                    parameter.setKey(TontineParameterConstant.SOCIETY_SHARE_VERSION);
                    parameter.setValue(TontineParameterConstant.SOCIETY_SHARE_VERSION_V3);
                    parameter.setDescription("Forced V3 for G12");
                    parameterRepository.saveAndFlush(parameter);
                });
    }

    private String setParameter(String key, String value) {
        Parameter existing = parameterRepository.findByKey(key).orElse(null);
        String previous = existing != null ? existing.getValue() : null;
        if (value == null) {
            if (existing != null) {
                parameterRepository.delete(existing);
                parameterRepository.flush();
            }
            return previous;
        }
        Parameter parameter = existing != null ? existing : new Parameter();
        parameter.setKey(key);
        parameter.setValue(value);
        if (existing == null) {
            parameter.setDescription("Integration test override");
        }
        parameterRepository.saveAndFlush(parameter);
        return previous;
    }

    private TontineCollectionDto contribution(Long memberId, String reference, double amount) {
        TontineCollectionDto dto = new TontineCollectionDto();
        dto.setMemberId(memberId);
        dto.setAmount(amount);
        dto.setReference(reference);
        dto.setConfirmedAmount(amount);
        dto.setOperationConsentCode("consent-" + reference);
        dto.setSyncConsentCode("sync-" + reference);
        return dto;
    }

    private CreateDeliveryDto delivery(Long memberId, Long articleId, String reference, double unitPrice) {
        DeliveryItemDto item = new DeliveryItemDto();
        item.setArticleId(articleId);
        item.setQuantity(1);
        item.setUnitPrice(unitPrice);
        CreateDeliveryDto dto = new CreateDeliveryDto();
        dto.setTontineMemberId(memberId);
        dto.setReference(reference);
        dto.setRequestDate(LocalDateTime.now(clock));
        dto.setItems(List.of(item));
        dto.setOperationConsentCode("consent-" + reference);
        dto.setSyncConsentCode("sync-" + reference);
        return dto;
    }

    private Client persistClient(String code) {
        Client client = new Client();
        client.setFirstname("Client");
        client.setLastname("G12 Overdue");
        client.setCode(code);
        client.setPhone("0700000789");
        client.setCollector(COLLECTOR);
        client.setTontineCollector(COLLECTOR);
        client.setClientType(ClientType.CLIENT);
        client.setCreditInProgress(true);
        return clientRepository.saveAndFlush(client);
    }

    private Credit persistOverdueCredit(Client client, String reference) {
        LocalDate today = LocalDate.now(clock);
        Credit credit = new Credit();
        credit.setClient(client);
        credit.setReference(reference);
        credit.setCollector(COLLECTOR);
        credit.setType(OperationType.CREDIT);
        credit.setClientType(ClientType.CLIENT);
        credit.setStatus(CreditStatus.INPROGRESS);
        credit.setBeginDate(today.minusDays(40));
        credit.setExpectedEndDate(today.minusDays(2));
        credit.setTotalAmount(OVERDUE_REMAINING);
        credit.setTotalPurchase(7_000.0);
        credit.setTotalAmountPaid(0.0);
        credit.setTotalAmountRemaining(OVERDUE_REMAINING);
        credit.setDailyStake(500.0);
        credit.setRemainingDaysCount(20);
        credit.setMobileFinancialTermsLocked(true);
        return creditRepository.saveAndFlush(credit);
    }

    private TontineSession persistActiveSession(int year) {
        TontineSession session = new TontineSession();
        session.setYear(year);
        session.setName("Session annuelle " + year);
        session.setCode("ANNUELLE-G12-" + year);
        session.setKind(com.optimize.elykia.tontine.domain.TontineSessionKind.ANNUAL);
        session.setStartDate(LocalDate.of(year, 1, 1));
        session.setEndDate(LocalDate.of(year, 12, 31));
        session.setStatus(TontineSessionStatus.ACTIVE);
        session.setTotalRevenue(TontineMoney.of(0.0));
        return sessionRepository.saveAndFlush(session);
    }

    private TontineMember persistMember(TontineSession session, Client client) {
        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setClient(client);
        member.setRegistrationDate(LocalDateTime.of(session.getStartDate(), java.time.LocalTime.NOON));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(TontineMoney.of(DAILY_STAKE));
        member.setTotalContribution(TontineMoney.of(0.0));
        member.setSocietyShare(TontineMoney.of(0.0));
        member.setAvailableContribution(TontineMoney.of(0.0));
        member.setValidatedMonths(0);
        member.setCurrentMonthDays(0);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        member.setCarnetVerified(false);
        TontineMemberAmountHistory amountHistory = new TontineMemberAmountHistory();
        amountHistory.setTontineMember(member);
        amountHistory.setAmount(TontineMoney.of(DAILY_STAKE));
        amountHistory.setStartDate(session.getStartDate());
        member.getAmountHistory().add(amountHistory);
        return memberRepository.saveAndFlush(member);
    }

    private Articles persistArticle(String name, int warehouseQuantity, double purchasePrice, double creditSalePrice) {
        Articles article = new Articles();
        article.setName(name);
        article.setType("PACK");
        article.setMarque("Elykia");
        article.setModel("G12-OVERDUE");
        article.setStockQuantity(warehouseQuantity);
        article.setPurchasePrice(purchasePrice);
        article.setSellingPrice(creditSalePrice);
        article.setCreditSalePrice(creditSalePrice);
        return articlesRepository.saveAndFlush(article);
    }

    private void stockInCommercialTontine(Articles article, int quantity, double saleUnitPrice, double purchaseUnitPrice) {
        commercialStockFacade.stockIn(new StockInCommand(
                COLLECTOR,
                article.getId(),
                StockActivityType.TONTINE,
                quantity,
                purchaseUnitPrice,
                saleUnitPrice,
                CommercialStockReferenceType.STOCK_REQUEST,
                null,
                "SEED-G12-OVERDUE",
                null,
                LocalDate.now(clock),
                "test"));
    }
}
