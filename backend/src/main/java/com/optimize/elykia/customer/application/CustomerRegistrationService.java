package com.optimize.elykia.customer.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.Converter;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.repository.UserRepository;
import com.optimize.common.securities.security.facade.IssuedTokenPair;
import com.optimize.common.securities.security.facade.SecurityAuthFacade;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientRegistrationSource;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.client.service.ClientValidationRulesService;
import com.optimize.elykia.customer.web.dto.CustomerLoginResponse;
import com.optimize.elykia.customer.web.dto.CustomerRegisterRequest;
import com.optimize.elykia.organization.infrastructure.persistence.LocalityRepository;
import com.optimize.elykia.organization.domain.LocalityNames;
import com.optimize.elykia.shared.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CustomerRegistrationService {

    private final CustomerOtpService customerOtpService;
    private final ClientRepository clientRepository;
    private final ClientService clientService;
    private final CustomerUserProvisioningService provisioningService;
    private final UserRepository userRepository;
    private final AuthenticationManager authenticationManager;
    private final SecurityAuthFacade securityAuthFacade;
    private final LocalityRepository localityRepository;
    private final ClientValidationRulesService validationRulesService;

    @Value("${bezkoder.app.jwtExpirationMs:86400000}")
    private long jwtExpirationMs;

    private com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSecretaryVerificationGuard(
            com.optimize.elykia.client.service.ClientSecretaryVerificationGuard secretaryVerificationGuard) {
        this.secretaryVerificationGuard = secretaryVerificationGuard;
    }

    @Transactional
    public CustomerLoginResponse register(CustomerRegisterRequest request) {
        String username = PhoneNormalizer.requireTogoMobile(request.getPhone());
        customerOtpService.assertProofToken(username, request.getOtpProofToken());

        if (userRepository.findByUserAccount_usernameIgnoreCase(username).isPresent()
                || clientRepository.existsByPhone(username)) {
            throw new CustomValidationException("Ce numéro est déjà enregistré. Connectez-vous.");
        }
        String cardId = StringUtils.hasText(request.getCardID()) ? request.getCardID().trim() : null;
        if (cardId != null && clientRepository.existsByCardID(cardId)) {
            throw new CustomValidationException("Ce numéro de pièce d'identité est déjà utilisé.");
        }
        String quarter = LocalityNames.normalize(request.getQuarter());
        validationRulesService.validateForCustomerSpaceRegistration(
                request.getFirstname(),
                request.getLastname(),
                request.getDateOfBirth(),
                username,
                request.getCardType(),
                cardId,
                request.getAddress(),
                quarter,
                request.getOccupation());
        validateIdentity(request);
        boolean customQuarter = request.isCustomQuarter();
        if (customQuarter) {
            if (!StringUtils.hasText(quarter)
                    || quarter.length() > LocalityNames.MAX_LENGTH
                    || LocalityNames.isOtherLabel(quarter)) {
                throw new CustomValidationException("Précisez le nom de votre zone.");
            }
        } else if (!localityRepository.existsByName(quarter)) {
            throw new CustomValidationException("Veuillez choisir votre zone dans la liste.");
        }

        byte[] profilBytes = Converter.convertToByteImage(Objects.requireNonNull(request.getProfilPhoto()));
        if (profilBytes == null || profilBytes.length == 0) {
            throw new CustomValidationException("La photo de profil est obligatoire.");
        }

        Client client = new Client();
        client.setFirstname(request.getFirstname().trim());
        client.setLastname(request.getLastname().trim());
        client.setAddress(request.getAddress().trim());
        client.setQuarter(quarter);
        client.setCustomQuarter(customQuarter);
        client.setPhone(username);
        client.setDateOfBirth(request.getDateOfBirth());
        client.setOccupation(request.getOccupation().trim());
        if (StringUtils.hasText(request.getCardType())) {
            client.setCardType(request.getCardType().trim());
        }
        if (cardId != null) {
            client.setCardID(cardId);
        }
        applyRegistrationLocation(client, request);
        client.setClientType(ClientType.CLIENT);
        client.setActivationStatus(ClientActivationStatus.PENDING);
        client.setRegistrationSource(ClientRegistrationSource.CUSTOMER_SPACE);
        client.setSecretaryVerificationStatus(secretaryVerificationGuard != null
                ? secretaryVerificationGuard.initialStatusForNewClient()
                : com.optimize.elykia.client.enumeration.SecretaryVerificationStatus.NOT_REQUIRED);
        client.setCreditInProgress(false);
        client.setCreatedBy(username);
        client.setState(State.ENABLED);

        Client saved = clientRepository.saveAndFlush(client);
        clientService.uploadClientPhotos(saved.getId(), profilBytes, null);
        saved = clientRepository.findById(saved.getId()).orElse(saved);
        clientService.evictClientListCaches();

        provisioningService.provisionSelfRegistered(saved, request.getPin());

        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(username, request.getPin()));
        User user = userRepository.findByUserAccount_usernameIgnoreCase(username)
                .orElseThrow(() -> new CustomValidationException("Compte introuvable après inscription."));
        return buildLoginResponse(user, auth, saved);
    }

    private void validateIdentity(CustomerRegisterRequest request) {
        if (!StringUtils.hasText(request.getPin()) || request.getPin().length() < 4) {
            throw new CustomValidationException("Le code PIN doit contenir 4 à 6 chiffres.");
        }
    }

    private void applyRegistrationLocation(Client client, CustomerRegisterRequest request) {
        Double lat = request.getLatitude();
        Double lng = request.getLongitude();
        if (lat == null || lng == null) {
            return;
        }
        client.setLatitude(lat);
        client.setLongitude(lng);
        if (StringUtils.hasText(request.getMll())) {
            client.setMll(request.getMll().trim());
        } else {
            client.setMll("https://www.google.com/maps/search/?api=1&query=" + lat + "," + lng);
        }
    }

    private CustomerLoginResponse buildLoginResponse(User user, Authentication auth, Client client) {
        IssuedTokenPair issued = securityAuthFacade.issueCustomerTokens(auth);
        Instant expires = issued.expiresAt() != null
                ? issued.expiresAt()
                : Instant.now().plus(jwtExpirationMs, ChronoUnit.MILLIS);
        ClientActivationStatus status = client.getActivationStatus() != null
                ? client.getActivationStatus()
                : ClientActivationStatus.ACTIVE;
        return CustomerLoginResponse.builder()
                .token(issued.accessToken())
                .refreshToken(issued.refreshToken())
                .authMode(issued.source() != null ? issued.source().name() : null)
                .clientId(String.valueOf(client.getId()))
                .fullName(client.getFullName())
                .phone(user.getUsername())
                .expiresAt(expires.toString())
                .activationStatus(status.name())
                .build();
    }
}
