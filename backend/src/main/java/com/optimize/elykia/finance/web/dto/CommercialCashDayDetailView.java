package com.optimize.elykia.finance.web.dto;

import java.util.List;

public record CommercialCashDayDetailView(CommercialCashDayView day, List<CommercialCashEntryView> entries) {
}
