package com.optimize.elykia.sale.application;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.sale.api.OverdueCreditView;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditStatus;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.shared.domain.OperationType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OverdueCreditQueryAdapterTest {

    @Test
    void filtersStrictlyBeforeTodayAndOrdersOldestFirst() {
        CreditRepository repo = mock(CreditRepository.class);
        OverdueCreditQueryAdapter adapter = new OverdueCreditQueryAdapter(repo);
        LocalDate today = LocalDate.of(2027, 12, 1);

        Credit dueToday = credit(1L, OperationType.CREDIT, CreditStatus.INPROGRESS, today, 5000.0);
        Credit settled = credit(2L, OperationType.CREDIT, CreditStatus.SETTLED, today.minusDays(10), 0.0);
        Credit cash = credit(3L, OperationType.CASH, CreditStatus.INPROGRESS, today.minusDays(10), 5000.0);
        Credit overdueNewer = credit(4L, OperationType.CREDIT, CreditStatus.INPROGRESS, today.minusDays(5), 4000.0);
        Credit overdueOlder = credit(5L, OperationType.CREDIT, CreditStatus.INPROGRESS, today.minusDays(20), 6000.0);

        when(repo.findByClient_IdAndState(10L, State.ENABLED))
                .thenReturn(List.of(dueToday, settled, cash, overdueNewer, overdueOlder));

        List<OverdueCreditView> result = adapter.findOverdueCreditsForClient(10L, today);

        assertEquals(2, result.size());
        assertEquals(5L, result.get(0).creditId());
        assertEquals(4L, result.get(1).creditId());
    }

    private static Credit credit(Long id, OperationType type, CreditStatus status, LocalDate endDate, double remaining) {
        Credit c = new Credit();
        c.setId(id);
        c.setType(type);
        c.setStatus(status);
        c.setExpectedEndDate(endDate);
        c.setTotalAmountRemaining(remaining);
        c.setState(State.ENABLED);
        return c;
    }
}
