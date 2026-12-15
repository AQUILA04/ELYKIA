package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.dto.ClientLifecycleDtos;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.repository.ClientRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientArchiveServiceTest {

    private static final Long AGENCY = 7L;

    @Mock private ClientRepository clientRepository;
    @Mock private ClientOngoingOperationService ongoingOperationService;
    @Mock private ClientHistoryService historyService;

    private ClientArchiveService service;
    private Client free;
    private Client busy;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2027-02-01T10:00:00Z"), ZoneOffset.UTC);
        service = new ClientArchiveService(clientRepository, ongoingOperationService, historyService, clock);
        free = client(1L, "Ada", "Lovelace");
        busy = client(2L, "=Alan", "=Turing");
    }

    private void stubDormants() {
        when(clientRepository.findByActivationStatusAndAgencyIdAndStateNotOrderByLastnameAscFirstnameAsc(
                ClientActivationStatus.DORMANT, AGENCY, State.DELETED)).thenReturn(List.of(free, busy));
        when(ongoingOperationService.describeAll(1L)).thenReturn(List.of());
        when(ongoingOperationService.describeAll(2L)).thenReturn(List.of("Crédit en cours"));
    }

    private static Client client(Long id, String first, String last) {
        Client c = new Client();
        c.setId(id);
        c.setFirstname(first);
        c.setLastname(last);
        c.setActivationStatus(ClientActivationStatus.DORMANT);
        return c;
    }

    @Test
    void preview_countsArchivableAndProtected() {
        stubDormants();
        ClientLifecycleDtos.ArchivePreview preview = service.preview(AGENCY);
        assertEquals(2, preview.dormantCount());
        assertEquals(1, preview.archivableCount());
        assertEquals(1, preview.protectedByOngoingOpsCount());
    }

    @Test
    void archive_requiresConfirmation() {
        assertThrows(CustomValidationException.class, () -> service.archive(AGENCY, false, null));
        verify(historyService, never()).recordStatusChange(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void archive_archivesOnlyClientsWithoutOngoingOperations() {
        stubDormants();
        when(clientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(free));
        when(clientRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(busy));
        ClientLifecycleDtos.ArchiveBatchResult result = service.archive(AGENCY, true, "Fin de cycle");
        assertEquals(1, result.archivedCount());
        assertEquals(1, result.skippedWithOngoingOperationsCount());
        assertEquals(ClientActivationStatus.ARCHIVED, free.getActivationStatus());
        assertEquals(ClientActivationStatus.DORMANT, busy.getActivationStatus());
        verify(historyService).recordStatusChange(eq(1L), eq(ClientActivationStatus.DORMANT),
                eq(ClientActivationStatus.ARCHIVED), any(), eq(ClientChangeSource.WEB), eq("Fin de cycle"), any());
    }

    @Test
    void archive_requiresAgency() {
        assertThrows(CustomValidationException.class, () -> service.archive(null, true, null));
        assertThrows(CustomValidationException.class, () -> service.archive(0L, true, null));
        assertThrows(CustomValidationException.class, () -> service.archive(-1L, true, null));
    }

    @Test
    void archive_skipsClientRenewedWhileTheBatchRuns() {
        when(clientRepository.findByActivationStatusAndAgencyIdAndStateNotOrderByLastnameAscFirstnameAsc(
                ClientActivationStatus.DORMANT, AGENCY, State.DELETED)).thenReturn(List.of(free, busy));
        when(ongoingOperationService.describeAll(2L)).thenReturn(List.of("Crédit en cours"));
        free.setActivationStatus(ClientActivationStatus.ACTIVE);
        when(clientRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(free));
        when(clientRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(busy));
        ClientLifecycleDtos.ArchiveBatchResult result = service.archive(AGENCY, true, null);
        assertEquals(0, result.archivedCount());
        assertEquals(2, result.skippedWithOngoingOperationsCount());
        assertEquals(ClientActivationStatus.ACTIVE, free.getActivationStatus());
        assertEquals(ClientActivationStatus.DORMANT, busy.getActivationStatus());
        verify(historyService, never()).recordStatusChange(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void exportCsv_neutralisesFormulaInjection() {
        stubDormants();
        String csv = new String(service.exportCsv(AGENCY), StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFCode;Nom complet"));
        assertTrue(csv.contains("'=Alan =Turing") || csv.contains("'=Turing =Alan"), csv);
        assertTrue(csv.contains("Crédit en cours"));
    }
}
