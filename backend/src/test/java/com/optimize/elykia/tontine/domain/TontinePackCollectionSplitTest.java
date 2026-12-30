package com.optimize.elykia.tontine.domain;

import com.optimize.common.entities.exception.CustomValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TontinePackCollectionSplitTest {

    private final List<TontineMemberPack> packs = List.of(link(1L, 11L, "200"), link(2L, 12L, "400"));

    @Test
    void multipleOfTheCumulatedStakeCoversEveryPack() {
        Map<Long, BigDecimal> shares = TontinePackCollectionSplit.split(new BigDecimal("1200"), packs, Set.of());

        assertThat(shares.get(1L)).isEqualByComparingTo("400");
        assertThat(shares.get(2L)).isEqualByComparingTo("800");
    }

    @Test
    void fourHundredOnSixHundredWithoutChoiceIsRefused() {
        assertThatThrownBy(() -> TontinePackCollectionSplit.split(new BigDecimal("400"), packs, null))
                .isInstanceOf(CustomValidationException.class)
                .hasMessageContaining("600");
    }

    @Test
    void chosenPackReceivesTheWholePayment() {
        assertThat(TontinePackCollectionSplit.split(new BigDecimal("400"), packs, Set.of(12L)))
                .containsOnlyKeys(2L);
    }

    @Test
    void packNotFollowedByTheMemberIsRefused() {
        assertThatThrownBy(() -> TontinePackCollectionSplit.split(new BigDecimal("400"), packs, Set.of(99L)))
                .isInstanceOf(CustomValidationException.class);
    }

    private static TontineMemberPack link(Long id, Long packId, String stake) {
        TontineMemberPack link = new TontineMemberPack();
        link.setId(id);
        link.setPackId(packId);
        link.setDailyStake(new BigDecimal(stake));
        return link;
    }
}
