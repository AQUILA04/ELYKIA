package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.AccountService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.commercialstock.api.CommercialStockConsumptionResult;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.ConsumeStockCommand;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.finance.api.CommercialCashDayAmounts;
import com.optimize.elykia.finance.api.CommercialCashDayPort;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.sale.web.dto.SaleDayCheckView;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.event.TontineCollectionEvent;
import com.optimize.elykia.tontine.infrastructure.persistence.*;
import com.optimize.elykia.tontine.web.dto.TontineCollectionDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberRespDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Suite de rigueur métier Tontine (plan §12.1 — invariants K1 à K23) :
 * idempotence, deux dates & finance, rattrapage & plafond, demande d'annulation COM->ADM,
 * stock commercial continu FIFO, clôture automatique & prolongation & réouverture ADM,
 * solde sans livraison, double validation outils admin, libre-service espace client,
 * contribution clôture des ventes, reçus PDF et fiche de clôture PDF.
 */
@ExtendWith(MockitoExtension.class)
class TontineOperationsRigorTest {

    // K22 : horloge fixe au 10/06/2026 — les tests passent toute l'année.
    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-06-10T10:30:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 10);

    @Mock private TontineMemberRepository memberRepository;
    @Mock private TontineSessionRepository sessionRepository;
    @Mock private TontineCollectionRepository collectionRepository;
    @Mock private TontineDeliveryRepository deliveryRepository;
    @Mock private TontineSessionClosureRepository closureRepository;
    @Mock private TontineCollectionCancelRequestRepository cancelRequestRepository;
    @Mock private TontineSyncRejectionRepository syncRejectionRepository;
    @Mock private TontineMemberSettlementRepository settlementRepository;
    @Mock private TontineMembershipRequestRepository membershipRequestRepository;
    @Mock private TontineAdminToolApprovalRepository adminToolApprovalRepository;
    @Mock private TontineDeliveryConflictRepository deliveryConflictRepository;
    @Mock private ClientService clientService;
    @Mock private AccountService accountService;
    @Mock private ClientAccountService clientAccountService;
    @Mock private UserService userService;
    @Mock private ParameterService parameterService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private TontineAllocationPolicyResolver allocationPolicyResolver;
    @Mock private TontineAllocationPolicy allocationPolicy;
    @Mock private CommercialStockFacade commercialStockFacade;
    @Mock private CommercialCashDayPort commercialCashDayPort;
    @Mock private TontineDeliveryReferenceService deliveryReferenceService;

    private TontineSettings settings;
    private TontineService tontineService;
    private SpringTemplateEngine templateEngine;
    private PdfHtmlRenderer pdfHtmlRenderer;

    @BeforeEach
    void setUp() {
        AgencyContext.clear();
        settings = new TontineSettings(parameterService);
        tontineService = new TontineService(
                memberRepository, sessionRepository, collectionRepository,
                clientService, userService, parameterService, eventPublisher);
        tontineService.setAllocationPolicyResolver(allocationPolicyResolver);
        tontineService.setTontineSettings(settings);
        tontineService.setDeliveryReferenceService(deliveryReferenceService);
        tontineService.setClock(FIXED_CLOCK);
        tontineService.setPortfolioAccessPort(mock(com.optimize.elykia.client.api.CommercialPortfolioAccessPort.class));

        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        templateEngine = new SpringTemplateEngine();
        templateEngine.setTemplateResolver(resolver);
        pdfHtmlRenderer = new PdfHtmlRenderer();
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    // --- K1, K2, K3, K4, K13 : Collectes, deux dates, plafond, rattrapage, tolérance hors-ligne ---

    @Test
    void k1_k4_recordCollection_setsTwoDates_publishesReceivedOn_andGeneratesAuthenticityCode() {
        TontineSession session = activeSession(1L, 10L);
        TontineMember member = member(50L, session, "COM003", 1000.0);
        when(memberRepository.findById(50L)).thenReturn(Optional.of(member));
        when(collectionRepository.existsByReference("REF-K4-01")).thenReturn(false);
        when(deliveryReferenceService.resolveAuthenticityCode(null)).thenReturn("ELY-K4A1-B2C3");
        when(allocationPolicyResolver.resolve(any())).thenReturn(allocationPolicy);
        when(collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(50L, State.ENABLED))
                .thenReturn(List.of());
        when(collectionRepository.save(any(TontineCollection.class))).thenAnswer(inv -> {
            TontineCollection c = inv.getArgument(0);
            c.setId(901L);
            return c;
        });

        TontineCollectionDto dto = new TontineCollectionDto();
        dto.setMemberId(50L);
        dto.setAmount(3000.0);
        dto.setReference("REF-K4-01");
        dto.setCotisationDate(TODAY.minusDays(3)); // Rattrapage dans les 7 jours
        dto.setReceivedOn(TODAY);

        tontineService.recordCollection(dto);

        ArgumentCaptor<TontineCollection> savedCap = ArgumentCaptor.forClass(TontineCollection.class);
        verify(collectionRepository).save(savedCap.capture());
        assertThat(savedCap.getValue().getCotisationDate()).isEqualTo(TODAY.minusDays(3));
        assertThat(savedCap.getValue().getReceivedOn()).isEqualTo(TODAY);
        assertThat(savedCap.getValue().getAuthenticityCode()).isEqualTo("ELY-K4A1-B2C3");

        // Finance reçoit la date d'encaissement (receivedOn), pas cotisationDate
        ArgumentCaptor<ApplicationEvent> eventCap = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(eventCap.capture());
        TontineCollectionEvent event = eventCap.getAllValues().stream()
                .filter(TontineCollectionEvent.class::isInstance)
                .map(TontineCollectionEvent.class::cast)
                .findFirst().orElseThrow();
        assertThat(event.getReceivedOn()).isEqualTo(TODAY);
    }

    @Test
    void k4_recordCollection_rejectsCatchupOlderThanMaxDaysAndAmountAboveMaxFactor() {
        TontineSession session = activeSession(1L, 10L);
        TontineMember member = member(51L, session, "COM003", 1000.0);
        when(memberRepository.findById(51L)).thenReturn(Optional.of(member));

        // 1) Rattrapage > 7 jours refusé
        TontineCollectionDto tooOld = new TontineCollectionDto();
        tooOld.setMemberId(51L);
        tooOld.setAmount(1000.0);
        tooOld.setCotisationDate(TODAY.minusDays(10));
        tooOld.setReceivedOn(TODAY);
        assertThatThrownBy(() -> tontineService.recordCollection(tooOld))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("rattrapage");

        // 2) Montant > 5 × mise (plafond par défaut = 5) refusé
        TontineCollectionDto tooHigh = new TontineCollectionDto();
        tooHigh.setMemberId(51L);
        tooHigh.setAmount(6000.0);
        tooHigh.setCotisationDate(TODAY);
        tooHigh.setReceivedOn(TODAY);
        assertThatThrownBy(() -> tontineService.recordCollection(tooHigh))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("plafond");

        // 3) Rattrapage permis de 7 jours (7 mises) : le plafond suit les jours couverts, jamais refusé par lui
        TontineCollectionDto sevenDays = new TontineCollectionDto();
        sevenDays.setMemberId(51L);
        sevenDays.setAmount(7000.0);
        sevenDays.setCotisationDate(TODAY.minusDays(6));
        sevenDays.setReceivedOn(TODAY);
        Throwable sevenDaysOutcome = org.assertj.core.api.Assertions.catchThrowable(
                () -> tontineService.recordCollection(sevenDays));
        assertThat(sevenDaysOutcome == null ? "" : String.valueOf(sevenDaysOutcome.getMessage()))
                .doesNotContain("plafond");
    }

    @Test
    void k3_k13_closedSession_acceptsOfflineCollectionCapturedBeforeEndDate_rejectsLiveCollectionAfterClose() {
        TontineSession closedSession = activeSession(2L, 10L);
        closedSession.setStatus(TontineSessionStatus.CLOSED);
        closedSession.setEndDate(LocalDate.of(2026, 6, 5));
        TontineMember member = member(52L, closedSession, "COM003", 1000.0);
        when(memberRepository.findById(52L)).thenReturn(Optional.of(member));

        // K13 : nouvelle collecte datée après clôture refusée
        TontineCollectionDto afterClose = new TontineCollectionDto();
        afterClose.setMemberId(52L);
        afterClose.setAmount(1000.0);
        afterClose.setCotisationDate(LocalDate.of(2026, 6, 8));
        afterClose.setReceivedOn(TODAY);
        assertThatThrownBy(() -> tontineService.recordCollection(afterClose))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("clôturée");

        // K3 : collecte hors-ligne capturée le 04/06 (avant fin 05/06) synchronisée après clôture acceptée
        when(allocationPolicyResolver.resolve(any())).thenReturn(allocationPolicy);
        when(collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(52L, State.ENABLED))
                .thenReturn(List.of());
        when(collectionRepository.save(any(TontineCollection.class))).thenAnswer(inv -> {
            TontineCollection c = inv.getArgument(0);
            c.setId(902L);
            return c;
        });

        // Une date d'encaissement passée n'est admise que pour une pièce hors ligne du téléphone du commercial.
        TontineCollectionDto webBackdated = new TontineCollectionDto();
        webBackdated.setMemberId(52L);
        webBackdated.setAmount(1000.0);
        webBackdated.setReceivedOn(LocalDate.of(2026, 6, 4));
        assertThatThrownBy(() -> tontineService.recordCollection(webBackdated))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("hors ligne");

        User promoter = mockUser("COM003", false);
        lenient().when(promoter.is("PROMOTER")).thenReturn(true);
        when(userService.getCurrentUser()).thenReturn(promoter);

        // Jamais de date d'encaissement future, même depuis le téléphone.
        TontineCollectionDto future = new TontineCollectionDto();
        future.setMemberId(52L);
        future.setAmount(1000.0);
        future.setReference("OFFLINE-K3-FUTURE");
        future.setReceivedOn(TODAY.plusDays(3));
        assertThatThrownBy(() -> tontineService.recordCollection(future))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("postérieure");

        TontineCollectionDto offlineBeforeEnd = new TontineCollectionDto();
        offlineBeforeEnd.setMemberId(52L);
        offlineBeforeEnd.setAmount(1000.0);
        offlineBeforeEnd.setCotisationDate(LocalDate.of(2026, 6, 4));
        offlineBeforeEnd.setReceivedOn(LocalDate.of(2026, 6, 4));
        offlineBeforeEnd.setReference("OFFLINE-K3-01");
        tontineService.recordCollection(offlineBeforeEnd);

        verify(collectionRepository).save(any(TontineCollection.class));
    }

    // --- K5, K6 : Demande d'annulation COM -> ADM ---

    @Test
    void k5_k6_cancelRequestWorkflow_comRequests_admDecides_refusesWhenOrderUncovered_allowsWhenDeposited() {
        TontineCollectionCancelRequestService cancelService = new TontineCollectionCancelRequestService(
                cancelRequestRepository, collectionRepository, deliveryRepository, tontineService, userService);
        cancelService.setCommercialCashDayPort(commercialCashDayPort);
        cancelService.setClock(FIXED_CLOCK);

        TontineSession session = activeSession(1L, 10L);
        TontineMember member = member(60L, session, "COM003", 1000.0);
        member.setAvailableContribution(TontineMoney.of(36_000.0));
        member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);

        TontineCollection col = new TontineCollection();
        col.setId(300L);
        col.setTontineMember(member);
        col.setAmount(TontineMoney.of(4_000.0));
        col.setCommercialUsername("COM003");
        col.setCotisationDate(TODAY);
        col.setReceivedOn(TODAY);
        col.setState(State.ENABLED);

        User comUser = mockUser("COM003", false);
        when(userService.getCurrentUser()).thenReturn(comUser);
        when(collectionRepository.findById(300L)).thenReturn(Optional.of(col));
        when(cancelRequestRepository.existsByTontineCollectionIdAndStatus(300L, TontineRequestStatus.PENDING))
                .thenReturn(false);
        when(commercialCashDayPort.amounts("COM003", TODAY))
                .thenReturn(new CommercialCashDayAmounts(new BigDecimal("4000"), new BigDecimal("4000"), true));
        when(cancelRequestRepository.save(any(TontineCollectionCancelRequest.class))).thenAnswer(inv -> {
            TontineCollectionCancelRequest r = inv.getArgument(0);
            r.setId(77L);
            return r;
        });

        // K5 : demande acceptée même si déjà versée au guichet
        TontineCollectionCancelRequest req = cancelService.requestCancellation(300L, "Erreur double saisie", null);
        assertThat(req.getStatus()).isEqualTo(TontineRequestStatus.PENDING);
        assertThat(req.getAlreadyDeposited()).isTrue();

        // K6 : approbation ADM refusée si une commande validée (35 000 F) ne serait plus couverte (36 000 - 4 000 = 32 000)
        TontineDelivery validatedOrder = new TontineDelivery();
        validatedOrder.setTotalAmount(TontineMoney.of(35_000.0));
        when(cancelRequestRepository.findById(77L)).thenReturn(Optional.of(req));
        when(deliveryRepository.findByTontineMemberId(60L)).thenReturn(Optional.of(validatedOrder));
        User admUser = mockUser("admin", true);
        when(userService.getCurrentUser()).thenReturn(admUser);

        assertThatThrownBy(() -> cancelService.decide(77L, true, "OK"))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("commande")
                .hasMessageContaining("35 000");

        // Refus ADM fonctionne avec motif
        TontineCollectionCancelRequest rejected = cancelService.decide(77L, false, "Commande validée déjà couverte");
        assertThat(rejected.getStatus()).isEqualTo(TontineRequestStatus.REJECTED);
        assertThat(rejected.getDecidedBy()).isEqualTo("admin");
    }

    // --- K8, K9 : Stock commercial continu FIFO ---

    @Test
    void k8_k9_commercialStockGateway_rejectsShortageBeforeWrite_andReturnsFifoPurchaseCost() {
        CommercialStockTontineGateway gateway = new CommercialStockTontineGateway(commercialStockFacade);
        Articles art = new Articles();
        art.setId(5L);
        art.setName("Riz 25kg");

        com.optimize.elykia.sale.domain.CreditArticles line = new com.optimize.elykia.sale.domain.CreditArticles();
        line.setArticles(art);
        line.setQuantity(2);
        line.setUnitPrice(18_000.0);

        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(12L);
        delivery.setCommercialUsername("COM003");
        List<com.optimize.elykia.sale.domain.CreditArticles> lines = List.of(line);

        // K9 : rupture -> refuse avant toute consommation
        when(commercialStockFacade.availableQuantity("COM003", 5L, StockActivityType.TONTINE)).thenReturn(1);
        when(commercialStockFacade.reservedForPendingReturns("COM003", 5L, StockActivityType.TONTINE)).thenReturn(0);
        assertThatThrownBy(() -> gateway.assertAvailability(lines, "COM003"))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("Stock tontine insuffisant");
        verify(commercialStockFacade, never()).consume(any());

        // K8 : stock disponible -> vérifie disponibilité, consomme FIFO et renvoie le coût d'achat exact
        when(commercialStockFacade.availableQuantity("COM003", 5L, StockActivityType.TONTINE)).thenReturn(5);
        gateway.assertAvailability(lines, "COM003");
        when(commercialStockFacade.consume(any(ConsumeStockCommand.class)))
                .thenReturn(new CommercialStockConsumptionResult(
                        100L, 2, 15_000.0, 18_000.0, 30_000.0, 36_000.0, 6_000.0, 3, List.of()));

        double totalPurchaseCost = gateway.consumeForDelivery(
                lines, "COM003", 999L, "TNT-001", delivery, TODAY, "COM003");
        assertThat(totalPurchaseCost).isEqualTo(30_000.0);
        assertThat(line.getSaleLine().getLinePurchaseAmount()).isEqualTo(30_000.0);
        assertThat(line.getSaleLine().getLineMargin()).isEqualTo(6_000.0);
    }

    // --- K12, K14, K18, K19 : Clôture session, prolongation, réouverture ADM, solde sans livraison, PDF ---

    @Test
    void k12_k14_k18_k19_closureChecklist_extension_admReopen_settlementAndSessionEnded_plusClosurePdf() {
        TontineSessionClosureService closureService = new TontineSessionClosureService(
                sessionRepository, memberRepository, collectionRepository, closureRepository,
                cancelRequestRepository, syncRejectionRepository, userService, settings);
        closureService.setClock(FIXED_CLOCK);
        closureService.setTemplateEngine(templateEngine);
        closureService.setPdfHtmlRenderer(pdfHtmlRenderer);

        TontineSession session = activeSession(100L, 10L);
        TontineMember m1 = member(101L, session, "COM003", 1000.0);
        m1.setTotalContribution(TontineMoney.of(31_000.0));
        m1.setSocietyShare(TontineMoney.of(1_000.0));
        m1.setAvailableContribution(TontineMoney.of(30_000.0));
        m1.setCarnetVerified(true);

        User adminUser = mockUser("admin", true);
        when(sessionRepository.findById(100L)).thenReturn(Optional.of(session));
        when(sessionRepository.lockById(100L)).thenReturn(Optional.of(session));
        when(memberRepository.findByTontineSessionIdAndState(100L, State.ENABLED)).thenReturn(List.of(m1));
        when(memberRepository.findByTontineSessionIdAndState(eq(100L), eq(State.ENABLED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(m1)));
        when(closureRepository.save(any(TontineSessionClosure.class))).thenAnswer(inv -> inv.getArgument(0));
        when(sessionRepository.save(any(TontineSession.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userService.getCurrentUser()).thenReturn(adminUser);

        // 7-point checklist en lecture seule
        TontineSessionClosureService.SessionClosureCheckReport report = closureService.computeChecks(100L);
        assertThat(report.checks()).hasSize(7);
        assertThat(report.totalSavings().subtract(report.totalSocietyShare()).subtract(report.totalAvailable()))
                .isEqualByComparingTo("0.00");

        // Prolongation motivée
        closureService.extendSession(100L, LocalDate.of(2026, 12, 15), "Fêtes de fin d'année");
        assertThat(session.effectiveEndDate()).isEqualTo(LocalDate.of(2026, 12, 15));

        // Clôture
        TontineSessionClosure closedTrace = closureService.closeSession(100L, false, "Clôture normale");
        assertThat(session.getStatus()).isEqualTo(TontineSessionStatus.CLOSED);
        assertThat(m1.getDeliveryStatus()).isEqualTo(TontineMemberDeliveryStatus.PENDING);
        assertThat(closedTrace.getTotalAvailable()).isEqualByComparingTo("30000.00");

        // Fiche de clôture PDF (style Elykia)
        byte[] pdf = closureService.generateClosureSheetPdf(100L);
        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");

        // Solde sans livraison (K18, K19) -> crédite compte client + trace + session passe ENDED
        TontineMemberSettlementService settlementService = new TontineMemberSettlementService(
                memberRepository, deliveryRepository, settlementRepository,
                clientAccountService, clientService, userService, closureService);
        settlementService.setClock(FIXED_CLOCK);

        when(memberRepository.findByIdForUpdate(101L)).thenReturn(Optional.of(m1));
        when(deliveryRepository.findByTontineMemberId(101L)).thenReturn(Optional.empty());
        when(settlementRepository.save(any(TontineMemberSettlement.class))).thenAnswer(inv -> {
            TontineMemberSettlement s = inv.getArgument(0);
            s.setId(500L);
            return s;
        });
        ClientAccountMovement movement = new ClientAccountMovement();
        movement.setId(777L);
        when(clientAccountService.deposit(
                eq(m1.getClient()), eq(new BigDecimal("30000.00")), eq("TONTINE_SETTLEMENT_DEPOSIT"),
                isNull(), anyString(), anyString(), eq(500L))).thenReturn(movement);

        TontineMemberSettlement settlement = settlementService.settleWithoutDelivery(101L, "Déménagement définitif");
        assertThat(m1.getDeliveryStatus()).isEqualTo(TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY);
        assertThat(settlement.getSocietyShareRetained()).isEqualByComparingTo("1000.00");
        assertThat(settlement.getNetCredited()).isEqualByComparingTo("30000.00");
        assertThat(settlement.getTreasuryVoucherReference()).startsWith("VT-TONTINE-");
        assertThat(settlement.getClientAccountMovementId()).isEqualTo(777L);
        // K19 : le solde n'est plus écrit par la tontine ; la pièce et le crédit passent par deposit().
        verify(clientAccountService).deposit(
                eq(m1.getClient()), eq(new BigDecimal("30000.00")), eq("TONTINE_SETTLEMENT_DEPOSIT"),
                isNull(), eq(settlement.getReference()), eq(settlement.getTreasuryVoucherReference()), eq(500L));
        // Tous les membres sont terminaux -> session auto-soldée ENDED (K18)
        assertThat(session.getStatus()).isEqualTo(TontineSessionStatus.ENDED);

        // K14 : réouverture après remise/solde exige confirmAfterDeliveries=true
        session.setStatus(TontineSessionStatus.CLOSED);
        m1.setDeliveryStatus(TontineMemberDeliveryStatus.DELIVERED);
        when(memberRepository.countByTontineSessionIdAndStateAndDeliveryStatus(
                100L, State.ENABLED, TontineMemberDeliveryStatus.DELIVERED)).thenReturn(1L);
        assertThatThrownBy(() -> closureService.reopenSession(100L, "Erreur", false))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("livrés ou soldés");
        closureService.reopenSession(100L, "Décision exceptionnelle ADM", true);
        assertThat(session.getStatus()).isEqualTo(TontineSessionStatus.ACTIVE);
    }

    // --- K16, Lot 5 : Reçu PDF de cotisation + vérification code + isolement agence ---

    @Test
    void k16_collectionReceiptPdf_generatesValidPdf_verifiesCode_andEnforcesAgencyScope() {
        TontineCollectionReceiptPdfService pdfService = new TontineCollectionReceiptPdfService(
                collectionRepository, deliveryReferenceService, userService, templateEngine, pdfHtmlRenderer);

        TontineSession session = activeSession(1L, 10L);
        TontineMember m = member(70L, session, "COM003", 1000.0);
        m.setAvailableContribution(TontineMoney.of(25_000.0));
        TontineCollection col = new TontineCollection();
        col.setId(88L);
        col.setTontineMember(m);
        col.setAmount(TontineMoney.of(2000.0));
        col.setReference("COL-088");
        col.setCommercialUsername("COM003");
        col.setCotisationDate(TODAY);
        col.setReceivedOn(TODAY);
        col.setCollectionDate(TODAY.atTime(9, 15));
        col.setAuthenticityCode("ELY-4A7B-9C2D");
        col.setState(State.ENABLED);

        User adminUser = mockUser("admin", true);
        when(collectionRepository.findById(88L)).thenReturn(Optional.of(col));
        when(collectionRepository.findByAuthenticityCode("ELY-4A7B-9C2D")).thenReturn(Optional.of(col));
        when(userService.getCurrentUser()).thenReturn(adminUser);

        AgencyContext.setCurrentAgencyId(10L);
        byte[] pdf = pdfService.generate(88L);
        assertThat(pdf).isNotEmpty();
        assertThat(new String(pdf, 0, 4)).isEqualTo("%PDF");

        var verified = pdfService.verify("ely-4a7b-9c2d");
        assertThat(verified.found()).isTrue();
        assertThat(verified.reference()).isEqualTo("COL-088");

        // K16 : autre agence refusée
        AgencyContext.setCurrentAgencyId(99L);
        assertThatThrownBy(() -> pdfService.generate(88L))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("Accès non autorisé");
        assertThat(pdfService.verify("ELY-4A7B-9C2D").found()).isFalse();
    }

    // --- Lot 6 : Double validation GES + ADM (four-eyes) ---

    @Test
    void lot6_adminToolApproval_enforcesFourEyesRule() {
        TontineAdminToolApprovalService approvalService = new TontineAdminToolApprovalService(
                adminToolApprovalRepository, userService);
        approvalService.setClock(FIXED_CLOCK);

        when(adminToolApprovalRepository.save(any(TontineAdminToolApproval.class))).thenAnswer(inv -> {
            TontineAdminToolApproval a = inv.getArgument(0);
            a.setId(15L);
            return a;
        });

        User gesUser = mockUser("ges01", false);
        when(userService.getCurrentUser()).thenReturn(gesUser);
        TontineAdminToolApproval req = approvalService.requestApproval(
                "COLLECTION_RESET", "COM003 · 2026", "COM003", 2026, "118 collectes · 148 000 F", "Correction audit");
        assertThat(req.getStatus()).isEqualTo(TontineAdminToolStatus.REQUESTED);

        // Le demandeur ne peut pas s'auto-approuver
        when(adminToolApprovalRepository.findById(15L)).thenReturn(Optional.of(req));
        assertThatThrownBy(() -> approvalService.decide(15L, true, "Auto"))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("Double validation");

        // Un ADM distinct peut approuver
        User admUser = mockUser("adm01", true);
        when(userService.getCurrentUser()).thenReturn(admUser);
        TontineAdminToolApproval approved = approvalService.decide(15L, true, "Validé");
        assertThat(approved.getStatus()).isEqualTo(TontineAdminToolStatus.APPROVED);
        assertThat(approved.getApprovedBy()).isEqualTo("adm01");
    }

    // --- Lot 10 : Libre-service espace client & 3 lignes clôture des ventes ---

    @Test
    void lot10_selfServiceMembershipRequest_andSaleDayClosureContributor() {
        TontineProjectedBalanceCalculator proj = new TontineProjectedBalanceCalculator(
                new TontineAmountHistoryHelper(parameterService), FIXED_CLOCK);
        TontineService mockedTontine = mock(TontineService.class);
        TontineMembershipRequestService reqService = new TontineMembershipRequestService(
                membershipRequestRepository, sessionRepository, memberRepository,
                collectionRepository, deliveryRepository, proj,
                clientService, mockedTontine, userService, mock(TontinePackRepository.class),
                mock(TontineMembershipFeeService.class));
        reqService.setClock(FIXED_CLOCK);

        TontineSession session = activeSession(1L, 10L);
        Client client = new Client();
        client.setId(42L);
        client.setFirstname("Edem");
        client.setLastname("KOSSI");
        client.setAgencyId(10L);
        client.setActivationStatus(com.optimize.elykia.client.enumeration.ClientActivationStatus.ACTIVE);

        when(clientService.getById(42L)).thenReturn(client);
        when(sessionRepository.findById(1L)).thenReturn(Optional.of(session));
        when(memberRepository.findByTontineSession_IdAndClient_IdAndState(1L, 42L, State.ENABLED)).thenReturn(Optional.empty());
        when(membershipRequestRepository.existsByClientIdAndTontineSessionIdAndStatus(42L, 1L, TontineRequestStatus.PENDING))
                .thenReturn(false);
        when(membershipRequestRepository.save(any(TontineMembershipRequest.class))).thenAnswer(inv -> {
            TontineMembershipRequest r = inv.getArgument(0);
            r.setId(301L);
            return r;
        });

        TontineMembershipRequest submitted = reqService.submit(42L, 1L, TontineMemberFrequency.DAILY, new BigDecimal("1000"), "Inscription web");
        assertThat(submitted.getStatus()).isEqualTo(TontineRequestStatus.PENDING);

        User secUser = mockUser("sec01", false);
        when(membershipRequestRepository.findById(301L)).thenReturn(Optional.of(submitted));
        when(userService.getCurrentUser()).thenReturn(secUser);
        when(mockedTontine.registerMember(any(), eq(TontineMemberRegistrationSource.CUSTOMER_SPACE)))
                .thenReturn(TontineMemberRespDto.fromId(888L));

        TontineMembershipRequest approved = reqService.decide(301L, true, "COM003", "Validée");
        assertThat(approved.getStatus()).isEqualTo(TontineRequestStatus.APPROVED);
        assertThat(approved.getCreatedMemberId()).isEqualTo(888L);
        assertThat(client.getTontineCollector()).isEqualTo("COM003");

        // Lot 10 §5.10 : 3 avertissements non bloquants dans la clôture des ventes du jour
        when(syncRejectionRepository.countByAgencyIdAndItemTypeAndRejectedAtBetweenAndResolvedAtIsNull(
                eq(10L), eq(TontineSyncItemType.COLLECTION), any(), any())).thenReturn(2L);
        when(cancelRequestRepository.countByAgencyIdAndStatus(10L, TontineRequestStatus.PENDING)).thenReturn(1L);
        when(syncRejectionRepository.countByAgencyIdAndItemTypeAndRejectedAtBetweenAndResolvedAtIsNull(
                eq(10L), eq(TontineSyncItemType.DELIVERY), any(), any())).thenReturn(0L);
        when(syncRejectionRepository.countByAgencyIdAndItemTypeAndRejectedAtBetweenAndResolvedAtIsNull(
                eq(10L), eq(TontineSyncItemType.ORDER), any(), any())).thenReturn(0L);
        when(deliveryConflictRepository.countByOutcomeAndFirstSeenAtGreaterThanEqual(
                eq(TontineDeliveryConflictOutcome.REJECTED), any())).thenReturn(0L);

        TontineSaleDayClosureContributor contributor = new TontineSaleDayClosureContributor(
                syncRejectionRepository, cancelRequestRepository, deliveryConflictRepository);
        List<SaleDayCheckView> checks = contributor.additionalChecks(10L, TODAY);
        assertThat(checks).hasSize(3);
        assertThat(checks).allMatch(c -> !c.blocking());
        assertThat(checks.get(0).ok()).isFalse();
        assertThat(checks.get(1).ok()).isFalse();
        assertThat(checks.get(2).ok()).isTrue();
    }

    // --- Helpers ---

    private static TontineSession activeSession(Long id, Long agencyId) {
        TontineSession s = new TontineSession();
        s.setId(id);
        s.setAgencyId(agencyId);
        s.setYear(2026);
        s.setKind(TontineSessionKind.ANNUAL);
        s.setName("Session annuelle 2026");
        s.setCode("ANNUELLE-2026");
        s.setStartDate(LocalDate.of(2026, 2, 1));
        s.setEndDate(LocalDate.of(2026, 11, 30));
        s.setStatus(TontineSessionStatus.ACTIVE);
        s.setAutoCloseEnabled(Boolean.TRUE);
        return s;
    }

    private static TontineMember member(Long id, TontineSession session, String collector, double stake) {
        Account acc = new Account();
        acc.setId(id);
        acc.setAccountBalance(0.0);
        Client c = new Client();
        c.setId(id);
        c.setFirstname("Adjoa");
        c.setLastname("LAWSON");
        c.setTontineCollector(collector);
        c.setCollector(collector);
        c.setAgencyId(session.getAgencyId());
        c.setAccount(acc);

        TontineMember m = new TontineMember();
        m.setId(id);
        m.setClient(c);
        m.setTontineSession(session);
        m.setAmount(TontineMoney.of(stake));
        m.setFrequency(TontineMemberFrequency.DAILY);
        m.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        m.setRegistrationDate(LocalDateTime.of(2026, 2, 1, 8, 0));
        m.setState(State.ENABLED);
        return m;
    }

    private static User mockUser(String username, boolean admin) {
        User u = mock(User.class);
        lenient().when(u.getUsername()).thenReturn(username);
        lenient().when(u.is("ADMIN")).thenReturn(admin);
        return u;
    }
}
