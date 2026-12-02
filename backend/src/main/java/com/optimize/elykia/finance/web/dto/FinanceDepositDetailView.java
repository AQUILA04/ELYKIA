package com.optimize.elykia.finance.web.dto;

import java.util.List;

public record FinanceDepositDetailView(
        FinanceDepositView deposit,
        List<DepositPaymentView> payments,
        List<DepositBillView> bills,
        List<DepositAllocationView> allocations) {
}
