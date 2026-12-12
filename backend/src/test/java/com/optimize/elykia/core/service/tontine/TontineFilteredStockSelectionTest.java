package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.exception.CustomValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TontineFilteredStockSelectionTest {

    @Test
    void dropsOrdersAlreadyLinkedAndKeepsTheRest() {
        assertEquals(List.of(2L, 4L), TontineFilteredStockSelection.eligible(List.of(1L, 2L, 3L, 4L), List.of(1L, 3L)));
    }

    @Test
    void emptyFilterYieldsNoRequest() {
        assertTrue(TontineFilteredStockSelection.eligible(List.of(), List.of(1L)).isEmpty());
    }

    @Test
    void refusesAnUnboundedSelection() {
        List<Long> ids = java.util.stream.LongStream.rangeClosed(1, 2001).boxed().toList();
        assertThrows(CustomValidationException.class, () -> TontineFilteredStockSelection.eligible(ids, List.of()));
    }
}
