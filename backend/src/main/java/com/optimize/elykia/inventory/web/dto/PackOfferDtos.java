package com.optimize.elykia.inventory.web.dto;

import com.optimize.elykia.inventory.domain.PackOperation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class PackOfferDtos {

    private PackOfferDtos() {
    }

    public record SaveRequest(
            Long catalogPackId,
            PackOperation operation,
            Long agencyId,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal packPrice
    ) {
    }

    public record OfferView(
            Long id,
            Long catalogPackId,
            Long catalogPackVersionId,
            PackOperation operation,
            Long agencyId,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal packPrice,
            String status
    ) {
    }

    public record AllocationLine(
            Long articleId,
            String articleName,
            int quantity,
            BigDecimal referenceUnitPrice,
            BigDecimal referenceAmount,
            BigDecimal allocatedAmount
    ) {
    }

    public record Allocation(
            Long catalogPackId,
            PackOperation operation,
            BigDecimal packPrice,
            BigDecimal referenceValue,
            List<AllocationLine> lines
    ) {
    }
}
