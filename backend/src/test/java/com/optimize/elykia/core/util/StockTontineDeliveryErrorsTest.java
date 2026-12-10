package com.optimize.elykia.core.util;

import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StockTontineDeliveryErrorsTest {

    @Test
    void persistenceConflictDoesNotExposeTheSqlText() {
        PSQLException sql = new PSQLException(
                "ERROR: duplicate key value violates unique constraint \"uk_stock_tontine_request_item_source_active\"\n"
                        + "  Detail: Key (request_item_id, delivery_item_id)=(260, 1678) already exists.",
                PSQLState.UNIQUE_VIOLATION);
        DataIntegrityViolationException failure = new DataIntegrityViolationException(
                "could not execute statement", sql);

        assertTrue(StockTontineDeliveryErrors.isPersistenceConflict(failure));
        String shown = StockTontineDeliveryErrors.PERSISTENCE_MESSAGE;
        assertFalse(shown.toLowerCase().contains("duplicate"));
        assertFalse(shown.toLowerCase().contains("constraint"));
        assertFalse(shown.contains("uk_"));
        assertFalse(shown.contains("260"));
        assertFalse(shown.toLowerCase().contains("sql"));
        assertTrue(shown.contains("Aucune quantité n'est sortie du stock"));
    }

    @Test
    void businessFailureIsNotAPersistenceConflict() {
        assertFalse(StockTontineDeliveryErrors.isPersistenceConflict(
                new IllegalStateException("Seules les demandes au statut VALIDATED peuvent être livrées.")));
    }
}
