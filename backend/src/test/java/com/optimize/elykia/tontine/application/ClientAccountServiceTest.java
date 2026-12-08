package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.AccountService;
import com.optimize.elykia.tontine.domain.ClientAccountMovement;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.infrastructure.persistence.ClientAccountMovementRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ClientAccountServiceTest {

    @Mock private ClientAccountMovementRepository movementRepository;
    @Mock private Client client;
    @Mock private TontineDelivery delivery;
    @Mock private AccountService accountService;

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

    @Test
    void deposit_recordsMovementThenCreditsAccountThroughAccountService() {
        ClientAccountService service = new ClientAccountService(movementRepository);
        service.setAccountService(accountService);
        Account account = new Account();
        account.setId(9L);
        when(client.getAccount()).thenReturn(account);
        when(movementRepository.save(any(ClientAccountMovement.class))).thenAnswer(inv -> inv.getArgument(0));

        service.deposit(client, new BigDecimal("1500.5"), "TONTINE_DELIVERY_DEPOSIT", delivery, "REL-DEL-1", null, null);

        var order = inOrder(movementRepository, accountService);
        order.verify(movementRepository).save(any(ClientAccountMovement.class));
        order.verify(accountService).creditBalance(9L, new BigDecimal("1500.50"));
    }

    @Test
    void deposit_refusesClientWithoutAccount() {
        ClientAccountService service = new ClientAccountService(movementRepository);
        service.setAccountService(accountService);
        when(client.getAccount()).thenReturn(null);

        assertThrows(CustomValidationException.class, () -> service.deposit(
                client, new BigDecimal("100"), "TONTINE_DELIVERY_DEPOSIT", delivery, "REL-DEL-2", null, null));
        verifyNoInteractions(movementRepository, accountService);
    }
}
