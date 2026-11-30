package com.optimize.elykia.sale.web.dto;

import java.util.List;

public record SaleAgingView(
        List<SaleAgingBucketView> buckets,
        double outstanding,
        double par30,
        long openPromises) {
}
