package com.optimize.elykia.tontine.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TontinePackAllocatorTest {

    @Test
    void allocateProrata_guaranteesExactSumAndAssignsRoundingRemainderToLargestLine() {
        List<BigDecimal> retail = List.of(
                new BigDecimal("10000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("10000.00")
        );
        BigDecimal packPrice = new BigDecimal("25000.00");

        List<BigDecimal> allocated = TontinePackAllocator.allocateProrata(retail, packPrice);

        assertEquals(3, allocated.size());
        BigDecimal sum = allocated.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, packPrice.compareTo(sum));
        // 25000 / 3 = 8333 reste 1 -> reporté sur l'index 0
        assertEquals(new BigDecimal("8334.00"), allocated.get(0));
        assertEquals(new BigDecimal("8333.00"), allocated.get(1));
        assertEquals(new BigDecimal("8333.00"), allocated.get(2));
    }

    @Test
    void allocateProrata_putsRemainderOnHighestRetailLine() {
        List<BigDecimal> retail = List.of(
                new BigDecimal("5000.00"),
                new BigDecimal("15000.00"),
                new BigDecimal("10000.00")
        );
        BigDecimal packPrice = new BigDecimal("26999.00");

        List<BigDecimal> allocated = TontinePackAllocator.allocateProrata(retail, packPrice);

        BigDecimal sum = allocated.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, packPrice.compareTo(sum));
        // Index 1 a la plus forte valeur détail (15000)
        assertEquals(new BigDecimal("4499.00"), allocated.get(0));
        assertEquals(new BigDecimal("13501.00"), allocated.get(1));
        assertEquals(new BigDecimal("8999.00"), allocated.get(2));
    }

    @Test
    void computeAssociatedDailyStake_respectsFloorAnd50Step() {
        assertEquals(new BigDecimal("200.00"),
                TontinePackAllocator.computeAssociatedDailyStake(new BigDecimal("40000"), new BigDecimal("200")));
        // 75000 / 290 = 258.6 -> 259 -> arrondi 50 sup = 300
        assertEquals(new BigDecimal("300.00"),
                TontinePackAllocator.computeAssociatedDailyStake(new BigDecimal("75000"), new BigDecimal("200")));
    }
}
