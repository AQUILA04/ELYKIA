package com.optimize.elykia.tontine.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class TontinePackSurplusRuleTest {

    private static final LocalDate JAN = LocalDate.of(2026, 1, 1);
    private static final LocalDate MARCH = LocalDate.of(2026, 3, 1);

    private static BigDecimal money(long value) {
        return BigDecimal.valueOf(value);
    }

    private static TontinePackSurplusRule.Share share(long stake, LocalDate start, long price, long collected) {
        return new TontinePackSurplusRule.Share(money(stake), start, money(price), money(collected));
    }

    private static BigDecimal cash(long available, long total, TontinePackSurplusRule.Share... shares) {
        return TontinePackSurplusRule.cashAmount(money(available), money(total), List.of(shares));
    }

    @Test
    void noCashUnderADailyStakeOf200() {
        assertThat(cash(40000, 30000, share(100, JAN, 30000, 40000))).isZero();
        assertThat(cash(40000, 30000, share(101, JAN, 30000, 40000))).isZero();
    }

    @Test
    void surplusInCashFrom200() {
        assertThat(cash(65000, 60000, share(200, JAN, 60000, 65000))).isEqualByComparingTo("5000");
    }

    @Test
    void noCashWhenTheBalanceDoesNotExceedThePackPrice() {
        assertThat(cash(50000, 45000, share(200, JAN, 60000, 50000))).isZero();
    }

    @Test
    void reducedOrderDoesNotTurnThePackIntoCash() {
        assertThat(cash(65000, 50000, share(200, JAN, 60000, 65000))).isEqualByComparingTo("5000");
    }

    @Test
    void stakesStartedTogetherAreAddedUp() {
        assertThat(cash(65000, 60000, share(100, JAN, 30000, 32500), share(100, JAN, 30000, 32500)))
                .isEqualByComparingTo("5000");
    }

    @Test
    void balanceCoveringAllPricesIsSpreadWithoutManualSplit() {
        var balances = TontinePackSurplusRule.balance(money(90000),
                List.of(share(200, JAN, 60000, 45000), share(100, MARCH, 30000, 45000)));
        assertThat(balances).allSatisfy(line -> assertThat(line.missing()).isZero());
        assertThat(balances.getFirst().receivedFromOthers()).isEqualByComparingTo("15000");
    }

    @Test
    void surplusOfOnePackCoversPartOfAnother() {
        var balances = TontinePackSurplusRule.balance(money(80000),
                List.of(share(200, JAN, 40000, 55000), share(100, MARCH, 50000, 25000)));
        assertThat(balances.getFirst().missing()).isZero();
        assertThat(balances.get(1).receivedFromOthers()).isEqualByComparingTo("15000");
        assertThat(balances.get(1).missing()).isEqualByComparingTo("10000");
    }

    @Test
    void separateStartsAreJudgedPackByPack() {
        // Seul le pack à 200 produit des espèces : 66 000 - 60 000.
        assertThat(cash(99000, 90000, share(200, JAN, 60000, 66000), share(100, MARCH, 30000, 33000)))
                .isEqualByComparingTo("6000");
        assertThat(cash(96000, 90000, share(100, JAN, 30000, 33000), share(100, MARCH, 60000, 63000))).isZero();
    }
}
