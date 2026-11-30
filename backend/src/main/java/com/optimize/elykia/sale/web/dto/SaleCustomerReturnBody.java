package com.optimize.elykia.sale.web.dto;

import java.util.List;

public record SaleCustomerReturnBody(String reason, String refundMode, List<SaleReturnLineBody> lines) {
}
