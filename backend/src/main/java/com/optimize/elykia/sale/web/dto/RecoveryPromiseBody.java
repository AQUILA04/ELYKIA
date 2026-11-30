package com.optimize.elykia.sale.web.dto;

import java.time.LocalDate;

public record RecoveryPromiseBody(Double amount, LocalDate promisedOn, String channel, String note) {
}
