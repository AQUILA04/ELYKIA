package com.optimize.elykia.tontine.application;

import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.tontine.domain.ClientAccountMovement;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.infrastructure.persistence.ClientAccountMovementRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ClientAccountServiceTest {

    @Mock private ClientAccountMovementRepository movementRepository;
    @Mock private Client client;
    @Mock private TontineDelivery delivery;

    @Test
    void recordMovement_persistsCompleteClientAccountTraceForTontineDelivery() {
        // Given
        ClientAccountService service = new ClientAccountService(movementRepository);
        ArgumentCaptor<ClientAccountMovement> movementCaptor = ArgumentCaptor.forClass(ClientAccountMovement.class);

        // When
        service.recordMovement(client, 12_500.0, "TONTINE_DELIVERY", delivery);

        // Then
        verify(movementRepository).save(movementCaptor.capture());
        ClientAccountMovement movement = movementCaptor.getValue();
        assertSame(client, movement.getClient());
        assertEquals(new java.math.BigDecimal("12500.00"), movement.getAmount());
        assertEquals("TONTINE_DELIVERY", movement.getMovementType());
        assertSame(delivery, movement.getTontineDelivery());
        assertEquals(LocalDate.now(), movement.getCreationDate());
    }
}
