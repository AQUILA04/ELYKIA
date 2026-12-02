package com.optimize.elykia.finance.web.dto;

import java.time.LocalDate;

public record GapDecisionRequest(String decision, LocalDate deferUntil, String note) {
}
