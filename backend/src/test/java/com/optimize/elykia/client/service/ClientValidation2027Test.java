package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.api.ClientOngoingOperationPort;
import com.optimize.elykia.client.dto.ClientLifecycleDtos;
import com.optimize.elykia.client.dto.ClientRenewRequestDto;
import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.entity.ClientRolloverRun;
import com.optimize.elykia.client.entity.ClientValidationConfig;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Tests d'invariants pour Validation des clients 2027 (Lot 1.1 — table « Cas qui faussent l'opération »).
 */
@ExtendWith(MockitoExtension.class)
class ClientValidation2027Test {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2027-01-05T10:00:00Z"), ZoneOffset.UTC);

    @Mock private ClientValidationConfigRepository configRepository;
    @Mock private ClientIdCardTypeRepository idCardTypeRepository;
    @Mock private ClientRepository clientRepository;
    @Mock private ClientService clientService;
    @Mock private ClientHistoryService historyService;
    @Mock private PhotoStoreRepository photoStoreRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private ClientRolloverRunRepository rolloverRunRepository;

    private ClientValidationRulesService rulesService;
    private ClientRenewalService renewalService;
    private ClientRolloverService rolloverService;

    @BeforeEach
    void setUp() {
        rulesService = new ClientValidationRulesService(configRepository, idCardTypeRepository);
        rulesService.setClock(FIXED_CLOCK);

        renewalService = new ClientRenewalService(
                clientRepository, clientService, rulesService, historyService, photoStoreRepository, eventPublisher);
        renewalService.setClock(FIXED_CLOCK);

        rolloverService = new ClientRolloverService(
                clientRepository, rolloverRunRepository, configRepository, historyService);
        rolloverService.setClock(FIXED_CLOCK);

        lenient().when(configRepository.findById(ClientValidationConfig.SINGLETON_ID))
                .thenReturn(Optional.of(new ClientValidationConfig()));
        lenient().when(idCardTypeRepository.findByActiveTrueOrderByIdAsc()).thenReturn(List.of());
    }

    @Test
    void nouvelleOperationSurClientNonActifEstRefuseeAvecMessageMetier() {
        for (ClientActivationStatus blocked : List.of(
                ClientActivationStatus.DORMANT,
                ClientActivationStatus.ARCHIVED,
                ClientActivationStatus.PENDING,
                ClientActivationStatus.REJECTED)) {
            Client c = new Client();
            c.setActivationStatus(blocked);
            assertFalse(c.isActivationActive());
            assertThrows(CustomValidationException.class, c::requireActiveForNewOperation,
                    "Le statut " + blocked + " doit bloquer toute nouvelle opération (RG-31)");
        }

        Client nullStatus = new Client();
        nullStatus.setActivationStatus(null);
        assertFalse(nullStatus.isActivationActive());
        assertThrows(CustomValidationException.class, nullStatus::requireActiveForNewOperation);

        Client active = new Client();
        active.setActivationStatus(ClientActivationStatus.ACTIVE);
        assertTrue(active.isActivationActive());
        assertDoesNotThrow(active::requireActiveForNewOperation);
    }

    @Test
    void numeroGeneriqueInterditEstRefuseAuRenouvellement() {
        Client dormant = sampleClient(10L, ClientActivationStatus.DORMANT);
        dormant.setCardPhotoUrl("https://s3.example/card.jpg");

        ClientRenewRequestDto genericPhone = new ClientRenewRequestDto(
                "Kodjo", "Agbeko", "Adidogomé", "96666666", "CNI1234567", "CNI",
                LocalDate.of(1990, 5, 10), "Adidogomé", "Commerçant",
                "Ama Mensah", "90112233", "Lomé", 6.13, 1.22, null,
                "COM001", "COM001", true, null, null,
                LocalDateTime.of(2027, 1, 5, 9, 0), ClientChangeSource.MOBILE);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> rulesService.validateForRenewal(genericPhone, dormant, true));
        assertTrue(ex.getMessage().contains("générique"), ex.getMessage());
    }

    @Test
    void numeroPieceGeneriqueInterditEtAgeInsuffisantEtPrefixeInvalideSontRefuses() {
        Client dormant = sampleClient(11L, ClientActivationStatus.DORMANT);
        dormant.setCardPhotoUrl("https://s3.example/card.jpg");

        ClientRenewRequestDto invalid = new ClientRenewRequestDto(
                "A1", "B", "Lomé", "55123456", "215723491254", "CNI",
                LocalDate.of(2012, 1, 1), "Adidogomé", "Commerçant",
                null, "55123456", null, 6.13, 1.22, null,
                "COM001", "COM001", false, null, null,
                LocalDateTime.of(2027, 1, 5, 9, 0), ClientChangeSource.WEB);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> rulesService.validateForRenewal(invalid, dormant, true));
        assertTrue(ex.getMessage().contains("au moins 18 ans"));
        assertTrue(ex.getMessage().contains("Préfixe téléphonique non autorisé"));
        assertTrue(ex.getMessage().contains("pièce générique"));
        assertTrue(ex.getMessage().contains("vérifié avec le client"));
    }

    @Test
    void renouvellementAutoriseCorrectionNomAvecCreditEnCoursEtHistoriseEtatsEtChamps() {
        Client dormant = sampleClient(20L, ClientActivationStatus.DORMANT);
        dormant.setCreditInProgress(true);
        dormant.setCardPhotoUrl("https://s3.example/card.jpg");

        when(clientService.getById(20L)).thenReturn(dormant);
        when(clientRepository.saveAndFlush(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));

        ClientRenewRequestDto req = new ClientRenewRequestDto(
                "Kodjo Corrigé", "Agbeko", "Adidogomé", "90123456", "CNI998877", "CNI",
                LocalDate.of(1990, 5, 10), "Adidogomé", "Commerçant",
                "Ama Mensah", "91223344", "Lomé", 6.13, 1.22, null,
                "COM001", "COM001", true, null, null,
                LocalDateTime.of(2027, 1, 5, 8, 30), ClientChangeSource.MOBILE);

        ClientRespDto result = renewalService.renew(20L, req);

        assertEquals(ClientActivationStatus.ACTIVE, result.activationStatus());
        assertEquals("Kodjo Corrigé", result.firstname());
        assertEquals(2027, result.activeCycleYear());
        assertTrue(result.phoneVerifiedWithClient());
        verify(historyService).recordFieldChanges(eq(20L), anyString(), argThat(m -> m.containsKey("firstname")),
                eq(LocalDateTime.of(2027, 1, 5, 8, 30)), anyString(), eq(ClientChangeSource.MOBILE));
        verify(historyService).recordStatusChange(eq(20L), eq(ClientActivationStatus.DORMANT),
                eq(ClientActivationStatus.ACTIVE), anyString(), eq(ClientChangeSource.MOBILE), anyString(),
                eq(LocalDateTime.of(2027, 1, 5, 8, 30)));
    }

    @Test
    void rechercheAgenceExacteNeFuitePasLePortefeuilleDunAutreCommercial() {
        Client other = sampleClient(30L, ClientActivationStatus.DORMANT);
        other.setCollector("COM999");
        other.setAgencyId(5L);
        other.setPhone("90555555");
        when(clientRepository.findIdByNormalizedPhone(0L, "90555555")).thenReturn(List.of(30L));
        when(clientRepository.findById(30L)).thenReturn(Optional.of(other));

        com.optimize.common.securities.security.agency.AgencyContext.setCurrentAgencyId(5L);
        try {
            ClientLifecycleDtos.AgencyLookupResponse resp = renewalService.lookupInAgency("90555555", null);
            assertEquals("ASSIGNED_OTHER_COMMERCIAL", resp.outcome());
            assertEquals("COM999", resp.assignedCommercialUsername());
            assertNull(resp.client(), "Ne jamais exposer la fiche d'un client suivi par un autre commercial (CH-06 A)");

            Client archived = sampleClient(31L, ClientActivationStatus.ARCHIVED);
            archived.setCollector("COM999");
            archived.setAgencyId(5L);
            archived.setPhone("90666666");
            when(clientRepository.findIdByNormalizedPhone(0L, "90666666")).thenReturn(List.of(31L));
            when(clientRepository.findById(31L)).thenReturn(Optional.of(archived));

            ClientLifecycleDtos.AgencyLookupResponse respArchived = renewalService.lookupInAgency("90666666", null);
            assertEquals("CLAIMABLE", respArchived.outcome());
            assertNotNull(respArchived.client());
            assertEquals(31L, respArchived.client().id());
        } finally {
            com.optimize.common.securities.security.agency.AgencyContext.clear();
        }
    }

    @Test
    void bascule2027EstIdempotenteEtRespecteCapturedAtEtExclutPromoteursEtPending() {
        Client oldClient = sampleClient(1L, ClientActivationStatus.ACTIVE);
        oldClient.setCapturedAt(LocalDateTime.of(2026, 12, 30, 14, 0));

        Client capturedIn2027 = sampleClient(2L, ClientActivationStatus.ACTIVE);
        capturedIn2027.setCapturedAt(LocalDateTime.of(2027, 1, 1, 8, 0));

        Client alreadyRenewed = sampleClient(3L, ClientActivationStatus.ACTIVE);
        alreadyRenewed.setCapturedAt(LocalDateTime.of(2025, 6, 1, 9, 0));
        alreadyRenewed.setLastRenewedAt(LocalDateTime.of(2027, 1, 2, 10, 0));

        Client promoter = sampleClient(4L, ClientActivationStatus.ACTIVE);
        promoter.setClientType(ClientType.PROMOTER);
        promoter.setCapturedAt(LocalDateTime.of(2025, 1, 1, 9, 0));

        when(clientRepository.findByActivationStatusAndStateNot(ClientActivationStatus.ACTIVE, State.DELETED))
                .thenReturn(List.of(oldClient, capturedIn2027, alreadyRenewed, promoter));
        when(clientRepository.countByActivationStatusAndStateNot(ClientActivationStatus.PENDING, State.DELETED))
                .thenReturn(3L);
        when(rolloverRunRepository.save(any(ClientRolloverRun.class))).thenAnswer(inv -> {
            ClientRolloverRun r = inv.getArgument(0);
            r.setId(99L);
            return r;
        });

        ClientLifecycleDtos.RolloverResult first = rolloverService.executeRollover(
                new ClientLifecycleDtos.RolloverRequest(2027, LocalDate.of(2027, 1, 1), true, "Bascule test"));

        assertEquals(1L, first.affectedCount());
        assertEquals(3L, first.remainingActiveCount());
        assertEquals(3L, first.pendingKeptCount());
        assertEquals(ClientActivationStatus.DORMANT, oldClient.getActivationStatus());
        assertEquals(ClientActivationStatus.ACTIVE, capturedIn2027.getActivationStatus());
        assertEquals(ClientActivationStatus.ACTIVE, alreadyRenewed.getActivationStatus());
        assertEquals(ClientActivationStatus.ACTIVE, promoter.getActivationStatus());

        // Rejeu idempotent (RG-16) : oldClient n'est plus dans ACTIVE
        when(clientRepository.findByActivationStatusAndStateNot(ClientActivationStatus.ACTIVE, State.DELETED))
                .thenReturn(List.of(capturedIn2027, alreadyRenewed, promoter));
        ClientLifecycleDtos.RolloverResult replay = rolloverService.executeRollover(
                new ClientLifecycleDtos.RolloverRequest(2027, LocalDate.of(2027, 1, 1), true, "Rejeu"));
        assertEquals(0L, replay.affectedCount());
        assertEquals(3L, replay.remainingActiveCount());
    }

    @Test
    void agregateurOperationsEnCoursCumuleTousLesModulesSansCycle() {
        ClientOngoingOperationPort salePort = id -> List.of("1 crédit(s) non soldé(s)");
        ClientOngoingOperationPort tontinePort = id -> List.of("1 participation(s) tontine en cours");
        ClientOngoingOperationService service = new ClientOngoingOperationService(List.of(salePort, tontinePort));

        assertTrue(service.hasOngoingOperations(42L));
        assertEquals(2, service.describeAll(42L).size());
    }

    @Test
    void creationSansBasculeResteActiveEtSaisieAnterieureApresBasculeEstDormante() {
        assertEquals(ClientActivationStatus.ACTIVE, ClientCycleClassifier.forNewClient(
                LocalDateTime.of(2026, 12, 30, 14, 0), ClientType.CLIENT, null));

        ClientRolloverRun run = new ClientRolloverRun();
        run.setCutoffDate(LocalDate.of(2027, 1, 1));
        run.setExcludePromoters(true);
        assertEquals(ClientActivationStatus.DORMANT, ClientCycleClassifier.forNewClient(
                LocalDateTime.of(2026, 12, 30, 14, 0), ClientType.CLIENT, run));
        assertEquals(ClientActivationStatus.ACTIVE, ClientCycleClassifier.forNewClient(
                LocalDateTime.of(2026, 12, 30, 14, 0), ClientType.PROMOTER, run));
    }

    @Test
    void reglesCommunesSAppliquentMemeSiLeDrapeauStrictEstFerme() {
        ClientValidationConfig relaxed = new ClientValidationConfig();
        relaxed.setStrictValidationEnabled(false);
        when(configRepository.findById(ClientValidationConfig.SINGLETON_ID)).thenReturn(Optional.of(relaxed));

        Client client = sampleClient(12L, ClientActivationStatus.ACTIVE);
        client.setPhone("96666666");
        client.setPhoneVerifiedWithClient(true);
        client.setLatitude(6.13);
        client.setLongitude(1.22);
        client.setCardPhotoUrl("https://s3.example/card.jpg");

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> rulesService.validateForCreation(client, true, false));
        assertTrue(ex.getMessage().contains("générique"), ex.getMessage());
    }

    @Test
    void saisieDeLaVersionPrecedenteEstRecueSansPositionNiConfirmation() {
        Client client = sampleClient(14L, ClientActivationStatus.ACTIVE);
        client.setPhone("90123456");
        client.setPhoneVerifiedWithClient(false);
        client.setLatitude(null);
        client.setLongitude(null);
        client.setCardPhotoUrl("https://s3.example/card.jpg");

        rulesService.validateForCreation(client, true, false);
    }

    @Test
    void confirmationTelephoneOublieeEstRefuseeALaCreation() {
        Client client = sampleClient(13L, ClientActivationStatus.ACTIVE);
        client.setPhone("90123456");
        client.setPhoneVerifiedWithClient(false);
        client.setLatitude(6.13);
        client.setLongitude(1.22);
        client.setCardPhotoUrl("https://s3.example/card.jpg");

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> rulesService.validateForCreation(client, true, true));
        assertTrue(ex.getMessage().contains("vérifié avec le client"), ex.getMessage());
    }

    @Test
    void typeDePieceInconnuOuTousInactifsEstRefuse() {
        Client dormant = sampleClient(14L, ClientActivationStatus.DORMANT);
        dormant.setCardPhotoUrl("https://s3.example/card.jpg");
        ClientRenewRequestDto unknown = renewRequest("TITRE_INCONNU");
        CustomValidationException unknownEx = assertThrows(CustomValidationException.class,
                () -> rulesService.validateForRenewal(unknown, dormant, true));
        assertTrue(unknownEx.getMessage().contains("inconnu"), unknownEx.getMessage());

        com.optimize.elykia.client.entity.ClientIdCardType inactive =
                new com.optimize.elykia.client.entity.ClientIdCardType();
        inactive.setCode("CNI");
        inactive.setLabel("CNI");
        inactive.setActive(false);
        inactive.setMinLength(6);
        inactive.setMaxLength(26);
        when(idCardTypeRepository.findAllByOrderByIdAsc()).thenReturn(List.of(inactive));

        CustomValidationException inactiveEx = assertThrows(CustomValidationException.class,
                () -> rulesService.validateForRenewal(renewRequest("CNI"), dormant, true));
        assertTrue(inactiveEx.getMessage().contains("Aucun type"), inactiveEx.getMessage());
    }

    @Test
    void rechercheAgenceNeRevendiquePasLeSeulCollecteurTontineNiUneAutreAgence() {
        com.optimize.common.securities.security.agency.AgencyContext.setCurrentAgencyId(5L);
        try {
            Client tontineOnly = sampleClient(40L, ClientActivationStatus.DORMANT);
            tontineOnly.setCollector(null);
            tontineOnly.setTontineCollector("COM777");
            tontineOnly.setAgencyId(5L);
            when(clientRepository.findIdByNormalizedPhone(0L, "90777777")).thenReturn(List.of(40L));
            when(clientRepository.findById(40L)).thenReturn(Optional.of(tontineOnly));

            ClientLifecycleDtos.AgencyLookupResponse assigned = renewalService.lookupInAgency("90777777", null);
            assertEquals("ASSIGNED_OTHER_COMMERCIAL", assigned.outcome());
            assertEquals("COM777", assigned.assignedCommercialUsername());
            assertNull(assigned.client());

            Client otherAgency = sampleClient(41L, ClientActivationStatus.DORMANT);
            otherAgency.setAgencyId(9L);
            otherAgency.setCollector(null);
            when(clientRepository.findIdByNormalizedPhone(0L, "90888888")).thenReturn(List.of(41L));
            when(clientRepository.findById(41L)).thenReturn(Optional.of(otherAgency));

            ClientLifecycleDtos.AgencyLookupResponse missing = renewalService.lookupInAgency("90888888", null);
            assertEquals("NOT_FOUND", missing.outcome());
            assertNull(missing.client());
        } finally {
            com.optimize.common.securities.security.agency.AgencyContext.clear();
        }
    }

    @Test
    void archivageSansControleDOperationsEchoueFerme() {
        Client dormant = sampleClient(1L, ClientActivationStatus.DORMANT);
        when(clientRepository.findById(1L)).thenReturn(Optional.of(dormant));
        assertThrows(IllegalStateException.class, () -> rolloverService.archiveClient(1L, "motif"));
    }

    @Test
    void operationSurDormantAccepteeUniquementAvecMarqueurDeRenouvellementLocal() {
        Client dormant = sampleClient(7L, ClientActivationStatus.DORMANT);
        com.optimize.elykia.client.repository.ClientRenewalAnomalyRepository anomalyRepository =
                mock(com.optimize.elykia.client.repository.ClientRenewalAnomalyRepository.class);
        when(anomalyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        ClientRenewalAnomalyService anomalyService = new ClientRenewalAnomalyService(anomalyRepository);
        anomalyService.registerBypass();
        LocalRenewalAttemptContext.set("attempt-local-1");
        try {
            assertDoesNotThrow(dormant::requireActiveForNewOperation);
            assertEquals(ClientActivationStatus.DORMANT, dormant.getActivationStatus());
            verify(anomalyRepository).save(any());
            LocalRenewalAttemptContext.clear();
            assertThrows(CustomValidationException.class, dormant::requireActiveForNewOperation);
        } finally {
            LocalRenewalAttemptContext.clear();
            DormantOperationBypass.register(null);
        }
    }

    @Test
    void inscriptionEspaceClientSuitAgePrefixesEtNumerosGeneriquesDuParametrage() {
        ClientValidationConfig cfg = new ClientValidationConfig();
        cfg.setMinAge(21);
        cfg.setAllowedPhonePrefixes("70,71");
        cfg.setForbiddenGenericPhones("70111111");
        when(configRepository.findById(ClientValidationConfig.SINGLETON_ID)).thenReturn(Optional.of(cfg));

        CustomValidationException underage = assertThrows(CustomValidationException.class, () ->
                rulesService.validateForCustomerSpaceRegistration(
                        "Awa", "Mensah", LocalDate.of(2008, 1, 1), "70123456",
                        null, null, "Lomé", "Tokoin", "Commerçante"));
        assertTrue(underage.getMessage().contains("21"));

        CustomValidationException prefix = assertThrows(CustomValidationException.class, () ->
                rulesService.validateForCustomerSpaceRegistration(
                        "Awa", "Mensah", LocalDate.of(1990, 1, 1), "90123456",
                        null, null, "Lomé", "Tokoin", "Commerçante"));
        assertTrue(prefix.getMessage().contains("Préfixe"));

        CustomValidationException generic = assertThrows(CustomValidationException.class, () ->
                rulesService.validateForCustomerSpaceRegistration(
                        "Awa", "Mensah", LocalDate.of(1990, 1, 1), "70111111",
                        null, null, "Lomé", "Tokoin", "Commerçante"));
        assertTrue(generic.getMessage().contains("générique"));

        assertDoesNotThrow(() -> rulesService.validateForCustomerSpaceRegistration(
                "Awa", "Mensah", LocalDate.of(1990, 1, 1), "70123456",
                null, null, "Lomé", "Tokoin", "Commerçante"));
    }

    private static ClientRenewRequestDto renewRequest(String cardType) {
        return new ClientRenewRequestDto(
                "Kodjo", "Agbeko", "Adidogomé", "90123456", "CNI998877", cardType,
                LocalDate.of(1990, 5, 10), "Adidogomé", "Commerçant",
                "Ama Mensah", "90112233", "Lomé", 6.13, 1.22, null,
                "COM001", "COM001", true, null, null,
                LocalDateTime.of(2027, 1, 5, 9, 0), ClientChangeSource.WEB);
    }

    private static Client sampleClient(Long id, ClientActivationStatus status) {
        Client c = new Client();
        c.setId(id);
        c.setState(State.ENABLED);
        c.setFirstname("Kodjo");
        c.setLastname("Agbeko");
        c.setPhone("90112233");
        c.setCardID("CNI112233");
        c.setCardType("CNI");
        c.setDateOfBirth(LocalDate.of(1990, 5, 10));
        c.setAddress("Adidogomé");
        c.setQuarter("Adidogomé");
        c.setOccupation("Commerçant");
        c.setCollector("COM001");
        c.setTontineCollector("COM001");
        c.setClientType(ClientType.CLIENT);
        c.setActivationStatus(status);
        return c;
    }
}
