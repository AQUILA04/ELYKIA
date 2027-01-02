package com.optimize.elykia.integration;

import com.optimize.elykia.OptimizeElykiaCoreApplication;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/** PostgreSQL refuse un paramètre date-heure nul dont il ne connaît pas le type ; H2 l'accepte. */
@SpringBootTest(classes = OptimizeElykiaCoreApplication.class)
@ActiveProfiles("test")
class StockAdjustmentSearchIntegrationTest extends IntegrationTestSupport {

    @Autowired private StockAdjustmentRepository repository;

    @Test
    void searchRunsWithoutAnyFilter() {
        assertDoesNotThrow(() -> repository.search(
                null, null, null, null, null, null, PageRequest.of(0, 20)));
    }

    @Test
    void searchRunsWithAPeriod() {
        assertDoesNotThrow(() -> repository.search(1L, null, null, null,
                LocalDateTime.now().minusDays(1), LocalDateTime.now(), PageRequest.of(0, 20)));
    }
}
