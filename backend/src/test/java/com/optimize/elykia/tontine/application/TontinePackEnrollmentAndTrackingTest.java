package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.*;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TontinePackEnrollmentAndTrackingTest {

    @Mock private TontinePackRepository packRepository;
    @Mock private TontineMemberRepository memberRepository;
    @Mock private TontineMemberPackHistoryRepository packHistoryRepository;
    @Mock private TontineSessionRepository sessionRepository;
    @Mock private TontineDeliveryRepository deliveryRepository;
    @Mock private TontinePackSubstitutionRequestRepository substitutionRepository;
    @Mock private TontinePackNeedSnapshotRepository needSnapshotRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private TontineProjectedBalanceCalculator projectedBalanceCalculator;
    @Mock private TontineSettings settings;

    private TontinePackEnrollmentService enrollmentService;
    @Mock private com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository memberPackRepository;
    private TontinePackTrackingAndDeliveryService trackingService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2027-03-15T10:00:00Z"), ZoneOffset.UTC);
        enrollmentService = new TontinePackEnrollmentService(
                packRepository, memberRepository, packHistoryRepository, settings, clock,
                memberPackRepository,
                mock(org.springframework.context.ApplicationEventPublisher.class));
        trackingService = new TontinePackTrackingAndDeliveryService(
                packRepository, memberRepository, sessionRepository, deliveryRepository,
                substitutionRepository, needSnapshotRepository, articlesRepository,
                projectedBalanceCalculator, settings, clock);
    }

    @Test
    void attachPackOnEnrollment_autoClosesPackWhenQuotaReached() {
        TontineSession session = new TontineSession();
        session.setId(1L);
        Client client = new Client();
        client.setAgencyId(2L);
        TontineMember member = new TontineMember();
        member.setId(10L);
        member.setTontineSession(session);
        member.setClient(client);
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(new BigDecimal("300"));

        TontinePack pack = new TontinePack();
        pack.setId(7L);
        pack.setTontineSessionId(1L);
        pack.setName("Pack Or");
        pack.setStatus(TontinePackStatus.PUBLISHED);
        pack.setScopeAllAgencies(false);
        pack.setAgencyIds(Set.of(2L));
        pack.setQuota(1);
        pack.setEnrolledCount(0);

        when(packRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(pack));
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("200"));

        enrollmentService.attachPackOnEnrollment(member, 7L);

        assertEquals(7L, member.getTontinePackId());
        assertEquals(TontineFormulaType.PACK, member.getFormulaType());
        assertEquals(1, pack.getEnrolledCount());
        assertEquals(TontinePackStatus.CLOSED_TO_ENROLLMENT, pack.getStatus());
        verify(packHistoryRepository).save(any(TontineMemberPackHistory.class));
    }

    @Test
    void attachPackOnEnrollment_rejectsOfferOutsideItsEnrollmentWindow() {
        TontineMember member = new TontineMember();
        member.setId(10L);
        member.setAmount(new BigDecimal("300"));
        TontinePack pack = new TontinePack();
        pack.setId(7L);
        pack.setName("Pack Or");
        pack.setStatus(TontinePackStatus.PUBLISHED);
        pack.setEnrollmentEndDate(java.time.LocalDate.of(2027, 3, 14));
        when(packRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(pack));

        assertThrows(CustomValidationException.class,
                () -> enrollmentService.attachPackOnEnrollment(member, 7L));
        assertEquals(0, pack.getEnrolledCount());
    }

    @Test
    void attachPackOnEnrollment_rejectsStakeBelowMinimum() {
        TontineSession session = new TontineSession();
        session.setId(1L);
        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(new BigDecimal("100"));

        TontinePack pack = new TontinePack();
        pack.setId(7L);
        pack.setTontineSessionId(1L);
        pack.setStatus(TontinePackStatus.PUBLISHED);
        pack.setScopeAllAgencies(true);

        when(packRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(pack));
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("200"));

        assertThrows(CustomValidationException.class, () -> enrollmentService.attachPackOnEnrollment(member, 7L));
    }

    @Test
    void changeMemberPack_createsPendingApprovalOutOfDeadline_andBlocksSecondPending() {
        TontineSession session = new TontineSession();
        session.setId(1L);
        TontineMember member = new TontineMember();
        member.setId(12L);
        member.setTontineSession(session);
        member.setRegistrationDate(LocalDateTime.of(2027, 1, 1, 8, 0));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(new BigDecimal("300"));
        member.setTontinePackId(7L);

        TontinePack target = new TontinePack();
        target.setId(8L);
        target.setTontineSessionId(1L);
        target.setStatus(TontinePackStatus.PUBLISHED);
        target.setScopeAllAgencies(true);

        when(memberRepository.findById(12L)).thenReturn(Optional.of(member));
        when(packHistoryRepository.existsByTontineMemberIdAndStatusIn(org.mockito.ArgumentMatchers.eq(12L), any()))
                .thenReturn(false, true);
        when(packRepository.findById(8L)).thenReturn(Optional.of(target));
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("200"));
        when(settings.packSelectionDeadlineDays()).thenReturn(30);
        when(packHistoryRepository.save(any(TontineMemberPackHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        TontinePackDtos.MemberPackChangeView view = enrollmentService.changeMemberPack(12L, 8L, "Besoin modifié", false, null);
        assertEquals(TontinePackChangeStatus.PENDING_APPROVAL, view.status());
        assertEquals(7L, member.getTontinePackId());

        // Seconde demande concurrente refusée
        assertThrows(CustomValidationException.class,
                () -> enrollmentService.changeMemberPack(12L, 8L, "Doublon", false, null));
    }

    @Test
    void decidePackChange_rejectsWhenMemberReceivedDeliveryOrPackChanged() {
        TontineMemberPackHistory history = new TontineMemberPackHistory();
        history.setId(55L);
        history.setTontineMemberId(12L);
        history.setOldPackId(7L);
        history.setNewPackId(8L);
        history.setStatus(TontinePackChangeStatus.PENDING_APPROVAL);

        TontineMember member = new TontineMember();
        member.setId(12L);
        member.setTontinePackId(7L);
        member.setDelivery(new TontineDelivery());

        when(packHistoryRepository.findById(55L)).thenReturn(Optional.of(history));
        when(memberRepository.findById(12L)).thenReturn(Optional.of(member));

        assertThrows(CustomValidationException.class,
                () -> enrollmentService.decidePackChange(55L, true, "OK", null));

        // Sans livraison mais pack courant modifié entre-temps
        member.setDelivery(null);
        member.setTontinePackId(9L);
        assertThrows(CustomValidationException.class,
                () -> enrollmentService.decidePackChange(55L, true, "OK", null));
    }

    @Test
    void decideSubstitution_updatesLinePricingAndPreservesAllocatedAmount_andRejectsDelivered() {
        TontinePackSubstitutionRequest sub = new TontinePackSubstitutionRequest();
        sub.setId(3L);
        sub.setDeliveryId(40L);
        sub.setOriginalArticleId(100L);
        sub.setReplacementArticleId(200L);
        sub.setQuantity(2);
        sub.setStatus(TontinePackSubstitutionStatus.PENDING);

        Articles orig = new Articles();
        orig.setId(100L);
        orig.setName("Riz A");
        Articles repl = new Articles();
        repl.setId(200L);
        repl.setName("Riz B");
        repl.setStockQuantity(10);
        repl.setReservedQuantity(0);

        TontineMember member = new TontineMember();
        member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(orig);
        item.setArticleName("Riz A");
        item.setQuantity(2);
        item.setAllocatedLineAmount(new BigDecimal("18000.00"));
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(40L);
        delivery.setTontineMember(member);
        delivery.addItem(item);

        when(substitutionRepository.findById(3L)).thenReturn(Optional.of(sub));
        when(deliveryRepository.findById(40L)).thenReturn(Optional.of(delivery));
        when(articlesRepository.findById(200L)).thenReturn(Optional.of(repl));
        when(substitutionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TontinePackDtos.SubstitutionView result = trackingService.decideSubstitution(3L, true, null);

        assertEquals(TontinePackSubstitutionStatus.APPROVED, result.status());
        assertEquals(200L, item.getArticles().getId());
        assertEquals(100L, item.getSubstitutedFromArticleId());
        assertEquals(new BigDecimal("18000.00"), item.getAllocatedLineAmount());
        assertEquals(new BigDecimal("18000.00"), item.getTotalPrice());
        assertEquals(new BigDecimal("9000.00"), item.getUnitPrice());
        assertEquals(18000.0d, item.getSaleLine().getLineAmount());

        // Refus si livraison déjà DELIVERED
        sub.setStatus(TontinePackSubstitutionStatus.PENDING);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.DELIVERED);
        assertThrows(CustomValidationException.class,
                () -> trackingService.decideSubstitution(3L, true, null));
    }

    @Test
    void computeNeedsReadOnly_excludesAlreadyDeliveredMembersAndDoesNotPersist() {
        TontinePack pack = new TontinePack();
        pack.setId(7L);
        pack.setPackPrice(new BigDecimal("20000"));
        TontinePackItem pi = new TontinePackItem();
        pi.setArticleId(100L);
        pi.setArticleName("Riz");
        pi.setQuantity(2);
        pi.setUnitsPerPack(1);
        pack.getItems().add(pi);

        TontineMember active = new TontineMember();
        active.setTontinePackId(7L);
        active.setAvailableContribution(new BigDecimal("20000"));
        active.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);

        TontineMember delivered = new TontineMember();
        delivered.setTontinePackId(7L);
        delivered.setDeliveryStatus(TontineMemberDeliveryStatus.DELIVERED);

        Articles art = new Articles();
        art.setId(100L);
        art.setStockQuantity(1);
        art.setReservedQuantity(0);

        var warehouseStockPort = mock(com.optimize.elykia.inventory.api.WarehouseStockPort.class);
        when(warehouseStockPort.getTotalAvailableAcrossAgencies(100L)).thenReturn(1);
        trackingService.setWarehouseStockPort(warehouseStockPort);

        when(packRepository.findByTontineSessionIdOrderByPackPriceAsc(1L)).thenReturn(List.of(pack));
        when(memberRepository.findByTontineSessionIdAndState(1L, State.ENABLED)).thenReturn(List.of(active, delivered));
        when(projectedBalanceCalculator.projectExact(active)).thenReturn(new BigDecimal("20000"));
        when(articlesRepository.findAllById(any())).thenReturn(List.of(art));

        List<TontinePackDtos.NeedArticleRow> rows = trackingService.computeNeedsReadOnly(1L, null);
        assertEquals(1, rows.size());
        assertEquals(2, rows.get(0).maxQty());
        assertEquals(1, rows.get(0).toBuyQty());
        verify(needSnapshotRepository, never()).save(any());
    }

    @Test
    void computeNeeds_suitLArticleChoisiDeChaqueMembreEtDeChaquePack() {
        TontinePackItem rice = new TontinePackItem();
        rice.setId(100L);
        rice.setArticleId(10L);
        rice.setArticleName("Rizizia");
        rice.setQuantity(1);
        TontinePack first = new TontinePack();
        first.setId(7L);
        first.setPackPrice(new BigDecimal("30000"));
        first.getItems().add(rice);
        TontinePackItem stock = new TontinePackItem();
        stock.setId(200L);
        stock.setArticleId(20L);
        stock.setArticleName("Magie");
        stock.setQuantity(2);
        TontinePack second = new TontinePack();
        second.setId(8L);
        second.setPackPrice(new BigDecimal("10000"));
        second.getItems().add(stock);
        when(packRepository.findByTontineSessionIdOrderByPackPriceAsc(1L)).thenReturn(List.of(second, first));

        TontineMember local = new TontineMember();
        local.setId(1L);
        local.setTontinePackId(7L);
        TontineMember usual = new TontineMember();
        usual.setId(2L);
        usual.setTontinePackId(7L);
        when(memberRepository.findByTontineSessionIdAndState(eq(1L), any(com.optimize.common.entities.enums.State.class)))
                .thenReturn(List.of(local, usual));
        when(memberPackRepository.findByTontineMemberIdInAndEndedAtIsNull(any()))
                .thenReturn(List.of(link(51L, 1L, 7L), link(52L, 1L, 8L), link(53L, 2L, 7L)));
        TontinePackChoiceService choices = mock(TontinePackChoiceService.class);
        TontineMemberPackChoice localRice = new TontineMemberPackChoice();
        localRice.setChosenArticleId(12L);
        localRice.setChosenArticleName("Riz local");
        when(choices.choicesByPackAndItem(any()))
                .thenReturn(java.util.Map.of(new TontinePackChoiceService.ChoiceKey(51L, 100L), localRice));
        trackingService.setChoiceSupport(memberPackRepository, choices);
        when(projectedBalanceCalculator.projectExact(any(TontineMember.class))).thenReturn(BigDecimal.ZERO);

        List<TontinePackDtos.NeedArticleRow> rows = trackingService.computeNeedsReadOnly(1L, null);

        java.util.Map<Long, Integer> quantities = rows.stream().collect(java.util.stream.Collectors.toMap(
                TontinePackDtos.NeedArticleRow::articleId, TontinePackDtos.NeedArticleRow::maxQty));
        assertEquals(java.util.Map.of(12L, 1, 10L, 1, 20L, 2), quantities);
    }

    private static TontineMemberPack link(long id, long memberId, long packId) {
        TontineMemberPack link = new TontineMemberPack();
        link.setId(id);
        link.setTontineMemberId(memberId);
        link.setPackId(packId);
        return link;
    }

    @Test
    void attachPackOnEnrollment_readsWeeklyMemberStakeAsDaily() {
        TontineSession session = new TontineSession();
        session.setId(1L);
        TontineMember member = new TontineMember();
        member.setId(10L);
        member.setTontineSession(session);
        member.setFrequency(TontineMemberFrequency.WEEKLY);
        member.setAmount(new BigDecimal("100"));

        TontinePack pack = new TontinePack();
        pack.setId(7L);
        pack.setTontineSessionId(1L);
        pack.setName("Pack 100");
        pack.setStatus(TontinePackStatus.PUBLISHED);
        pack.setScopeAllAgencies(true);
        when(packRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(pack));
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("100"));

        enrollmentService.attachPackOnEnrollment(member, 7L);

        assertEquals(7L, member.getTontinePackId());
        // Une adhésion tardive ne relève pas la mise choisie.
        assertEquals(new BigDecimal("100"), member.getAmount());
    }

    @Test
    void attachPacksOnEnrollment_linksTwoPacksAndKeepsTheFirstChosenAsPrimary() {
        TontineMember member = new TontineMember();
        member.setId(10L);
        member.setAmount(new BigDecimal("600"));
        TontinePack first = publishedPack(8L, "200");
        TontinePack second = publishedPack(7L, "400");
        when(packRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(first));
        when(packRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(second));
        when(packRepository.findById(8L)).thenReturn(Optional.of(first));
        when(packRepository.findById(7L)).thenReturn(Optional.of(second));
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("100"));

        assertEquals(new BigDecimal("600"), enrollmentService.requiredDailyStake(java.util.List.of(8L, 7L)));
        enrollmentService.attachPacksOnEnrollment(member, java.util.List.of(8L, 7L));

        assertEquals(8L, member.getTontinePackId());
        verify(memberPackRepository, times(2)).save(any(com.optimize.elykia.tontine.domain.TontineMemberPack.class));
    }

    private static TontinePack publishedPack(Long id, String stake) {
        TontinePack pack = new TontinePack();
        pack.setId(id);
        pack.setTontineSessionId(1L);
        pack.setName("Pack " + id);
        pack.setStatus(TontinePackStatus.PUBLISHED);
        pack.setScopeAllAgencies(true);
        pack.setAssociatedDailyStake(new BigDecimal(stake));
        return pack;
    }

    @Test
    void upgradeOwesTheStakeGapForElapsedDays_downgradeOwesNothing() {
        TontineMember member = new TontineMember();
        member.setId(10L);
        member.setAmount(new BigDecimal("200"));
        var link = new com.optimize.elykia.tontine.domain.TontineMemberPack();
        link.setDailyStake(new BigDecimal("200"));
        link.setStartDate(java.time.LocalDate.of(2027, 3, 5));
        when(memberPackRepository.findByTontineMemberIdAndEndedAtIsNullOrderById(10L))
                .thenReturn(java.util.List.of(link));
        when(packRepository.findById(8L)).thenReturn(Optional.of(publishedPack(8L, "500")));
        when(packRepository.findById(9L)).thenReturn(Optional.of(publishedPack(9L, "100")));
        java.time.LocalDate today = java.time.LocalDate.of(2027, 3, 15);

        assertEquals(new BigDecimal("3000"), enrollmentService.regularizationDue(member, 8L, today));
        assertEquals(BigDecimal.ZERO, enrollmentService.regularizationDue(member, 9L, today));
        assertEquals(BigDecimal.ZERO, enrollmentService.regularizationDue(member, 8L, link.getStartDate()));
    }
}
