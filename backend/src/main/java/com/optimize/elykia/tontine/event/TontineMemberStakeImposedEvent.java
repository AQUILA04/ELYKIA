package com.optimize.elykia.tontine.event;

import java.math.BigDecimal;

/** Un changement de pack impose une nouvelle mise au membre, dans la même transaction. */
public record TontineMemberStakeImposedEvent(Long memberId, BigDecimal dailyStake) {
}
