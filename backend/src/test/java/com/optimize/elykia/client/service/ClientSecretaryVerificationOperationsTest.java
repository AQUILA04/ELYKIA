package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.client.controller.ClientSecretaryVerificationController;
import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientRegistrationSource;
import com.optimize.elykia.client.enumeration.SecretaryVerificationStatus;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ClientSecretaryVerificationOperationsTest {

    private ParameterService parameterService;
    private ClientSecretaryVerificationGuard guard;
    private ClientRepository clientRepository;
    private ClientService clientService;
    private ClientHistoryService historyService;
    private ClientValidationRulesService validationRulesService;
    private com.optimize.elykia.client.repository.ClientSecretaryVerificationHistoryRepository historyRepository;
    private ClientSecretaryVerificationService verificationService;

    @BeforeEach
    void setUp() {
        parameterService = mock(ParameterService.class);
        guard = new ClientSecretaryVerificationGuard(parameterService);
        clientRepository = mock(ClientRepository.class);
        clientService = mock(ClientService.class);
        historyService = mock(ClientHistoryService.class);
        validationRulesService = mock(ClientValidationRulesService.class);
        historyRepository = mock(com.optimize.elykia.client.repository.ClientSecretaryVerificationHistoryRepository.class);
        Clock fixedClock = Clock.fixed(Instant.parse("2027-01-15T10:00:00Z"), ZoneOffset.UTC);
        verificationService = new ClientSecretaryVerificationService(
                clientRepository, clientService, fixedClock, historyService, validationRulesService, historyRepository);
        when(validationRulesService.getOrDefaultConfig()).thenReturn(new com.optimize.elykia.client.entity.ClientValidationConfig());
    }

    @AfterEach
    void tearDown() {
        AgencyContext.clear();
    }

    @Test
    void verificationOff_allowsEverythingAndIgnoresSecondParameter() {
        when(parameterService.isEnabled(ClientSecretaryVerificationGuard.PARAM_VERIFICATION_REQUIRED))
                .thenReturn(false);
        when(parameterService.getValue(ClientSecretaryVerificationGuard.PARAM_ORDER_ALLOWED_BEFORE))
                .thenReturn("false");

        Client pending = clientWithStatus(1L, 10L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.PENDING);

        assertEquals(SecretaryVerificationStatus.NOT_REQUIRED, guard.initialStatusForNewClient());
        assertDoesNotThrow(() -> guard.assertCanCreateOrder(pending));
        assertDoesNotThrow(() -> guard.assertCanValidateOrSell(pending));
    }

    @Test
    void verificationOn_orderAllowedBefore_allowsCreateOrderButBlocksValidateAndSell() {
        when(parameterService.isEnabled(ClientSecretaryVerificationGuard.PARAM_VERIFICATION_REQUIRED))
                .thenReturn(true);
        when(parameterService.getValue(ClientSecretaryVerificationGuard.PARAM_ORDER_ALLOWED_BEFORE))
                .thenReturn("true");

        Client pending = clientWithStatus(1L, 10L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.PENDING);

        assertEquals(SecretaryVerificationStatus.PENDING, guard.initialStatusForNewClient());
        assertDoesNotThrow(() -> guard.assertCanCreateOrder(pending));
        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> guard.assertCanValidateOrSell(pending));
        assertTrue(ex.getMessage().contains("secrétariat"));

        Client rejected = clientWithStatus(9L, 10L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.REJECTED);
        rejected.setSecretaryVerificationNote("Pièce illisible");
        CustomValidationException rejectedCreate = assertThrows(CustomValidationException.class,
                () -> guard.assertCanCreateOrder(rejected));
        assertTrue(rejectedCreate.getMessage().contains("rejetée"));
        assertTrue(rejectedCreate.getMessage().contains("Pièce illisible"));
    }

    @Test
    void verificationOn_orderDisallowedBefore_blocksCreateOrderAndSell() {
        when(parameterService.isEnabled(ClientSecretaryVerificationGuard.PARAM_VERIFICATION_REQUIRED))
                .thenReturn(true);
        when(parameterService.getValue(ClientSecretaryVerificationGuard.PARAM_ORDER_ALLOWED_BEFORE))
                .thenReturn("false");

        Client pending = clientWithStatus(1L, 10L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.PENDING);

        CustomValidationException createEx = assertThrows(CustomValidationException.class,
                () -> guard.assertCanCreateOrder(pending));
        assertTrue(createEx.getMessage().contains("secrétariat"));
        assertThrows(CustomValidationException.class, () -> guard.assertCanValidateOrSell(pending));
    }

    @Test
    void verifiedClient_isAllowedToCreateOrderAndSell() {
        when(parameterService.isEnabled(ClientSecretaryVerificationGuard.PARAM_VERIFICATION_REQUIRED))
                .thenReturn(true);
        when(parameterService.getValue(ClientSecretaryVerificationGuard.PARAM_ORDER_ALLOWED_BEFORE))
                .thenReturn("false");

        Client verified = clientWithStatus(2L, 10L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.VERIFIED);

        assertDoesNotThrow(() -> guard.assertCanCreateOrder(verified));
        assertDoesNotThrow(() -> guard.assertCanValidateOrSell(verified));
    }

    @Test
    void rejectedClient_blocksValidationAndIncludesReason() {
        when(parameterService.isEnabled(ClientSecretaryVerificationGuard.PARAM_VERIFICATION_REQUIRED))
                .thenReturn(true);
        Client rejected = clientWithStatus(3L, 10L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.REJECTED);
        rejected.setSecretaryVerificationNote("Pièce illisible");

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> guard.assertCanValidateOrSell(rejected));
        assertTrue(ex.getMessage().contains("Pièce illisible"));
    }

    @Test
    void verify_activatesPendingCustomerSpaceClientInSameAct() {
        AgencyContext.setCurrentAgencyId(10L);
        Client customerClient = clientWithStatus(5L, 10L, ClientActivationStatus.PENDING, SecretaryVerificationStatus.PENDING);
        customerClient.setRegistrationSource(ClientRegistrationSource.CUSTOMER_SPACE);
        when(clientRepository.findById(5L)).thenReturn(Optional.of(customerClient));
        when(clientRepository.saveAndFlush(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));

        User secretary = mock(User.class);
        when(secretary.getUsername()).thenReturn("sec001");

        ClientRespDto result = verificationService.verify(secretary, 5L, "Identité conforme");

        assertEquals(SecretaryVerificationStatus.VERIFIED, result.secretaryVerificationStatus());
        assertEquals(ClientActivationStatus.ACTIVE, result.activationStatus());
        assertEquals("sec001", result.secretaryVerifiedBy());
        assertEquals("Identité conforme", result.secretaryVerificationNote());
        assertNotNull(result.secretaryVerifiedAt());
        verify(validationRulesService).validateForRegistrationActivation(customerClient);
        verify(historyRepository).save(any());
    }

    @Test
    void verify_refusesRejectedFileUntilReview() {
        AgencyContext.setCurrentAgencyId(10L);
        Client rejected = clientWithStatus(8L, 10L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.REJECTED);
        when(clientRepository.findById(8L)).thenReturn(Optional.of(rejected));
        User secretary = mock(User.class);
        when(secretary.getUsername()).thenReturn("sec001");

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> verificationService.verify(secretary, 8L, "ok"));
        assertTrue(ex.getMessage().contains("rejeté"));
    }

    @Test
    void review_requiresRejectedFileAndReason() {
        AgencyContext.setCurrentAgencyId(10L);
        Client pending = clientWithStatus(5L, 10L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.PENDING);
        when(clientRepository.findById(5L)).thenReturn(Optional.of(pending));
        User secretary = mock(User.class);
        when(secretary.getUsername()).thenReturn("sec001");

        assertThrows(CustomValidationException.class,
                () -> verificationService.review(secretary, 5L, SecretaryVerificationStatus.PENDING, "  "));
        CustomValidationException notRejected = assertThrows(CustomValidationException.class,
                () -> verificationService.review(secretary, 5L, SecretaryVerificationStatus.VERIFIED, "pièce revue"));
        assertTrue(notRejected.getMessage().contains("rejeté"));
    }

    @Test
    void review_verifiedReplaysActivationRules() {
        AgencyContext.setCurrentAgencyId(10L);
        Client rejected = clientWithStatus(5L, 10L, ClientActivationStatus.PENDING, SecretaryVerificationStatus.REJECTED);
        when(clientRepository.findById(5L)).thenReturn(Optional.of(rejected));
        when(clientRepository.saveAndFlush(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));
        User secretary = mock(User.class);
        when(secretary.getUsername()).thenReturn("sec001");

        ClientRespDto result = verificationService.review(
                secretary, 5L, SecretaryVerificationStatus.VERIFIED, "Pièce désormais lisible");

        assertEquals(SecretaryVerificationStatus.VERIFIED, result.secretaryVerificationStatus());
        assertEquals(ClientActivationStatus.ACTIVE, result.activationStatus());
        verify(validationRulesService).validateForRegistrationActivation(rejected);
        verify(historyRepository).save(any());
    }

    @Test
    void reject_requiresMandatoryReason() {
        User secretary = mock(User.class);
        assertThrows(CustomValidationException.class, () -> verificationService.reject(secretary, 5L, "   "));
    }

    @Test
    void crossAgencyClient_isInvisibleAndCannotBeVerified() {
        AgencyContext.setCurrentAgencyId(10L);
        Client otherAgencyClient = clientWithStatus(6L, 20L, ClientActivationStatus.ACTIVE, SecretaryVerificationStatus.PENDING);
        when(clientRepository.findById(6L)).thenReturn(Optional.of(otherAgencyClient));

        User secretary = mock(User.class);
        assertThrows(ResourceNotFoundException.class, () -> verificationService.verify(secretary, 6L, "ok"));
        assertThrows(ResourceNotFoundException.class, () -> verificationService.reject(secretary, 6L, "motif"));
    }

    @Test
    void controllerEndpoints_requireRoleVerifyClientOnly() throws Exception {
        for (String methodName : List.of("list", "pendingCount", "verify", "reject", "review", "history")) {
            Method method = Arrays.stream(ClientSecretaryVerificationController.class.getDeclaredMethods())
                    .filter(m -> m.getName().equals(methodName))
                    .findFirst()
                    .orElseThrow();
            PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);
            assertNotNull(preAuthorize, "Missing @PreAuthorize on " + methodName);
            assertEquals("hasAuthority('" + UserPermissionConstant.VERIFY_CLIENT + "')", preAuthorize.value());
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void profilePermissionsMatrix_grantsVerifyClientToSecretaryManagerAdminSuperAdminAndRefusesOthers() throws Exception {
        java.nio.file.Path mainYml = java.nio.file.Paths.get("src/main/resources/application.yml");
        assertTrue(java.nio.file.Files.exists(mainYml), "src/main/resources/application.yml must exist");
        Map<String, Object> root;
        try (InputStream in = java.nio.file.Files.newInputStream(mainYml)) {
            root = new Yaml().load(in);
        }
        Map<String, Object> security = (Map<String, Object>) root.get("security");
        Map<String, Object> config = (Map<String, Object>) security.get("config");
        Map<String, String> profilPermissions = (Map<String, String>) config.get("profil-permissions");
        assertNotNull(profilPermissions);

        for (String allowed : List.of("SECRETARY", "GESTIONNAIRE", "ADMIN", "SUPER_ADMIN")) {
            Set<String> perms = Arrays.stream(profilPermissions.get(allowed).split(","))
                    .map(String::trim)
                    .collect(Collectors.toSet());
            assertTrue(perms.contains(UserPermissionConstant.VERIFY_CLIENT),
                    allowed + " must have ROLE_VERIFY_CLIENT");
        }
        for (String denied : List.of("PROMOTER", "STOREKEEPER", "RECOVERY_MANAGER", "CASHIER", "USER", "CLIENT")) {
            Set<String> perms = Arrays.stream(profilPermissions.get(denied).split(","))
                    .map(String::trim)
                    .collect(Collectors.toSet());
            assertFalse(perms.contains(UserPermissionConstant.VERIFY_CLIENT),
                    denied + " must NOT have ROLE_VERIFY_CLIENT");
        }
    }

    private static Client clientWithStatus(Long id, Long agencyId, ClientActivationStatus activation, SecretaryVerificationStatus verif) {
        Client client = new Client();
        client.setId(id);
        client.setAgencyId(agencyId);
        client.setFirstname("Kossi");
        client.setLastname("Mensah");
        client.setPhone("90000001");
        client.setActivationStatus(activation);
        client.setSecretaryVerificationStatus(verif);
        client.setState(State.ENABLED);
        return client;
    }
}
