package com.optimize.elykia.tontine.application;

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
    private TontinePackTrackingAndDeliveryService trackingService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2027-03-15T10:00:00Z"), ZoneOffset.UTC);
        enrollmentService = new TontinePackEnrollmentService(
                packRepository, memberRepository, packHistoryRepository, settings, clock);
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
    void changeMemberPack_createsPendingApprovalOutOfDeadline() {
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
        when(packRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(target));
        when(settings.packMinDailyStake()).thenReturn(new BigDecimal("200"));
        when(settings.packSelectionDeadlineDays()).thenReturn(30);
        when(packHistoryRepository.save(any(TontineMemberPackHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        TontinePackDtos.MemberPackChangeView view = enrollmentService.changeMemberPack(12L, 8L, "Besoin modifié", false);

        assertEquals(TontinePackChangeStatus.PENDING_APPROVAL, view.status());
        assertEquals(7L, member.getTontinePackId());
    }

    @Test
    void decideSubstitution_preservesAllocatedLineAmount() {
        TontinePackSubstitutionRequest sub = new TontinePackSubstitutionRequest();
        sub.setId(3L);
        sub.setDeliveryId(40L);
        sub.setOriginalArticleId(100L);
        sub.setReplacementArticleId(200L);
        sub.setStatus(TontinePackSubstitutionStatus.PENDING);

        Articles orig = new Articles();
        orig.setId(100L);
        orig.setName("Riz A");
        Articles repl = new Articles();
        repl.setId(200L);
        repl.setName("Riz B");

        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(orig);
        item.setArticleName("Riz A");
        item.setAllocatedLineAmount(new BigDecimal("18000.00"));
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(40L);
        delivery.addItem(item);

        when(substitutionRepository.findById(3L)).thenReturn(Optional.of(sub));
        when(deliveryRepository.findById(40L)).thenReturn(Optional.of(delivery));
        when(articlesRepository.findById(200L)).thenReturn(Optional.of(repl));
        when(substitutionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TontinePackDtos.SubstitutionView result = trackingService.decideSubstitution(3L, true);

        assertEquals(TontinePackSubstitutionStatus.APPROVED, result.status());
        assertEquals(200L, item.getArticles().getId());
        assertEquals(100L, item.getSubstitutedFromArticleId());
        assertEquals(new BigDecimal("18000.00"), item.getAllocatedLineAmount());
    }
}
