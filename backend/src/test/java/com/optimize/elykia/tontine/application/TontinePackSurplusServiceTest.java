package com.optimize.elykia.tontine.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.application.TreasuryLedgerService;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackItem;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionPackAllocationRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TontinePackSurplusServiceTest {

    private final TontineMemberPackRepository memberPacks = mock(TontineMemberPackRepository.class);
    private final TontinePackRepository packs = mock(TontinePackRepository.class);
    private final TreasuryLedgerService treasury = mock(TreasuryLedgerService.class);
    private final TontinePackSurplusService service = new TontinePackSurplusService(memberPacks, packs,
            mock(TontineCollectionPackAllocationRepository.class), treasury, mock(UserService.class),
            Clock.systemUTC());
    private final TontineMember member = new TontineMember();
    private final TontinePack pack = new TontinePack();

    @BeforeEach
    void setUp() {
        member.setId(1L);
        member.setTontinePackId(5L);
        TontineSession session = new TontineSession();
        session.setAgencyId(3L);
        member.setTontineSession(session);
        TontinePackItem item = new TontinePackItem();
        item.setArticleId(10L);
        pack.setItems(List.of(item));
        pack.setPackPrice(BigDecimal.valueOf(60000));
        pack.setAssociatedDailyStake(BigDecimal.valueOf(200));
        when(packs.findById(5L)).thenReturn(Optional.of(pack));
        when(memberPacks.findByTontineMemberIdAndEndedAtIsNullOrderById(1L)).thenReturn(List.of());
    }

    private static TontineDelivery delivery(long articleId, long total) {
        TontineDelivery delivery = new TontineDelivery();
        delivery.setId(9L);
        delivery.setTotalAmount(BigDecimal.valueOf(total));
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticleId(articleId);
        item.setArticleName("Article");
        delivery.addItem(item);
        return delivery;
    }

    @Test
    void cashSurplusForAStakeOf200() {
        assertThat(service.cashAmount(member, delivery(10L, 60000), BigDecimal.valueOf(65000)))
                .isEqualByComparingTo("5000");
    }

    @Test
    void articleOutsideThePackRefusedExceptToAbsorbAGapUnder200() {
        assertThatThrownBy(() -> service.cashAmount(member, delivery(11L, 60000), BigDecimal.valueOf(65000)))
                .isInstanceOf(CustomValidationException.class);
        pack.setAssociatedDailyStake(BigDecimal.valueOf(100));
        assertThat(service.cashAmount(member, delivery(11L, 63000), BigDecimal.valueOf(65000))).isZero();
    }

    @Test
    void aSecondCashOutForTheSameDeliveryIsRefused() {
        when(treasury.accountId(eq(3L), any())).thenReturn(7L);
        assertThatThrownBy(() -> service.payOut(member, delivery(10L, 60000), BigDecimal.valueOf(5000)))
                .isInstanceOf(CustomValidationException.class);
    }
}
