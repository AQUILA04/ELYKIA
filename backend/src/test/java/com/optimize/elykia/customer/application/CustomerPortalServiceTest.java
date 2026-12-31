package com.optimize.elykia.customer.application;

import com.optimize.elykia.notification.api.AppNotificationFacade;
import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.tontine.web.dto.TontineMemberDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberRespDto;
import com.optimize.elykia.customer.web.dto.CustomerArticleDto;
import com.optimize.elykia.customer.web.dto.CustomerArticleTypeDto;
import com.optimize.elykia.customer.web.dto.CustomerMobileMoneyRecipientDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineInitialPaymentRequest;
import com.optimize.elykia.customer.web.dto.CustomerTontineJoinRequest;
import com.optimize.elykia.customer.web.dto.CustomerTontineJoinResponse;
import com.optimize.elykia.customer.web.dto.CustomerTontineSessionDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.customer.domain.CustomerTontineMmSubmission;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.customer.domain.CustomerSubmissionStatus;
import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource;
import com.optimize.elykia.tontine.domain.TontineSessionKind;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditArticlesRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.infrastructure.persistence.CreditTimelineRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleSearchQueryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.customer.infrastructure.persistence.CustomerMobileMoneySubmissionRepository;
import com.optimize.elykia.sale.application.OrderService;
import com.optimize.elykia.inventory.application.ArticlePhotoService;
import com.optimize.elykia.inventory.domain.ArticlePhotoView;
import com.optimize.elykia.inventory.application.ArticlesService;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.elykia.tontine.domain.TontineAmountHistoryHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerPortalServiceTest {

    /** Date du test : fixe, au milieu de la session annuelle, quelle que soit la date du système. */
    private static final java.time.LocalDate TODAY = com.optimize.elykia.shared.time.FixedClocks.MID_SESSION_DAY;
    private static final java.time.Clock CLOCK = com.optimize.elykia.shared.time.FixedClocks.at(TODAY);

    @Mock private CustomerContextService contextService;
    @Mock private CreditRepository creditRepository;
    @Mock private SaleSearchQueryRepository saleSearchQueryRepository;
    @Mock private CreditTimelineRepository creditTimelineRepository;
    @Mock private CustomerMobileMoneySubmissionRepository submissionRepository;
    @Mock private ArticlesService articlesService;
    @Mock private OrderService orderService;
    @Mock private CreditArticlesRepository creditArticlesRepository;
    @Mock private TontineMemberRepository tontineMemberRepository;
    @Mock private TontineCollectionRepository tontineCollectionRepository;
    @Mock private TontineSessionRepository tontineSessionRepository;
    @Mock private TontineService tontineService;
    @Mock private com.optimize.elykia.tontine.application.TontineMembershipRequestService membershipRequestService;
    @Mock private CommercialMobileMoneyConfigService commercialMobileMoneyConfigService;
    @Mock private AppNotificationFacade appNotificationService;
    @Mock private com.optimize.elykia.customer.infrastructure.persistence.CustomerTontineMmSubmissionRepository tontineMmSubmissionRepository;
    @Mock private CustomerOnboardingService onboardingService;
    @Mock private TontineAmountHistoryHelper tontineAmountHistoryHelper;
    @Mock private ArticlePhotoService articlePhotoService;

    private Client activeClient;

    @BeforeEach
    void stubActiveClient() {
        activeClient = new Client();
        activeClient.setId(1L);
        activeClient.setFirstname("Afi");
        activeClient.setLastname("Koffi");
        activeClient.setActivationStatus(ClientActivationStatus.ACTIVE);
        activeClient.setTontineCollector("COM_TONTINE");
        activeClient.setCollector("COM001");
        when(contextService.currentUsername()).thenReturn("90123456");
        when(contextService.requireClient("90123456")).thenReturn(activeClient);
        org.mockito.Mockito.lenient().doNothing().when(onboardingService).assertPortalFeatureAllowed(any(Client.class));
        org.mockito.Mockito.lenient().doNothing().when(onboardingService).assertPortalNewOperationAllowed(any(Client.class));
    }

    @Test
    void getCurrentTontineSession_returnsUnavailableWhenNoSession() {
        int year = TODAY.getYear();
        when(tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL)).thenReturn(Optional.empty());

        CustomerTontineSessionDto dto = service().getCurrentTontineSession();

        assertFalse(dto.isAvailable());
        assertFalse(dto.isJoinable());
        assertEquals(100.0, dto.getMinDailyStake());
        verify(tontineSessionRepository).findByYearAndKind(year, TontineSessionKind.ANNUAL);
        verify(tontineSessionRepository, never()).save(any());
    }

    @Test
    void getCurrentTontineSession_closedSessionNotJoinable() {
        int year = TODAY.getYear();
        TontineSession session = activeSession(year);
        session.setStatus(TontineSessionStatus.CLOSED);
        when(tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL)).thenReturn(Optional.of(session));
        when(tontineMemberRepository.findByTontineSession_IdAndClient_IdAndState(10L, 1L, State.ENABLED)).thenReturn(Optional.empty());

        CustomerTontineSessionDto dto = service().getCurrentTontineSession();

        assertTrue(dto.isAvailable());
        assertFalse(dto.isJoinable());
        assertEquals("CLOSED", dto.getStatus());
    }

    @Test
    void getCurrentTontineSession_sessionPastEndDateNotJoinable() {
        int year = TODAY.getYear();
        TontineSession session = activeSession(year);
        session.setEndDate(TODAY.minusDays(1));
        when(tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL)).thenReturn(Optional.of(session));
        when(tontineMemberRepository.findByTontineSession_IdAndClient_IdAndState(10L, 1L, State.ENABLED)).thenReturn(Optional.empty());

        CustomerTontineSessionDto dto = service().getCurrentTontineSession();

        assertTrue(dto.isAvailable());
        assertFalse(dto.isJoinable());
    }

    @Test
    void getCurrentTontineSession_alreadyMemberNotJoinable() {
        int year = TODAY.getYear();
        TontineSession session = activeSession(year);
        TontineMember member = new TontineMember();
        member.setId(42L);
        member.setState(State.ENABLED);
        when(tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL)).thenReturn(Optional.of(session));
        when(tontineMemberRepository.findByTontineSession_IdAndClient_IdAndState(10L, 1L, State.ENABLED)).thenReturn(Optional.of(member));

        CustomerTontineSessionDto dto = service().getCurrentTontineSession();

        assertTrue(dto.isAlreadyMember());
        assertFalse(dto.isJoinable());
        assertEquals("42", dto.getMemberId());
    }

    @Test
    void getTontinePackProgress_refusesAnotherClientsMember() {
        TontineMember member = new TontineMember();
        member.setId(99L);
        member.setState(State.ENABLED);
        Client other = new Client();
        other.setId(2L);
        member.setClient(other);
        when(tontineMemberRepository.findById(99L)).thenReturn(Optional.of(member));

        CustomValidationException error = assertThrows(
                CustomValidationException.class,
                () -> service().getTontinePackProgress(99L));
        assertEquals("Accès non autorisé à cette tontine.", error.getMessage());
    }

    @Test
    void joinTontineSession_withoutPayment_createsMembershipRequestNotMember() {
        int year = TODAY.getYear();
        stubJoinableSession(year);
        com.optimize.elykia.tontine.domain.TontineMembershipRequest pending =
                new com.optimize.elykia.tontine.domain.TontineMembershipRequest();
        pending.setId(55L);
        pending.setStatus(com.optimize.elykia.tontine.domain.TontineRequestStatus.PENDING);
        pending.setProposedAmount(new java.math.BigDecimal("200"));
        when(membershipRequestService.submit(
                eq(1L), eq(10L), eq(TontineMemberFrequency.DAILY), any(), eq(null), eq(null), any(), eq(null)))
                .thenReturn(pending);

        CustomerTontineJoinRequest request = new CustomerTontineJoinRequest();
        request.setDailyStake(200.0);

        CustomerTontineJoinResponse response = service().joinTontineSession(request);

        assertEquals("55", response.getRequestId());
        assertEquals("PENDING", response.getRequestStatus());
        assertNull(response.getMemberId());
        assertEquals(year, response.getSessionYear());
        assertEquals(200.0, response.getDailyStake());
        verify(tontineService, never()).registerMember(any(TontineMemberDto.class), any());
        verify(tontineMmSubmissionRepository, never()).save(any());
    }

    @Test
    void joinTontineSession_withPayment_isRefusedUntilRequestAccepted() {
        int year = TODAY.getYear();
        stubJoinableSession(year);

        CustomerTontineInitialPaymentRequest payment = new CustomerTontineInitialPaymentRequest();
        payment.setMobileMoneyPhone("90112233");
        payment.setMobileMoneyAmount(500.0);
        payment.setMobileMoneyReference("TXN-1");
        CustomerTontineJoinRequest request = new CustomerTontineJoinRequest();
        request.setDailyStake(500.0);
        request.setInitialPayment(payment);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service().joinTontineSession(request));
        assertTrue(ex.getMessage().contains("après acceptation"));
        verify(membershipRequestService, never()).submit(any(), any(), any(), any(), any(), any(), any());
        verify(tontineService, never()).registerMember(any(TontineMemberDto.class), any());
        verify(tontineMmSubmissionRepository, never()).save(any());
    }

    @Test
    void joinTontineSession_noOpenSession_throws() {
        int year = TODAY.getYear();
        when(tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL)).thenReturn(Optional.empty());

        CustomerTontineJoinRequest request = new CustomerTontineJoinRequest();
        request.setDailyStake(100.0);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service().joinTontineSession(request));
        assertEquals("Aucune session de tontine ouverte.", ex.getMessage());
    }

    @Test
    void joinTontineSession_alreadyMember_throws() {
        int year = TODAY.getYear();
        TontineSession session = activeSession(year);
        TontineMember member = new TontineMember();
        member.setId(3L);
        member.setState(State.ENABLED);
        when(tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL)).thenReturn(Optional.of(session));
        when(tontineMemberRepository.findByTontineSession_IdAndClient_IdAndState(10L, 1L, State.ENABLED)).thenReturn(Optional.of(member));

        CustomerTontineJoinRequest request = new CustomerTontineJoinRequest();
        request.setDailyStake(100.0);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> service().joinTontineSession(request));
        assertTrue(ex.getMessage().contains("déjà inscrit"));
    }

    @Test
    void getTontineJoinRecipients_resolvesTontineCollector() {
        when(commercialMobileMoneyConfigService.resolveForCollector("COM_TONTINE"))
                .thenReturn(CustomerMobileMoneyRecipientDto.builder()
                        .collector("COM_TONTINE")
                        .mixxNumber("90000000")
                        .build());

        CustomerMobileMoneyRecipientDto dto = service().getTontineJoinRecipients();

        assertEquals("90000000", dto.getMixxNumber());
        verify(commercialMobileMoneyConfigService).resolveForCollector("COM_TONTINE");
    }

    @Test
    void getTopArticleTypes_capsRequestedLimitAndNormalizesNullSoldQuantity() {
        CustomerPortalService service = service();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        when(creditArticlesRepository.findTopArticleTypesBySoldQuantity(pageableCaptor.capture()))
                .thenReturn(List.<Object[]>of(
                        new Object[] {"TV", 12L},
                        new Object[] {"Téléphone", null}));

        List<CustomerArticleTypeDto> types = service.getTopArticleTypes(99);

        assertEquals(20, pageableCaptor.getValue().getPageSize());
        assertEquals(2, types.size());
        assertEquals("TV", types.get(0).getType());
        assertEquals("TV", types.get(0).getLabel());
        assertEquals(12L, types.get(0).getTotalQuantitySold());
        assertEquals("Téléphone", types.get(1).getType());
        assertEquals(0L, types.get(1).getTotalQuantitySold());
    }

    @Test
    void getArticles_filtersCategoryAndExposesAvailabilityAndCommercialIdentity() {
        CustomerPortalService service = service();
        Articles television = article(1L, "TV", "32 pouces", 5);
        Articles phone = article(2L, "PHONE", "A1", 0);
        when(articlesService.getAllEnabled(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(television, phone)));
        // La disponibilité affichée au client vient des positions magasin (toutes agences)
        com.optimize.elykia.inventory.api.WarehouseStockPort port =
                mock(com.optimize.elykia.inventory.api.WarehouseStockPort.class);
        when(port.getTotalAvailableAcrossAgencies(1L)).thenReturn(5);
        service.setWarehouseStockPort(port);

        List<CustomerArticleDto> articles = service.getArticles(null, "tv");

        assertEquals(1, articles.size());
        CustomerArticleDto dto = articles.get(0);
        assertEquals("1", dto.getId());
        assertEquals("TV", dto.getCategory());
        assertEquals("TV: Elykia Model", dto.getCommercialName());
        assertEquals("TV: Elykia Model 32 pouces", dto.getDisplayName());
        assertEquals(true, dto.isAvailable());
        assertNull(dto.getImageUrl());
        verify(articlesService).getAllEnabled(any(Pageable.class));
    }

    @Test
    void getArticles_usesArticlePhotoThenTypePhoto() {
        CustomerPortalService service = service();
        Articles own = article(1L, "TV", "Avec photo", 1);
        Articles inherited = article(2L, "TV", "Sans photo", 1);
        Articles none = article(3L, "RADIO", "Sans rien", 1);
        when(articlesService.getAllEnabled(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(own, inherited, none)));
        when(articlePhotoService.viewForArticles(any())).thenReturn(Map.of(
                1L, new ArticlePhotoView("https://photos/article-1", "https://photos/article-1"),
                2L, new ArticlePhotoView(null, "https://photos/type-tv"),
                3L, new ArticlePhotoView(null, null)));

        List<CustomerArticleDto> articles = service.getArticles(null, null);

        assertEquals("https://photos/article-1", articles.get(0).getImageUrl());
        assertEquals("https://photos/type-tv", articles.get(1).getImageUrl());
        assertNull(articles.get(2).getImageUrl());
    }

    private CustomerPortalService service() {
        return new CustomerPortalService(
                contextService,
                creditRepository,
                saleSearchQueryRepository,
                creditTimelineRepository,
                submissionRepository,
                articlesService,
                orderService,
                creditArticlesRepository,
                tontineMemberRepository,
                tontineCollectionRepository,
                mock(com.optimize.elykia.customer.infrastructure.persistence.CustomerTontineQueryRepository.class),
                tontineSessionRepository,
                tontineService,
                membershipRequestService,
                commercialMobileMoneyConfigService,
                appNotificationService,
                tontineMmSubmissionRepository,
                onboardingService,
                tontineAmountHistoryHelper,
                mock(PaymentProofService.class),
                articlePhotoService,
                mock(CustomerAutomaticPaymentService.class),
                mock(AdhesionService.class),
                mock(CustomerAdhesionRequestService.class),
                mock(CustomerTontineProgressService.class),
                CLOCK);
    }

    private void stubJoinableSession(int year) {
        when(tontineSessionRepository.findByYearAndKind(year, TontineSessionKind.ANNUAL)).thenReturn(Optional.of(activeSession(year)));
        when(tontineMemberRepository.findByTontineSession_IdAndClient_IdAndState(10L, 1L, State.ENABLED)).thenReturn(Optional.empty());
    }

    private TontineSession activeSession(int year) {
        TontineSession session = new TontineSession();
        session.setId(10L);
        session.setYear(year);
        session.setStartDate(LocalDate.of(year, 2, 1));
        // Fin au 31 décembre : une fin au 30 novembre rendait la session non joignable dès le 1er décembre.
        session.setEndDate(LocalDate.of(year, 12, 31));
        session.setStatus(TontineSessionStatus.ACTIVE);
        return session;
    }

    private TontineMemberRespDto memberResp(Long id) {
        return TontineMemberRespDto.fromId(id);
    }

    private Articles article(Long id, String type, String name, int stock) {
        Articles article = new Articles();
        article.setId(id);
        article.setType(type);
        article.setMarque("Elykia");
        article.setModel("Model");
        article.setName(name);
        article.setStockQuantity(stock);
        article.setCreditSalePrice(1_000.0);
        return article;
    }
}
