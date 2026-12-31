package com.optimize.elykia.tontine.application;

import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberPackChoice;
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
    private TontinePackItem line;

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

        line = new TontinePackItem();
        line.setId(30L);
        line.setArticleId(3L);
        line.setQuantity(2);
        line.setAllocatedLineAmount(new BigDecimal("30000"));
        TontinePack pack = mock(TontinePack.class);
        when(pack.getItems()).thenReturn(List.of(line));
        when(packs.findById(7L)).thenReturn(Optional.of(pack));
        Articles defaultArticle = mock(Articles.class);
        when(defaultArticle.getId()).thenReturn(3L);
        when(articles.findById(3L)).thenReturn(Optional.of(defaultArticle));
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
    void commandeLArticleChoisiAuMontantDuPoste() {
        when(deliveries.findByTontineMemberId(1L)).thenReturn(Optional.empty());
        chosen(4L, true);

        service.generateFor(member);

        var ordered = savedLine();
        assertThat(ordered.getArticleId()).isEqualTo(4L);
        assertThat(ordered.getChosenFromDefault()).isFalse();
        assertThat(ordered.getTotalPrice()).isEqualByComparingTo("30000");
        assertThat(ordered.getTontinePackItemId()).isEqualTo(30L);
    }

    @Test
    void sansPersonnalisation_commandeLeDefaut() {
        when(deliveries.findByTontineMemberId(1L)).thenReturn(Optional.empty());
        chosen(3L, false);

        service.generateFor(member);

        assertThat(savedLine().getArticleId()).isEqualTo(3L);
        assertThat(savedLine().getChosenFromDefault()).isTrue();
    }

    @Test
    void choixAbsent_retientLeDefautDuPoste() {
        when(deliveries.findByTontineMemberId(1L)).thenReturn(Optional.empty());

        service.generateFor(member);

        assertThat(savedLine().getArticleId()).isEqualTo(3L);
    }

    private void chosen(long articleId, boolean customized) {
        Articles article = mock(Articles.class);
        when(article.getId()).thenReturn(articleId);
        when(articles.findById(articleId)).thenReturn(Optional.of(article));
        TontineMemberPackChoice choice = new TontineMemberPackChoice();
        choice.setTontinePackItemId(30L);
        choice.setChosenArticleId(articleId);
        choice.setCustomized(customized);
        TontinePackChoiceService choices = mock(TontinePackChoiceService.class);
        when(choices.choicesByItem(any())).thenReturn(java.util.Map.of(30L, choice));
        service.setChoiceService(choices);
    }

    private com.optimize.elykia.tontine.domain.TontineDeliveryItem savedLine() {
        ArgumentCaptor<TontineDelivery> saved = ArgumentCaptor.forClass(TontineDelivery.class);
        verify(deliveries).save(saved.capture());
        return saved.getValue().getItems().get(0);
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
