package com.optimize.elykia.customer.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.facade.AuthSource;
import com.optimize.common.securities.security.facade.IssuedTokenPair;
import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.customer.web.dto.CustomerCheckPhoneResponse;
import com.optimize.elykia.customer.web.dto.CustomerLoginRequest;
import com.optimize.elykia.customer.web.dto.CustomerLoginResponse;
import com.optimize.elykia.customer.web.dto.CustomerOtpSendResponse;
import com.optimize.elykia.customer.web.dto.CustomerOtpVerifyRequest;
import com.optimize.elykia.customer.web.dto.CustomerOtpVerifyResponse;
import com.optimize.elykia.customer.web.dto.CustomerPhoneRequest;
import com.optimize.elykia.customer.web.dto.CustomerRegisterRequest;
import com.optimize.elykia.customer.web.dto.CustomerSetupPinRequest;
import com.optimize.elykia.notification.api.NotificationHubOtpModels.OtpSendResponse;
import com.optimize.elykia.shared.util.PhoneNormalizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerAuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private SecurityAuthFacade securityAuthFacade;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CustomerContextService contextService;
    @Mock private CustomerOtpService customerOtpService;
    @Mock private ClientRepository clientRepository;
    @Mock private CustomerRegistrationService customerRegistrationService;
    @Mock private CustomerActivityLogService activityLogService;
    @Mock private com.optimize.elykia.organization.application.LocalityService localityService;

    @InjectMocks
    private CustomerAuthService customerAuthService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(customerAuthService, "jwtExpirationMs", 86_400_000L);
    }

    @Test
    void listLocalities_returnsSortedNames() {
        com.optimize.elykia.organization.domain.Locality b = new com.optimize.elykia.organization.domain.Locality();
        b.setId(2L);
        b.setName("Bè");
        com.optimize.elykia.organization.domain.Locality a = new com.optimize.elykia.organization.domain.Locality();
        a.setId(1L);
        a.setName("Agoè");
        when(localityService.getAll()).thenReturn(java.util.List.of(b, a));

        var list = customerAuthService.listLocalities();

        assertEquals(2, list.size());
        assertEquals("Agoè", list.get(0).getName());
        assertEquals("Bè", list.get(1).getName());
    }

    @Test
    void checkPhone_returnsCanRegisterWhenUnknown() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("92181351")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("92181351")).thenReturn(false);

        CustomerCheckPhoneResponse response = customerAuthService.checkPhone(phone("92181351"));

        assertFalse(response.isExists());
        assertTrue(response.isCanRegister());
    }

    @Test
    void checkPhone_cannotRegisterWhenPhoneTakenByClientOnly() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("92181351")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("92181351")).thenReturn(true);

        CustomerCheckPhoneResponse response = customerAuthService.checkPhone(phone("92181351"));

        assertFalse(response.isExists());
        assertFalse(response.isCanRegister());
    }

    @Test
    void checkPhone_returnsFalseWhenUserExistsWithoutClient() {
        User user = user("92181351", false);

        when(userRepository.findByUserAccount_usernameIgnoreCase("92181351")).thenReturn(Optional.of(user));
        when(contextService.findClientIdOptional("92181351")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("92181351")).thenReturn(false);

        CustomerCheckPhoneResponse response = customerAuthService.checkPhone(phone("92181351"));

        assertFalse(response.isExists());
        assertTrue(response.isCanRegister());
    }

    @Test
    void checkPhone_returnsTrueWhenUserAndClientExist() {
        User user = user("90123456", true);
        Client client = client(42L, ClientActivationStatus.ACTIVE);

        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.findClientIdOptional("90123456")).thenReturn(Optional.of(42L));
        when(clientRepository.findById(42L)).thenReturn(Optional.of(client));

        CustomerCheckPhoneResponse response = customerAuthService.checkPhone(phone("90123456"));

        assertTrue(response.isExists());
        assertTrue(response.isPinConfigured());
        assertFalse(response.isCanRegister());
        assertEquals("ACTIVE", response.getActivationStatus());
        assertTrue(response.getMaskedName().startsWith("J"));
    }

    @Test
    void checkPhone_rejectsNonTogoleseNumber() {
        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> customerAuthService.checkPhone(phone("94123456")));

        assertEquals(PhoneNormalizer.INVALID_TOGO_PHONE_MESSAGE, ex.getMessage());
        verifyNoInteractions(userRepository, clientRepository, activityLogService);
    }

    @Test
    void sendOtp_rejectsNonTogoleseNumberWithoutCallingHub() {
        assertThrows(CustomValidationException.class, () -> customerAuthService.sendOtp(phone("80123456")));

        verifyNoInteractions(customerOtpService, userRepository);
    }

    @Test
    void verifyOtp_rejectsNonTogoleseNumber() {
        CustomerOtpVerifyRequest request = new CustomerOtpVerifyRequest();
        request.setPhone("9012345");
        request.setCode("123456");

        assertThrows(CustomValidationException.class, () -> customerAuthService.verifyOtp(request));
        verifyNoInteractions(customerOtpService);
    }

    @Test
    void login_rejectsNonTogoleseNumber() {
        CustomerLoginRequest request = new CustomerLoginRequest();
        request.setPhone("22123456");
        request.setPin("1234");

        assertThrows(CustomValidationException.class, () -> customerAuthService.login(request));
        verifyNoInteractions(userRepository, authenticationManager);
    }

    @Test
    void setupPin_rejectsNonTogoleseNumber() {
        CustomerSetupPinRequest request = new CustomerSetupPinRequest();
        request.setPhone("95123456");
        request.setOtpProofToken("proof");
        request.setPin("1234");

        assertThrows(CustomValidationException.class, () -> customerAuthService.setupPin(request));
        verifyNoInteractions(customerOtpService, userRepository);
    }

    @Test
    void checkPhone_defaultsActivationWhenClientStatusNull() {
        User user = user("90123456", true);
        Client client = client(42L, null);

        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.findClientIdOptional("90123456")).thenReturn(Optional.of(42L));
        when(clientRepository.findById(42L)).thenReturn(Optional.of(client));

        CustomerCheckPhoneResponse response = customerAuthService.checkPhone(phone("90123456"));

        assertEquals("ACTIVE", response.getActivationStatus());
    }

    @Test
    void sendOtp_allowsRegistrationWhenUnknown() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        UUID sessionId = UUID.fromString("11111111-1111-1111-1111-111111111111");
        when(customerOtpService.sendOtp("90123456"))
                .thenReturn(new OtpSendResponse(sessionId, Instant.parse("2030-01-01T00:00:00Z"),
                        null, "SMS", null, null, "Y4GP"));

        CustomerOtpSendResponse response = customerAuthService.sendOtp(phone("90123456"));

        assertEquals(sessionId, response.getSessionId());
        assertEquals("SMS", response.getChannel());
        assertEquals("Y4GP", response.getReference());
    }

    @Test
    void sendOtp_allowsFirstActivationWhenPinNotConfigured() {
        User user = user("90123456", false);
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.findClientIdOptional("90123456")).thenReturn(Optional.of(7L));
        UUID sessionId = UUID.fromString("22222222-2222-2222-2222-222222222222");
        when(customerOtpService.sendOtp("90123456"))
                .thenReturn(new OtpSendResponse(sessionId, Instant.parse("2030-01-01T00:00:00Z"),
                        null, null, null, null, null));

        CustomerOtpSendResponse response = customerAuthService.sendOtp(phone("90123456"));

        assertEquals(sessionId, response.getSessionId());
        assertEquals("SMS", response.getChannel());
    }

    @Test
    void sendOtp_rejectsWhenPinAlreadyConfigured() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.of(user("90123456", true)));

        assertThrows(CustomValidationException.class, () -> customerAuthService.sendOtp(phone("90123456")));
    }

    @Test
    void sendOtp_rejectsUserWithoutClient() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.of(user("90123456", false)));
        when(contextService.findClientIdOptional("90123456")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> customerAuthService.sendOtp(phone("90123456")));
    }

    @Test
    void sendOtp_rejectsPhoneTakenByClientWithoutUser() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(true);

        assertThrows(CustomValidationException.class, () -> customerAuthService.sendOtp(phone("90123456")));
    }

    @Test
    void verifyOtp_returnsProofForRegistration() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(false);
        when(customerOtpService.verifyOtp("90123456", "123456")).thenReturn("proof-token");

        CustomerOtpVerifyRequest request = new CustomerOtpVerifyRequest();
        request.setPhone("90123456");
        request.setCode("123456");
        CustomerOtpVerifyResponse response = customerAuthService.verifyOtp(request);

        assertTrue(response.isVerified());
        assertEquals("proof-token", response.getOtpProofToken());
    }

    @Test
    void verifyOtp_rejectsWhenPinConfigured() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.of(user("90123456", true)));

        CustomerOtpVerifyRequest request = new CustomerOtpVerifyRequest();
        request.setPhone("90123456");
        request.setCode("123456");

        assertThrows(CustomValidationException.class, () -> customerAuthService.verifyOtp(request));
    }

    @Test
    void verifyOtp_rejectsPhoneTakenByClientWithoutUser() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());
        when(clientRepository.existsByPhone("90123456")).thenReturn(true);

        CustomerOtpVerifyRequest request = new CustomerOtpVerifyRequest();
        request.setPhone("90123456");
        request.setCode("123456");

        assertThrows(CustomValidationException.class, () -> customerAuthService.verifyOtp(request));
    }

    @Test
    void login_returnsTokenForActiveClient() {
        User user = user("90123456", true);
        Client client = client(42L, ClientActivationStatus.ACTIVE);
        Authentication auth = mock(Authentication.class);

        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.requireClient("90123456")).thenReturn(client);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(securityAuthFacade.issueCustomerTokens(auth))
                .thenReturn(new IssuedTokenPair("jwt", "refresh-tok", Instant.now().plusSeconds(3600), AuthSource.LEGACY_JWT));

        CustomerLoginRequest request = new CustomerLoginRequest();
        request.setPhone("90123456");
        request.setPin("1234");
        CustomerLoginResponse response = customerAuthService.login(request);

        assertEquals("jwt", response.getToken());
        assertEquals("42", response.getClientId());
        assertEquals("ACTIVE", response.getActivationStatus());
    }

    @Test
    void login_rejectsWhenPinNotConfigured() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.of(user("90123456", false)));

        CustomerLoginRequest request = new CustomerLoginRequest();
        request.setPhone("90123456");
        request.setPin("1234");

        assertThrows(CustomValidationException.class, () -> customerAuthService.login(request));
    }

    @Test
    void login_rejectsRejectedClient() {
        User user = user("90123456", true);
        Client client = client(42L, ClientActivationStatus.REJECTED);
        client.setActivationRejectionReason("Dossier incomplet");

        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.requireClient("90123456")).thenReturn(client);

        CustomerLoginRequest request = new CustomerLoginRequest();
        request.setPhone("90123456");
        request.setPin("1234");

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> customerAuthService.login(request));
        assertTrue(ex.getMessage().contains("Dossier incomplet"));
    }

    @Test
    void login_mapsBadCredentials() {
        User user = user("90123456", true);
        Client client = client(42L, ClientActivationStatus.PENDING);

        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.requireClient("90123456")).thenReturn(client);
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        CustomerLoginRequest request = new CustomerLoginRequest();
        request.setPhone("90123456");
        request.setPin("9999");

        assertThrows(CustomValidationException.class, () -> customerAuthService.login(request));
    }

    @Test
    void setupPin_configuresPinAndReturnsToken() {
        User user = user("90123456", false);
        Client client = client(42L, ClientActivationStatus.PENDING);
        Authentication auth = mock(Authentication.class);

        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("1234")).thenReturn("encoded");
        when(userRepository.save(user)).thenReturn(user);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(contextService.requireClient("90123456")).thenReturn(client);
        when(securityAuthFacade.issueCustomerTokens(auth))
                .thenReturn(new IssuedTokenPair("jwt", "refresh-tok", Instant.now().plusSeconds(3600), AuthSource.LEGACY_JWT));

        CustomerSetupPinRequest request = new CustomerSetupPinRequest();
        request.setPhone("90123456");
        request.setOtpProofToken("proof");
        request.setPin("1234");
        CustomerLoginResponse response = customerAuthService.setupPin(request);

        assertEquals("jwt", response.getToken());
        assertTrue(user.getUserAccount().getPinConfigured());
        verify(passwordEncoder).encode("1234");
    }

    @Test
    void setupPin_rejectsWhenAlreadyConfigured() {
        doNothing().when(customerOtpService).assertProofToken("90123456", "proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.of(user("90123456", true)));

        CustomerSetupPinRequest request = new CustomerSetupPinRequest();
        request.setPhone("90123456");
        request.setOtpProofToken("proof");
        request.setPin("1234");

        assertThrows(CustomValidationException.class, () -> customerAuthService.setupPin(request));
    }

    @Test
    void sendForgotPinOtp_allowsWhenPinConfigured() {
        User user = user("90123456", true);
        Client client = client(42L, ClientActivationStatus.ACTIVE);
        UUID sessionId = UUID.fromString("33333333-3333-3333-3333-333333333333");

        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.requireClient("90123456")).thenReturn(client);
        when(customerOtpService.sendOtp("90123456"))
                .thenReturn(new OtpSendResponse(sessionId, Instant.parse("2030-01-01T00:00:00Z"),
                        null, "SMS", null, null, "R3ST"));

        CustomerOtpSendResponse response = customerAuthService.sendForgotPinOtp(phone("90123456"));

        assertEquals(sessionId, response.getSessionId());
        assertEquals("R3ST", response.getReference());
    }

    @Test
    void sendForgotPinOtp_rejectsWhenPinNotConfigured() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456"))
                .thenReturn(Optional.of(user("90123456", false)));

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> customerAuthService.sendForgotPinOtp(phone("90123456")));

        assertEquals("Configurez d'abord votre code PIN.", ex.getMessage());
        verifyNoInteractions(customerOtpService);
    }

    @Test
    void sendForgotPinOtp_rejectsUnknownAccount() {
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> customerAuthService.sendForgotPinOtp(phone("90123456")));
        verifyNoInteractions(customerOtpService);
    }

    @Test
    void sendForgotPinOtp_rejectsRejectedClient() {
        User user = user("90123456", true);
        Client client = client(42L, ClientActivationStatus.REJECTED);
        client.setActivationRejectionReason("Dossier incomplet");

        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.requireClient("90123456")).thenReturn(client);

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> customerAuthService.sendForgotPinOtp(phone("90123456")));

        assertTrue(ex.getMessage().contains("Dossier incomplet"));
        verifyNoInteractions(customerOtpService);
    }

    @Test
    void verifyForgotPinOtp_returnsResetProof() {
        User user = user("90123456", true);
        Client client = client(42L, ClientActivationStatus.ACTIVE);
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(contextService.requireClient("90123456")).thenReturn(client);
        when(customerOtpService.verifyResetOtp("90123456", "123456")).thenReturn("reset-proof");

        CustomerOtpVerifyRequest request = new CustomerOtpVerifyRequest();
        request.setPhone("90123456");
        request.setCode("123456");
        CustomerOtpVerifyResponse response = customerAuthService.verifyForgotPinOtp(request);

        assertTrue(response.isVerified());
        assertEquals("reset-proof", response.getOtpProofToken());
        verify(customerOtpService, never()).verifyOtp("90123456", "123456");
    }

    @Test
    void resetPin_replacesPinAndReturnsToken() {
        User user = user("90123456", true);
        user.getUserAccount().setPassword("old-hash");
        Client client = client(42L, ClientActivationStatus.ACTIVE);
        Authentication auth = mock(Authentication.class);

        doNothing().when(customerOtpService).assertResetProofToken("90123456", "reset-proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("5678", "old-hash")).thenReturn(false);
        when(passwordEncoder.encode("5678")).thenReturn("new-hash");
        when(userRepository.save(user)).thenReturn(user);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(contextService.requireClient("90123456")).thenReturn(client);
        when(securityAuthFacade.issueCustomerTokens(auth))
                .thenReturn(new IssuedTokenPair("jwt", "refresh-tok", Instant.now().plusSeconds(3600), AuthSource.LEGACY_JWT));

        CustomerSetupPinRequest request = new CustomerSetupPinRequest();
        request.setPhone("90123456");
        request.setOtpProofToken("reset-proof");
        request.setPin("5678");
        CustomerLoginResponse response = customerAuthService.resetPin(request);

        assertEquals("jwt", response.getToken());
        assertEquals("new-hash", user.getUserAccount().getPassword());
        assertTrue(user.getUserAccount().getPinConfigured());
        verify(activityLogService).recordServerEvent(
                eq("AUTH"), eq("PIN_RESET"), eq("90123456"), eq(42L), eq("PIN réinitialisé"), eq(null));
    }

    @Test
    void resetPin_rejectsSamePin() {
        User user = user("90123456", true);
        user.getUserAccount().setPassword("old-hash");

        doNothing().when(customerOtpService).assertResetProofToken("90123456", "reset-proof");
        when(userRepository.findByUserAccount_usernameIgnoreCase("90123456")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("1234", "old-hash")).thenReturn(true);

        CustomerSetupPinRequest request = new CustomerSetupPinRequest();
        request.setPhone("90123456");
        request.setOtpProofToken("reset-proof");
        request.setPin("1234");

        CustomValidationException ex = assertThrows(CustomValidationException.class,
                () -> customerAuthService.resetPin(request));
        assertEquals("Choisissez un code PIN différent.", ex.getMessage());
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPin_rejectsActivationProof() {
        doThrow(new CustomValidationException("Preuve OTP invalide."))
                .when(customerOtpService).assertResetProofToken("90123456", "activation-proof");

        CustomerSetupPinRequest request = new CustomerSetupPinRequest();
        request.setPhone("90123456");
        request.setOtpProofToken("activation-proof");
        request.setPin("5678");

        assertThrows(CustomValidationException.class, () -> customerAuthService.resetPin(request));
        verify(userRepository, never()).save(any());
    }

    @Test
    void register_delegatesToRegistrationService() {
        CustomerRegisterRequest request = new CustomerRegisterRequest();
        CustomerLoginResponse expected = CustomerLoginResponse.builder().token("t").build();
        when(customerRegistrationService.register(request)).thenReturn(expected);

        assertEquals(expected, customerAuthService.register(request));
        verify(customerRegistrationService).register(eq(request));
    }

    private static CustomerPhoneRequest phone(String value) {
        CustomerPhoneRequest request = new CustomerPhoneRequest();
        request.setPhone(value);
        return request;
    }

    private static User user(String username, boolean pinConfigured) {
        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setPinConfigured(pinConfigured);
        return new User("Jean", "Kouassi", "M", "j@example.com", username, account);
    }

    private static Client client(Long id, ClientActivationStatus status) {
        Client client = new Client();
        client.setId(id);
        client.setFirstname("Jean");
        client.setLastname("Kouassi");
        client.setPhone(String.valueOf(id));
        client.setActivationStatus(status);
        return client;
    }
}
