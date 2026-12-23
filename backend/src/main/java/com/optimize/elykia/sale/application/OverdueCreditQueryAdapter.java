package com.optimize.elykia.sale.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.sale.api.OverdueCreditQueryPort;
import com.optimize.elykia.sale.api.OverdueCreditView;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.domain.SaleType;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Component
@RequiredArgsConstructor
public class OverdueCreditQueryAdapter implements OverdueCreditQueryPort {

    private final CreditRepository creditRepository;

    @Override
    @Transactional(readOnly = true)
    public List<OverdueCreditView> findOverdueCreditsForClient(Long clientId, LocalDate today) {
        if (clientId == null || today == null) {
            return List.of();
        }
        return creditRepository.findByClient_IdAndState(clientId, State.ENABLED).stream()
                .filter(c -> c.getStatus() == CreditStatus.INPROGRESS)
                .filter(c -> c.getSaleType() == SaleType.CREDIT)
                .filter(c -> c.getExpectedEndDate() != null && c.getExpectedEndDate().isBefore(today))
                .filter(c -> c.getTotalAmountRemaining() != null && c.getTotalAmountRemaining() > 0.0)
                .sorted(Comparator.comparing(Credit::getExpectedEndDate).thenComparing(Credit::getId))
                .map(c -> new OverdueCreditView(
                        c.getId(),
                        c.getReference(),
                        c.getExpectedEndDate(),
                        BigDecimal.valueOf(c.getTotalAmountRemaining()).setScale(2, RoundingMode.HALF_UP)))
                .toList();
    }
}
