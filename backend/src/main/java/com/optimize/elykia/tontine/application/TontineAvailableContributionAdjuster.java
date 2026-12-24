package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineCreditSettlement;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCreditSettlementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Après un recalcul depuis les collectes, retranche les imputations crédit encore actives
 * pour que le disponible du membre reste la vérité unique.
 */
@Component
@RequiredArgsConstructor
public class TontineAvailableContributionAdjuster {

    private final TontineCreditSettlementRepository settlementRepository;

    public void subtractActiveSettlements(TontineMember member) {
        if (member == null || member.getId() == null) {
            return;
        }
        List<TontineCreditSettlement> active =
                settlementRepository.findByTontineMember_IdAndReversedFalseOrderByIdAsc(member.getId());
        if (active.isEmpty()) {
            return;
        }
        BigDecimal settled = TontineMoney.ZERO;
        for (TontineCreditSettlement entry : active) {
            settled = TontineMoney.add(settled, TontineMoney.of(entry.getAmount()));
        }
        member.setAvailableContribution(
                TontineMoney.maxZero(TontineMoney.subtract(TontineMoney.of(member.getAvailableContribution()), settled)));
    }
}
