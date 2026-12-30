package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberPack;
import com.optimize.elykia.tontine.domain.TontineMemberPackHistory;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackChangeStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackHistoryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TontinePackRegularizationRevertTest {

    private final TontinePackRepository packs = mock(TontinePackRepository.class);
    private final TontineMemberRepository members = mock(TontineMemberRepository.class);
    private final TontineMemberPackHistoryRepository histories = mock(TontineMemberPackHistoryRepository.class);
    private final TontineMemberPackRepository links = mock(TontineMemberPackRepository.class);
    private final TontinePackEnrollmentService service = new TontinePackEnrollmentService(
            packs, members, histories, mock(TontineSettings.class), Clock.systemUTC(), links,
            mock(ApplicationEventPublisher.class));

    @Test
    void cancellingTheUpgradePaymentRestoresTheOldPack() {
        TontineMemberPackHistory history = new TontineMemberPackHistory();
        history.setTontineMemberId(1L);
        history.setOldPackId(10L);
        history.setNewPackId(20L);
        history.setStatus(TontinePackChangeStatus.APPLIED);
        history.setRegularizationAmount(BigDecimal.valueOf(900));
        history.setRegularizationCollectionId(5L);

        TontineMember member = new TontineMember();
        member.setId(1L);
        member.setTontinePackId(20L);
        TontineMemberPack newLink = new TontineMemberPack();
        TontineMemberPack oldLink = new TontineMemberPack();
        oldLink.setEndedAt(LocalDateTime.now());
        TontinePack oldPack = pack(10L, 0);
        TontinePack newPack = pack(20L, 1);

        when(histories.findByRegularizationCollectionId(5L)).thenReturn(Optional.of(history));
        when(members.findById(1L)).thenReturn(Optional.of(member));
        when(links.findByTontineMemberIdAndEndedAtIsNullOrderById(1L)).thenReturn(List.of(newLink));
        when(links.findByTontineMemberIdAndPackIdAndEndedAtIsNotNullOrderByEndedAtDesc(1L, 10L))
                .thenReturn(List.of(oldLink));
        when(packs.findByIdForUpdate(10L)).thenReturn(Optional.of(oldPack));
        when(packs.findByIdForUpdate(20L)).thenReturn(Optional.of(newPack));

        service.revertRegularization(5L);

        assertThat(member.getTontinePackId()).isEqualTo(10L);
        assertThat(newLink.getEndedAt()).isNotNull();
        assertThat(oldLink.getEndedAt()).isNull();
        assertThat(oldPack.getEnrolledCount()).isEqualTo(1);
        assertThat(newPack.getEnrolledCount()).isZero();
        assertThat(history.getStatus()).isEqualTo(TontinePackChangeStatus.PENDING_REGULARIZATION);
        assertThat(history.getRegularizationCollectionId()).isNull();
    }

    private static TontinePack pack(Long id, int enrolled) {
        TontinePack pack = new TontinePack();
        pack.setId(id);
        pack.setEnrolledCount(enrolled);
        pack.setAssociatedDailyStake(BigDecimal.valueOf(200));
        return pack;
    }
}
