package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.commercialstock.api.CommercialStockFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockPositionView;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.shared.navigation.NavigationContracts;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Tests unitaires ciblés pour TontineDashboardV2Service, TontineSyncRejectionService,
 * TontineSettings et TontineNavigationProvider (Lots 5–6).
 */
@ExtendWith(MockitoExtension.class)
class TontineDashboardAndServicesUnitTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-06-10T10:30:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 10);

    @Mock
    private TontineSessionRepository sessionRepository;
    @Mock
    private TontineMemberRepository memberRepository;
    @Mock
    private TontineCollectionRepository collectionRepository;
    @Mock
    private TontineDeliveryRepository deliveryRepository;
    @Mock
    private TontineSyncRejectionRepository syncRejectionRepository;
    @Mock
    private TontineCollectionCancelRequestRepository cancelRequestRepository;
    @Mock
    private TontineMembershipRequestRepository membershipRequestRepository;
    @Mock
    private TontineMemberSettlementRepository settlementRepository;
    @Mock
    private TontineDeliveryConflictRepository conflictRepository;
    @Mock
    private CommercialStockFacade commercialStockFacade;
    @Mock
    private ParameterService parameterService;

    @BeforeEach
    void setUp() {
        AgencyContext.setCurrentAgencyId(10L);
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    // --- TontineDashboardV2Service ---

    @Test
    void dashboardV2_computesEngagementCoverageDormantsPipelineAndAttentions() {
        TontineSettings settings = new TontineSettings(parameterService);
        when(parameterService.getValue(TontineSettings.DORMANT_DAYS)).thenReturn("15");

        TontineDashboardV2Service service = new TontineDashboardV2Service(
                sessionRepository, memberRepository, collectionRepository, deliveryRepository,
                syncRejectionRepository, cancelRequestRepository, membershipRequestRepository,
                settlementRepository, settings);
        service.setCommercialStockFacade(commercialStockFacade);
        service.setClock(FIXED_CLOCK);

        TontineSession session = new TontineSession();
        session.setId(1L);
        session.setAgencyId(10L);
        session.setName("Tontine 2026");
        session.setYear(2026);
        session.setKind(TontineSessionKind.ANNUAL);
        session.setStatus(TontineSessionStatus.ACTIVE);
        session.setStartDate(LocalDate.of(2026, 1, 1));
        session.setEndDate(TODAY.plusDays(3)); // Dans les 7 jours -> attention session-closure

        TontineSession otherAgencySession = new TontineSession();
        otherAgencySession.setId(2L);
        otherAgencySession.setAgencyId(99L);
        otherAgencySession.setYear(2026);
        otherAgencySession.setStatus(TontineSessionStatus.ACTIVE);

        when(sessionRepository.findAll()).thenReturn(List.of(session, otherAgencySession));

        // 6 membres couvrant tous les statuts du pipeline
        TontineMember mDormant = member(1L, session, "COM001", 1000.0, 10_000.0, 1_000.0, 9_000.0,
                TontineMemberDeliveryStatus.SESSION_INPROGRESS, false, TontineSocietyShareStatus.AUTO, null);
        TontineMember mPending = member(2L, session, "COM001", 1000.0, 20_000.0, 1_000.0, 19_000.0,
                TontineMemberDeliveryStatus.PENDING, true, TontineSocietyShareStatus.CONFIRMED, null);
        TontineMember mAwaiting = member(3L, session, "COM002", 1000.0, 30_000.0, 1_000.0, 29_000.0,
                TontineMemberDeliveryStatus.ORDER_AWAITING, true, TontineSocietyShareStatus.CONFIRMED,
                delivery(28_000.0, 1_000.0));
        TontineMember mValidated = member(4L, session, "COM002", 1000.0, 40_000.0, 1_000.0, 39_000.0,
                TontineMemberDeliveryStatus.VALIDATED, true, TontineSocietyShareStatus.CONFIRMED,
                delivery(35_000.0, 4_000.0));
        TontineMember mReady = member(5L, session, "COM001", 1000.0, 50_000.0, 1_000.0, 49_000.0,
                TontineMemberDeliveryStatus.READY, true, TontineSocietyShareStatus.CONFIRMED,
                delivery(45_000.0, 4_000.0));
        TontineMember mDelivered = member(6L, session, "COM001", 1000.0, 60_000.0, 1_000.0, 59_000.0,
                TontineMemberDeliveryStatus.DELIVERED, true, TontineSocietyShareStatus.CONFIRMED,
                delivery(55_000.0, 4_000.0));
        TontineMember mSettled = member(7L, session, "COM002", 1000.0, 15_000.0, 1_000.0, 14_000.0,
                TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY, true, TontineSocietyShareStatus.CONFIRMED, null);

        when(memberRepository.findByTontineSessionIdAndState(1L, State.ENABLED))
                .thenReturn(List.of(mDormant, mPending, mAwaiting, mValidated, mReady, mDelivered, mSettled));

        List<Object[]> lastDates = new ArrayList<>();
        lastDates.add(new Object[]{1L, TODAY.minusDays(25)}); // Dormant (> 15j)
        when(collectionRepository.findLastCotisationDateByMemberForSession(1L, State.ENABLED)).thenReturn(lastDates);
        when(collectionRepository.sumAmountByDateRange(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(45_000.0);

        when(commercialStockFacade.getPositions("COM001", StockActivityType.TONTINE, true)).thenReturn(List.of(
                new CommercialStockPositionView(1L, "COM001", 10L, StockActivityType.TONTINE, 5, 8_000.0, 10_000.0, List.of())));
        when(commercialStockFacade.getPositions("COM002", StockActivityType.TONTINE, true)).thenReturn(List.of(
                new CommercialStockPositionView(2L, "COM002", 11L, StockActivityType.TONTINE, 2, 12_000.0, null, List.of())));

        when(syncRejectionRepository.countByAgencyIdAndResolvedAtIsNull(10L)).thenReturn(2L);
        when(cancelRequestRepository.countByAgencyIdAndStatus(10L, TontineRequestStatus.PENDING)).thenReturn(1L);
        when(membershipRequestRepository.countByAgencyIdAndStatus(10L, TontineRequestStatus.PENDING)).thenReturn(3L);

        TontineDashboardV2Service.TontineDashboardView view = service.getDashboard(null, "MONTH");

        assertThat(view.agencyId()).isEqualTo(10L);
        assertThat(view.sessionId()).isEqualTo(1L);
        assertThat(view.activeSessionsCount()).isEqualTo(1L);
        assertThat(view.totalMembersCount()).isEqualTo(7L);
        assertThat(view.activeMembersCount()).isEqualTo(5L); // 7 - delivered - settled
        assertThat(view.heldSavings()).isEqualByComparingTo("145000.00"); // 9+19+29+39+49
        assertThat(view.acquiredSocietyShare()).isEqualByComparingTo("7000.00");
        assertThat(view.totalGrossSavings()).isEqualByComparingTo("225000.00");
        assertThat(view.validatedOrdersAmount()).isEqualByComparingTo("80000.00"); // 35k + 45k
        assertThat(view.continuousTontineStockValue()).isEqualByComparingTo("74000.00"); // 5*10k + 2*12k
        assertThat(view.tontineMerchandiseRevenue()).isEqualByComparingTo("55000.00");
        assertThat(view.totalReliquat()).isEqualByComparingTo("4000.00");
        assertThat(view.dormantMembersCount()).isEqualTo(1L);
        assertThat(view.ordersToPlaceCount()).isEqualTo(1L);
        assertThat(view.ordersAwaitingValidationCount()).isEqualTo(1L);
        assertThat(view.ordersValidatedCount()).isEqualTo(1L);
        assertThat(view.ordersReadyCount()).isEqualTo(1L);
        assertThat(view.ordersDeliveredCount()).isEqualTo(1L);
        assertThat(view.settledNoDeliveryCount()).isEqualTo(1L);
        assertThat(view.carnetVerifiedCount()).isEqualTo(6L);
        assertThat(view.societyShareUnvalidatedCount()).isEqualTo(1L);
        assertThat(view.attentions()).extracting(TontineDashboardV2Service.DashboardAttentionItem::id)
                .containsExactlyInAnyOrder(
                        "session-closure", "cancel-requests", "membership-requests",
                        "sync-rejections", "orders-awaiting", "dormant-members");
    }

    @Test
    void dashboardV2_handlesEmptyAgencyAndGlobalScopeAndExplicitSession() {
        AgencyContext.clear();
        TontineSettings settings = new TontineSettings(parameterService);
        TontineDashboardV2Service service = new TontineDashboardV2Service(
                sessionRepository, memberRepository, collectionRepository, deliveryRepository,
                syncRejectionRepository, cancelRequestRepository, membershipRequestRepository,
                settlementRepository, settings);
        service.setClock(FIXED_CLOCK);

        when(sessionRepository.findAll()).thenReturn(List.of());
        TontineDashboardV2Service.TontineDashboardView emptyView = service.getDashboard(999L, null);
        assertThat(emptyView.sessionId()).isNull();
        assertThat(emptyView.totalMembersCount()).isZero();
        assertThat(emptyView.merchandiseCoverageRate()).isEqualByComparingTo("0.00");
        assertThat(emptyView.carnetCoverageRate()).isEqualByComparingTo("0.00");
        assertThat(emptyView.attentions()).isEmpty();
    }

    // --- TontineSyncRejectionService ---

    @Test
    void syncRejectionService_recordsResolvesAndSearches() {
        TontineSyncRejectionService service = new TontineSyncRejectionService(syncRejectionRepository);
        service.setClock(FIXED_CLOCK);

        when(syncRejectionRepository.save(any(TontineSyncRejection.class))).thenAnswer(inv -> {
            TontineSyncRejection r = inv.getArgument(0);
            r.setId(42L);
            return r;
        });

        TontineSyncRejection saved = service.recordRejection(
                null, " COM003 ", TontineSyncItemType.COLLECTION, " REF-99 ",
                55L, 1L, 400, "CATCHUP_EXCEEDED", "Ancienneté dépassée", "{\"amount\":1000}");
        assertThat(saved.getAgencyId()).isEqualTo(10L);
        assertThat(saved.getCommercialUsername()).isEqualTo("COM003");
        assertThat(saved.getMobileReference()).isEqualTo("REF-99");
        assertThat(saved.getRejectedAt()).isEqualTo(LocalDateTime.of(2026, 6, 10, 10, 30));

        // Blank ref / null type -> 0 resolved
        assertThat(service.markResolved(" ", TontineSyncItemType.COLLECTION, 1L)).isZero();
        assertThat(service.markResolved("REF-99", null, 1L)).isZero();

        // No open rows -> 0 resolved
        when(syncRejectionRepository.findByMobileReferenceAndItemTypeAndResolvedAtIsNull("REF-NONE", TontineSyncItemType.COLLECTION))
                .thenReturn(List.of());
        assertThat(service.markResolved("REF-NONE", TontineSyncItemType.COLLECTION, 1L)).isZero();

        // Open row -> marked resolved
        when(syncRejectionRepository.findByMobileReferenceAndItemTypeAndResolvedAtIsNull("REF-99", TontineSyncItemType.COLLECTION))
                .thenReturn(List.of(saved));
        assertThat(service.markResolved("REF-99", TontineSyncItemType.COLLECTION, 901L)).isEqualTo(1);
        assertThat(saved.getResolvedEntityId()).isEqualTo(901L);
        assertThat(saved.getResolvedAt()).isEqualTo(LocalDateTime.of(2026, 6, 10, 10, 30));

        Page<TontineSyncRejection> page = new PageImpl<>(List.of(saved));
        when(syncRejectionRepository.search(eq(10L), eq("COM003"), eq(TontineSyncItemType.COLLECTION),
                eq(true), isNull(), isNull(), any())).thenReturn(page);
        Page<TontineSyncRejection> result = service.search(
                null, " COM003 ", TontineSyncItemType.COLLECTION, true, null, null, PageRequest.of(0, 20));
        assertThat(result.getContent()).hasSize(1);
    }

    // --- TontineSettings ---

    @Test
    void tontineSettings_readsFallbacksValidatesBoundsAndUpserts() {
        TontineSettings settings = new TontineSettings(parameterService);

        // Valeurs par défaut quand absent ou invalide
        when(parameterService.isEnabled(TontineSettings.ORDER_AUTO_VALIDATION)).thenReturn(false);
        when(parameterService.getValue(TontineSettings.CATCHUP_MAX_DAYS)).thenReturn("invalid");
        when(parameterService.getValue(TontineSettings.DORMANT_DAYS)).thenReturn("0");
        when(parameterService.getValue(TontineSettings.COLLECTION_MAX_FACTOR)).thenReturn("");
        when(parameterService.getValue(TontineSettings.AUTO_CLOSE_ENABLED)).thenReturn(null);

        TontineSettings.TontineSettingsSnapshot snap = settings.snapshot();
        assertThat(snap.orderAutoValidation()).isFalse();
        assertThat(snap.catchupMaxDays()).isEqualTo(7);
        assertThat(snap.dormantDays()).isEqualTo(15);
        assertThat(snap.collectionMaxFactor()).isEqualTo(5);
        assertThat(snap.autoCloseEnabled()).isTrue();
        assertThat(snap.societySharePolicy()).isEqualTo("V3");

        // Validations bornes
        assertThatThrownBy(() -> settings.update(null, -1, null, null, null))
                .isInstanceOf(CustomValidationException.class);
        assertThatThrownBy(() -> settings.update(null, null, 0, null, null))
                .isInstanceOf(CustomValidationException.class);
        assertThatThrownBy(() -> settings.update(null, null, null, 101, null))
                .isInstanceOf(CustomValidationException.class);

        // Upsert (création et mise à jour)
        Parameter existing = new Parameter();
        existing.setId(77L);
        existing.setKey(TontineSettings.CATCHUP_MAX_DAYS);
        when(parameterService.findByKey(TontineSettings.CATCHUP_MAX_DAYS)).thenReturn(Optional.of(existing));
        when(parameterService.findByKey(TontineSettings.DORMANT_DAYS)).thenReturn(Optional.empty());
        when(parameterService.findByKey(TontineSettings.COLLECTION_MAX_FACTOR)).thenReturn(Optional.empty());
        when(parameterService.findByKey(TontineSettings.ORDER_AUTO_VALIDATION)).thenReturn(Optional.empty());
        when(parameterService.findByKey(TontineSettings.AUTO_CLOSE_ENABLED)).thenReturn(Optional.empty());

        settings.update(true, 10, 20, 4, false);
        verify(parameterService).update(eq(77L), eq("10"), anyString());
        verify(parameterService, times(4)).create(any(Parameter.class));
    }

    // --- TontineNavigationProvider ---

    @Test
    void navigationProvider_returnsAttentionPointsAndBadgesByScope() {
        TontineNavigationProvider provider = new TontineNavigationProvider(conflictRepository);
        provider.setCancelRequestRepository(cancelRequestRepository);
        provider.setMembershipRequestRepository(membershipRequestRepository);
        provider.setSyncRejectionRepository(syncRejectionRepository);

        // Utilisateur global admin (agencyId == null)
        NavigationContracts.NavigationUserContext globalAdmin = new NavigationContracts.NavigationUserContext(
                "admin", null, Set.of("ROLE_ADMIN"));
        when(conflictRepository.countByOutcomeAndFirstSeenAtGreaterThanEqual(
                eq(TontineDeliveryConflictOutcome.REJECTED), any(LocalDateTime.class))).thenReturn(2L);
        when(conflictRepository.countByFirstSeenAtGreaterThanEqual(any(LocalDateTime.class))).thenReturn(3L);
        when(cancelRequestRepository.countByStatus(TontineRequestStatus.PENDING)).thenReturn(1L);
        when(membershipRequestRepository.countByStatus(TontineRequestStatus.PENDING)).thenReturn(2L);
        when(syncRejectionRepository.countByResolvedAtIsNull()).thenReturn(4L);

        List<NavigationContracts.AttentionPointDto> globalPoints = provider.provideAttentionPoints(globalAdmin);
        assertThat(globalPoints).extracting(NavigationContracts.AttentionPointDto::id)
                .containsExactlyInAnyOrder(
                        "tontine-conflicts", "tontine-cancel-requests",
                        "tontine-membership-requests", "tontine-sync-rejections");
        Map<String, Long> globalBadges = provider.provideBadges(globalAdmin);
        assertThat(globalBadges).containsEntry("tontine.doublons", 3L)
                .containsEntry("tontine.inbox", 7L);

        // Utilisateur scopé agence (ne voit pas doublons globaux, voit compteurs agence)
        NavigationContracts.NavigationUserContext agencyUser = new NavigationContracts.NavigationUserContext(
                "gest", 10L, Set.of("ROLE_CONSULT_TONTINE"));
        when(cancelRequestRepository.countByAgencyIdAndStatus(10L, TontineRequestStatus.PENDING)).thenReturn(1L);
        when(membershipRequestRepository.countByAgencyIdAndStatus(10L, TontineRequestStatus.PENDING)).thenReturn(0L);
        when(syncRejectionRepository.countByAgencyIdAndResolvedAtIsNull(10L)).thenReturn(2L);

        List<NavigationContracts.AttentionPointDto> agencyPoints = provider.provideAttentionPoints(agencyUser);
        assertThat(agencyPoints).extracting(NavigationContracts.AttentionPointDto::id)
                .containsExactlyInAnyOrder("tontine-cancel-requests", "tontine-sync-rejections");
        assertThat(provider.provideBadges(agencyUser)).containsEntry("tontine.inbox", 3L)
                .doesNotContainKey("tontine.doublons");

        // Utilisateur sans droits tontine
        NavigationContracts.NavigationUserContext other = new NavigationContracts.NavigationUserContext(
                "other", 10L, Set.of("ROLE_SALES"));
        assertThat(provider.provideAttentionPoints(other)).isEmpty();
        assertThat(provider.provideBadges(other)).isEmpty();
    }

    private TontineMember member(
            Long id,
            TontineSession session,
            String commercial,
            double mise,
            double gross,
            double share,
            double available,
            TontineMemberDeliveryStatus status,
            boolean carnetVerified,
            TontineSocietyShareStatus shareStatus,
            TontineDelivery delivery) {
        Client client = new Client();
        client.setId(id + 100);
        client.setTontineCollector(commercial);
        TontineMember m = new TontineMember();
        m.setId(id);
        m.setTontineSession(session);
        m.setClient(client);
        m.setAmount(TontineMoney.of(mise));
        m.setTotalContribution(TontineMoney.of(gross));
        m.setSocietyShare(TontineMoney.of(share));
        m.setAvailableContribution(TontineMoney.of(available));
        m.setDeliveryStatus(status);
        m.setCarnetVerified(carnetVerified);
        m.setSocietyShareStatus(shareStatus);
        m.setRegistrationDate(LocalDateTime.of(2026, 2, 1, 9, 0));
        m.setDelivery(delivery);
        return m;
    }

    private TontineDelivery delivery(double totalAmount, double remainingBalance) {
        TontineDelivery d = new TontineDelivery();
        d.setTotalAmount(TontineMoney.of(totalAmount));
        d.setRemainingBalance(TontineMoney.of(remainingBalance));
        return d;
    }
}
