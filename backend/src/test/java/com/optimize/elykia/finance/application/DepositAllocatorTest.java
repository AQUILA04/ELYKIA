package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.domain.CommercialCashCategory;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DepositAllocatorTest {

    private final LocalDate older = LocalDate.of(2026, 11, 28);
    private final LocalDate newer = LocalDate.of(2026, 12, 1);

    @Test
    void oldestCreditThenTontineThenTheNextDayAndTheRestIsSurplus() {
        List<DepositAllocator.Slice> open = List.of(
                new DepositAllocator.Slice(newer, CommercialCashCategory.CREDIT, new BigDecimal("100.00")),
                new DepositAllocator.Slice(older, CommercialCashCategory.TONTINE, new BigDecimal("56.00")),
                new DepositAllocator.Slice(older, CommercialCashCategory.CREDIT, new BigDecimal("262.00")));

        DepositAllocator.Proposal proposal = DepositAllocator.propose(open, new BigDecimal("700.00"));

        assertEquals(3, proposal.lines().size());
        assertEquals(older, proposal.lines().get(0).date());
        assertEquals(CommercialCashCategory.CREDIT, proposal.lines().get(0).category());
        assertEquals(0, proposal.lines().get(0).amount().compareTo(new BigDecimal("262.00")));
        assertEquals(CommercialCashCategory.TONTINE, proposal.lines().get(1).category());
        assertEquals(newer, proposal.lines().get(2).date());
        assertEquals(0, proposal.surplus().compareTo(new BigDecimal("282.00")));
    }

    @Test
    void aManualLineCannotExceedTheOpenRemainder() {
        List<DepositAllocator.Slice> open = List.of(
                new DepositAllocator.Slice(older, CommercialCashCategory.CREDIT, new BigDecimal("50.00")));

        assertThrows(CustomValidationException.class, () -> DepositAllocator.accept(
                open,
                List.of(new DepositAllocator.Line(older, CommercialCashCategory.CREDIT, new BigDecimal("80.00"))),
                new BigDecimal("80.00")));
    }
}
