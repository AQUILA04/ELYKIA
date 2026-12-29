package com.optimize.elykia.customer.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.facade.AuthSource;
import com.optimize.common.securities.security.facade.IssuedTokenPair;
import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientRegistrationSource;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.customer.web.dto.CustomerLoginResponse;
import com.optimize.elykia.customer.web.dto.CustomerRegisterRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.ArgumentCaptor;

@ExtendWith(MockitoExtension.class)
class CustomerRegistrationServiceTest {

    @Mock private CustomerOtpService customerOtpService;
    @Mock private ClientRepository clientRepository;
    @Mock private ClientService clientService;
    @Mock private CustomerUserProvisioningService provisioningService;
    @Mock private UserRepository userRepository;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private SecurityAuthFacade securityAuthFacade;
    @Mock private com.optimize.elykia.organization.infrastructure.persistence.LocalityRepository localityRepository;
    @Mock private com.optimize.elykia.client.service.ClientValidationRulesService validationRulesService;

    @InjectMocks
    private CustomerRegistrationService service;

    @Test
    void register_rejectsInvalidPhone() {
        CustomerRegisterRequest request = validRequest();
        request.setPhone("12");

        assertThrows(CustomValidationException.class, () -> service.register(request));
    }

    @Test
    void register_rejectsNonTogolesePrefix() {
        CustomerRegisterRequest request = validRequest();
        request.setPhone("94123456");

        assertThrows(CustomValidationException.class, () -> service.register(request));
        verifyNoInteractions(customerOtpService, clientRepository);
    }

    @Test
    void register_rejectsExistingPhone() {
        CustomerRegisterRequest request = validRequest();
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.of(mock(User.class)));

        assertThrows(CustomValidationException.class, () -> service.register(request));
    }

    @Test
    void register_rejectsUnderage() {
        CustomerRegisterRequest request = validRequest();
        request.setDateOfBirth(LocalDate.now().minusYears(17));
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);

        org.mockito.Mockito.doThrow(new CustomValidationException("Le client doit avoir au moins 18 ans."))
                .when(validationRulesService)
                .validateForCustomerSpaceRegistration(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());

        CustomValidationException ex =
                assertThrows(CustomValidationException.class, () -> service.register(request));
        assertTrue(ex.getMessage().contains("18 ans"));
    }

    @Test
    void register_rejectsPhonePrefixRemovedFromValidationRules() {
        CustomerRegisterRequest request = validRequest();
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        org.mockito.Mockito.doThrow(new CustomValidationException("Préfixe téléphonique non autorisé (90)."))
                .when(validationRulesService)
                .validateForCustomerSpaceRegistration(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.eq("90123456"),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());

        CustomValidationException ex =
                assertThrows(CustomValidationException.class, () -> service.register(request));
        assertTrue(ex.getMessage().contains("Préfixe"));
        verify(clientRepository, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    @Test
    void register_rejectsShortPhoto() {
        CustomerRegisterRequest request = validRequest();
        request.setProfilPhoto("tiny");
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        when(localityRepository.existsByName("Tokoin")).thenReturn(true);

        assertThrows(CustomValidationException.class, () -> service.register(request));
    }

    @Test
    void register_rejectsUnknownLocality() {
        CustomerRegisterRequest request = validRequest();
        request.setQuarter("ZoneInconnue");
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        when(localityRepository.existsByName("ZoneInconnue")).thenReturn(false);

        CustomValidationException ex =
                assertThrows(CustomValidationException.class, () -> service.register(request));
        assertEquals("Veuillez choisir votre zone dans la liste.", ex.getMessage());
    }

    @Test
    void register_acceptsCustomQuarterWithoutCreatingLocality() {
        CustomerRegisterRequest request = validRequest();
        request.setCustomQuarter(true);
        request.setQuarter("  Zone   Adidogome  ");
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(user("90123456")));
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        when(clientRepository.saveAndFlush(any(Client.class))).thenAnswer(inv -> {
            Client c = inv.getArgument(0);
            c.setId(55L);
            return c;
        });
        when(clientRepository.findById(55L)).thenAnswer(inv -> {
            Client c = new Client();
            c.setId(55L);
            c.setFirstname("Ada");
            c.setLastname("Lovelace");
            c.setPhone("90123456");
            c.setActivationStatus(ClientActivationStatus.PENDING);
            return Optional.of(c);
        });
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(securityAuthFacade.issueCustomerTokens(auth))
                .thenReturn(new IssuedTokenPair("jwt-token", "refresh-tok", Instant.now().plusSeconds(3600), AuthSource.LEGACY_JWT));

        service.register(request);

        ArgumentCaptor<Client> clientCaptor = ArgumentCaptor.forClass(Client.class);
        verify(clientRepository).saveAndFlush(clientCaptor.capture());
        assertEquals("Zone Adidogome", clientCaptor.getValue().getQuarter());
        assertTrue(clientCaptor.getValue().isCustomQuarter());
        verifyNoInteractions(localityRepository);
    }

    @Test
    void register_rejectsCustomQuarterSentinel() {
        CustomerRegisterRequest request = validRequest();
        request.setCustomQuarter(true);
        request.setQuarter("AUTRES (à préciser)");
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);

        CustomValidationException ex =
                assertThrows(CustomValidationException.class, () -> service.register(request));
        assertEquals("Précisez le nom de votre zone.", ex.getMessage());
    }

    @Test
    void register_createsPendingClientWithoutIdDocument() {
        CustomerRegisterRequest request = validRequest();
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(user("90123456")));
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        when(localityRepository.existsByName("Tokoin")).thenReturn(true);
        when(clientRepository.saveAndFlush(any(Client.class))).thenAnswer(inv -> {
            Client c = inv.getArgument(0);
            c.setId(55L);
            return c;
        });
        when(clientRepository.findById(55L)).thenAnswer(inv -> {
            Client c = new Client();
            c.setId(55L);
            c.setFirstname("Ada");
            c.setLastname("Lovelace");
            c.setPhone("90123456");
            c.setActivationStatus(ClientActivationStatus.PENDING);
            return Optional.of(c);
        });
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(securityAuthFacade.issueCustomerTokens(auth))
                .thenReturn(new IssuedTokenPair("jwt-token", "refresh-tok", Instant.now().plusSeconds(3600), AuthSource.LEGACY_JWT));

        CustomerLoginResponse response = service.register(request);

        assertEquals("jwt-token", response.getToken());
        assertEquals("55", response.getClientId());
        assertEquals("PENDING", response.getActivationStatus());
        ArgumentCaptor<Client> clientCaptor = ArgumentCaptor.forClass(Client.class);
        verify(clientRepository).saveAndFlush(clientCaptor.capture());
        assertEquals(ClientRegistrationSource.CUSTOMER_SPACE, clientCaptor.getValue().getRegistrationSource());
        assertFalse(clientCaptor.getValue().isCustomQuarter());
        verify(provisioningService).provisionSelfRegistered(any(Client.class), eq("1234"));
        verify(clientService).uploadClientPhotos(eq(55L), any(byte[].class), eq(null));
        verify(clientService).evictClientListCaches();
    }

    @Test
    void register_persistsGpsWhenProvided() {
        CustomerRegisterRequest request = validRequest();
        request.setLatitude(6.13145);
        request.setLongitude(1.22267);
        request.setMll("https://www.google.com/maps/search/?api=1&query=6.13145,1.22267");
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(user("90123456")));
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        when(localityRepository.existsByName("Tokoin")).thenReturn(true);
        when(clientRepository.saveAndFlush(any(Client.class))).thenAnswer(inv -> {
            Client c = inv.getArgument(0);
            assertEquals(6.13145, c.getLatitude());
            assertEquals(1.22267, c.getLongitude());
            assertTrue(c.getMll().contains("6.13145,1.22267"));
            c.setId(55L);
            return c;
        });
        when(clientRepository.findById(55L)).thenAnswer(inv -> {
            Client c = new Client();
            c.setId(55L);
            c.setFirstname("Ada");
            c.setLastname("Lovelace");
            c.setPhone("90123456");
            c.setActivationStatus(ClientActivationStatus.PENDING);
            return Optional.of(c);
        });
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(securityAuthFacade.issueCustomerTokens(auth))
                .thenReturn(new IssuedTokenPair("jwt-token", "refresh-tok", Instant.now().plusSeconds(3600), AuthSource.LEGACY_JWT));

        service.register(request);

        verify(clientRepository).saveAndFlush(any(Client.class));
    }

    @Test
    void register_rejectsExistingCardIdWhenProvided() {
        CustomerRegisterRequest request = validRequest();
        request.setCardType("CENI");
        request.setCardID("CARD-1");
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        when(clientRepository.existsByCardID("CARD-1")).thenReturn(true);

        assertThrows(CustomValidationException.class, () -> service.register(request));
    }

    private static CustomerRegisterRequest validRequest() {
        CustomerRegisterRequest request = new CustomerRegisterRequest();
        request.setPhone("90123456");
        request.setOtpProofToken("proof");
        request.setFirstname("Ada");
        request.setLastname("Lovelace");
        request.setAddress("Lome");
        request.setQuarter("Tokoin");
        request.setDateOfBirth(LocalDate.of(1990, 1, 1));
        request.setOccupation("Commercante");
        request.setProfilPhoto(longBase64Photo());
        request.setPin("1234");
        return request;
    }

    private static User user(String username) {
        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setPinConfigured(true);
        return new User("Ada", "Lovelace", "F", "a@example.com", username, account);
    }

    private static String longBase64Photo() {
        byte[] bytes = new byte[800];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (i % 127);
        }
        return Base64.getEncoder().encodeToString(bytes);
    }
}
