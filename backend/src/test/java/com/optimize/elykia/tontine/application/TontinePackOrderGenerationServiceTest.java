package com.optimize.elykia.tontine.application;

import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackItem;
import com.optimize.elykia.tontine.domain.TontineProjectedBalanceCalculator;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TontinePackOrderGenerationServiceTest {

    private final TontineDeliveryRepository deliveries = mock(TontineDeliveryRepository.class);
    private final TontineMemberPackRepository memberPacks = mock(TontineMemberPackRepository.class);
    private final TontinePackRepository packs = mock(TontinePackRepository.class);
    private final ArticlesRepository articles = mock(ArticlesRepository.class);
    private TontinePackOrderGenerationService service;
    private TontineMember member;

    @BeforeEach
    void setUp() {
        service = new TontinePackOrderGenerationService(mock(TontineMemberRepository.class), memberPacks, packs,
                deliveries, articles, mock(TontineDeliveryReferenceService.class),
                mock(TontineProjectedBalanceCalculator.class), mock(TontineSettings.class), Clock.systemUTC());
        Client client = mock(Client.class);
        when(client.getTontineCollector()).thenReturn("com001");
        member = new TontineMember();
        member.setId(1L);
        member.setClient(client);
        member.setTontinePackId(7L);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);

        TontinePackItem line = new TontinePackItem();
        line.setArticleId(3L);
        line.setQuantity(2);
        line.setAllocatedLineAmount(new BigDecimal("30000"));
        TontinePack pack = mock(TontinePack.class);
        when(pack.getItems()).thenReturn(List.of(line));
        when(packs.findById(7L)).thenReturn(Optional.of(pack));
        when(articles.findById(3L)).thenReturn(Optional.of(mock(Articles.class)));
    }

    @Test
    void createsOneOrderAtThePackPrice() {
        when(deliveries.findByTontineMemberId(1L)).thenReturn(Optional.empty());

        assertThat(service.generateFor(member)).isTrue();

        ArgumentCaptor<TontineDelivery> saved = ArgumentCaptor.forClass(TontineDelivery.class);
        verify(deliveries).save(saved.capture());
        assertThat(saved.getValue().getTotalAmount()).isEqualByComparingTo("30000");
        assertThat(member.getDeliveryStatus()).isEqualTo(TontineMemberDeliveryStatus.ORDER_AWAITING);
    }

    @Test
    void replayedClosureCreatesNothing() {
        when(deliveries.findByTontineMemberId(1L)).thenReturn(Optional.of(new TontineDelivery()));

        assertThat(service.generateFor(member)).isFalse();
        verify(deliveries, never()).save(any());
    }

    @Test
    void memberAwaitingTakeChargeGetsNoOrder() {
        member.setAcknowledgementStatus(TontineAcknowledgementStatus.PENDING);

        assertThat(service.generateFor(member)).isFalse();
        verify(deliveries, never()).save(any());
    }
}
