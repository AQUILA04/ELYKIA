package com.optimize.elykia.finance.application;

import com.optimize.elykia.finance.api.CashDepositCoveragePort;
import com.optimize.elykia.finance.domain.CommercialCashCategory;
import com.optimize.elykia.finance.domain.CommercialCashEntry;
import com.optimize.elykia.finance.domain.FinanceDepositStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCashEntryRepository;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDepositAllocationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CashDepositCoverageService implements CashDepositCoveragePort {

    private final CommercialCashEntryRepository entries;
    private final FinanceDepositAllocationRepository allocations;

    private record Bucket(String commercial, LocalDate date, CommercialCashCategory category) {}

    @Override
    public Map<String, BigDecimal> undepositedShares(Collection<String> ledgerKeys) {
        if (ledgerKeys == null || ledgerKeys.isEmpty()) {
            return Map.of();
        }
        Map<Bucket, BigDecimal> shares = new HashMap<>();
        Map<String, BigDecimal> result = new HashMap<>();
        for (CommercialCashEntry entry : entries.findByIdempotencyKeyIn(ledgerKeys)) {
            Bucket bucket = new Bucket(entry.getCommercialUsername(), entry.getBusinessDate(), entry.getCategory());
            result.put(entry.getIdempotencyKey(), shares.computeIfAbsent(bucket, this::share));
        }
        return result;
    }

    private BigDecimal share(Bucket bucket) {
        BigDecimal due = amountOf(entries.sumByCategory(bucket.commercial(), bucket.date()), bucket.category());
        if (due.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal deposited = amountOf(allocations.sumByCategory(
                bucket.commercial(), bucket.date(), FinanceDepositStatus.RECEIVED), bucket.category());
        return due.subtract(deposited).max(BigDecimal.ZERO).min(due).divide(due, 10, RoundingMode.HALF_UP);
    }

    private static BigDecimal amountOf(Iterable<Object[]> rows, CommercialCashCategory category) {
        for (Object[] row : rows) {
            if (row[0] == category) {
                return (BigDecimal) row[1];
            }
        }
        return BigDecimal.ZERO;
    }
}
