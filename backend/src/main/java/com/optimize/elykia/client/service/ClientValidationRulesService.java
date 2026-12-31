package com.optimize.elykia.client.service;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.repository.UserAccountRepository;
import com.optimize.elykia.client.api.ClientFieldReferencePort;
import com.optimize.elykia.client.dto.ClientRenewRequestDto;
import com.optimize.elykia.client.dto.ClientValidationRulesDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.entity.ClientIdCardType;
import com.optimize.elykia.client.entity.ClientValidationConfig;
import com.optimize.elykia.client.repository.ClientIdCardTypeRepository;
import com.optimize.elykia.client.repository.ClientValidationConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

/**
 * Source unique des règles « bonnes informations » (RG-01, RG-03, RG-04).
 * Appliquée côté serveur à la création et au renouvellement, et exposée au Web, Mobile et Espace client.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClientValidationRulesService {

    private static final String MISSING_POSITION = "La position GPS est obligatoire.";

    private static final Pattern NAME_PATTERN = Pattern.compile("^[\\p{L}][\\p{L}\\s'\\-]{1,}$");
    private static final Pattern EIGHT_DIGITS = Pattern.compile("^[0-9]{8}$");

    private final ClientValidationConfigRepository configRepository;
    private final ClientIdCardTypeRepository idCardTypeRepository;

    private Clock clock = Clock.systemUTC();
    private ClientFieldReferencePort fieldReferencePort;
    private UserAccountRepository userAccountRepository;

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Autowired(required = false)
    public void setFieldReferencePort(ClientFieldReferencePort fieldReferencePort) {
        this.fieldReferencePort = fieldReferencePort;
    }

    @Autowired(required = false)
    public void setUserAccountRepository(UserAccountRepository userAccountRepository) {
        this.userAccountRepository = userAccountRepository;
    }

    public ClientValidationConfig getOrDefaultConfig() {
        return configRepository.findById(ClientValidationConfig.SINGLETON_ID)
                .orElseGet(ClientValidationConfig::new);
    }

    public List<ClientIdCardType> getActiveIdCardTypes() {
        List<ClientIdCardType> stored = idCardTypeRepository.findAllByOrderByIdAsc();
        if (stored == null || stored.isEmpty()) {
            return defaultCardTypes();
        }
        return stored.stream().filter(ClientIdCardType::isActive).toList();
    }

    public ClientValidationRulesDto getRulesDto() {
        ClientValidationConfig cfg = getOrDefaultConfig();
        List<ClientIdCardType> types = idCardTypeRepository.findAllByOrderByIdAsc();
        if (types.isEmpty()) {
            types = defaultCardTypes();
        }
        return new ClientValidationRulesDto(
                cfg.getMinAge(),
                cfg.isContactPersonRequired(),
                cfg.isIdCardPhotoRequired(),
                cfg.isStrictValidationEnabled(),
                cfg.getActiveCycleYear(),
                cfg.allowedPhonePrefixList(),
                cfg.forbiddenGenericPhoneList(),
                cfg.forbiddenGenericCardIdList(),
                types.stream().map(t -> new ClientValidationRulesDto.IdCardTypeDto(
                        t.getId(), t.getCode(), t.getLabel(), t.getRegexPattern(),
                        t.getMinLength(), t.getMaxLength(), t.isActive())).toList(),
                cfg.getUpdatedAt(),
                cfg.getUpdatedBy());
    }

    @Transactional
    public ClientValidationRulesDto updateRules(ClientValidationRulesDto dto) {
        if (dto == null) {
            throw new CustomValidationException("Configuration de validation obligatoire.");
        }
        if (dto.minAge() < 12 || dto.minAge() > 100) {
            throw new CustomValidationException("L'âge minimum doit être compris entre 12 et 100 ans.");
        }
        if (dto.activeCycleYear() < 2024 || dto.activeCycleYear() > 2100) {
            throw new CustomValidationException("L'année du cycle actif est invalide.");
        }
        if (dto.allowedPhonePrefixes() == null || dto.allowedPhonePrefixes().isEmpty()) {
            throw new CustomValidationException("Indiquez au moins un préfixe téléphonique autorisé.");
        }
        for (String prefix : dto.allowedPhonePrefixes()) {
            if (prefix == null || !prefix.trim().matches("^[0-9]{2,3}$")) {
                throw new CustomValidationException("Préfixe téléphonique invalide : " + prefix);
            }
        }

        ClientValidationConfig cfg = configRepository.findById(ClientValidationConfig.SINGLETON_ID)
                .orElseGet(ClientValidationConfig::new);
        cfg.setId(ClientValidationConfig.SINGLETON_ID);
        cfg.setMinAge(dto.minAge());
        cfg.setContactPersonRequired(dto.contactPersonRequired());
        cfg.setIdCardPhotoRequired(dto.idCardPhotoRequired());
        cfg.setStrictValidationEnabled(dto.strictValidationEnabled());
        cfg.setActiveCycleYear(dto.activeCycleYear());
        cfg.setAllowedPhonePrefixes(ClientValidationConfig.joinCsv(dto.allowedPhonePrefixes()));
        if (dto.forbiddenGenericPhones() != null) {
            cfg.setForbiddenGenericPhones(ClientValidationConfig.joinCsv(dto.forbiddenGenericPhones()));
        }
        if (dto.forbiddenGenericCardIds() != null) {
            cfg.setForbiddenGenericCardIds(ClientValidationConfig.joinCsv(dto.forbiddenGenericCardIds()));
        }
        cfg.setUpdatedAt(LocalDateTime.now(clock));
        cfg.setUpdatedBy(resolveCurrentActor());
        configRepository.save(cfg);

        if (dto.idCardTypes() != null && !dto.idCardTypes().isEmpty()) {
            for (ClientValidationRulesDto.IdCardTypeDto tDto : dto.idCardTypes()) {
                if (!StringUtils.hasText(tDto.code()) || !StringUtils.hasText(tDto.label())) {
                    throw new CustomValidationException("Chaque type de pièce doit avoir un code et un libellé.");
                }
                String pattern = StringUtils.hasText(tDto.regexPattern())
                        ? tDto.regexPattern().trim()
                        : "^[A-Za-z0-9\\-\\/ ]{6,26}$";
                try {
                    Pattern.compile(pattern);
                } catch (PatternSyntaxException ex) {
                    throw new CustomValidationException("Expression régulière invalide pour le type " + tDto.code());
                }
                int minLen = Math.max(1, tDto.minLength());
                int maxLen = Math.max(minLen, tDto.maxLength());

                ClientIdCardType entity = (tDto.id() != null
                        ? idCardTypeRepository.findById(tDto.id())
                        : idCardTypeRepository.findByCodeIgnoreCase(tDto.code().trim()))
                        .orElseGet(ClientIdCardType::new);
                entity.setCode(tDto.code().trim().toUpperCase(Locale.ROOT));
                entity.setLabel(tDto.label().trim());
                entity.setRegexPattern(pattern);
                entity.setMinLength(minLen);
                entity.setMaxLength(maxLen);
                entity.setActive(tDto.active());
                idCardTypeRepository.save(entity);
            }
        }

        return getRulesDto();
    }

    /**
     * Valide un renouvellement complet (Module 1, RG-01..RG-04, CH-01).
     */
    public void validateForRenewal(ClientRenewRequestDto dto, Client existingClient, boolean hasExistingCardPhoto) {
        ClientValidationConfig cfg = getOrDefaultConfig();
        List<String> errors = new ArrayList<>();

        validateCoreIdentityAndContact(
                dto.firstname(),
                dto.lastname(),
                dto.dateOfBirth(),
                dto.phone(),
                dto.cardType(),
                dto.cardID(),
                dto.address(),
                dto.quarter(),
                dto.occupation(),
                dto.contactPersonName(),
                dto.contactPersonPhone(),
                cfg,
                errors);

        if (!dto.phoneVerifiedWithClient()) {
            errors.add("Confirmez que le numéro de téléphone a été vérifié avec le client.");
        }
        validatePlaceAndCommercials(
                dto.latitude(), dto.longitude(), dto.quarter(),
                existingClient != null && existingClient.isCustomQuarter(),
                existingClient != null ? existingClient.getAgencyId() : null,
                dto.collector(), dto.tontineCollector(), errors);

        if (cfg.isIdCardPhotoRequired()) {
            boolean hasUploadedCard = StringUtils.hasText(dto.cardPhoto());
            boolean hasExistingUrl = existingClient != null && StringUtils.hasText(existingClient.getCardPhotoUrl());
            if (!hasUploadedCard && !hasExistingUrl && !hasExistingCardPhoto) {
                errors.add("La photo de la pièce d'identité est obligatoire.");
            }
        }

        if (!errors.isEmpty()) {
            throw new CustomValidationException(String.join(" ", errors));
        }
    }

    /**
     * Valide les critères communs sur une création de client lorsque la validation stricte est active (RG-01, RG-04).
     */
    public void validateForCreation(Client client, boolean hasCardPhotoBytes, boolean currentCaptureRules) {
        ClientValidationConfig cfg = getOrDefaultConfig();
        List<String> errors = new ArrayList<>();
        validateCoreIdentityAndContact(
                client.getFirstname(),
                client.getLastname(),
                client.getDateOfBirth(),
                client.getPhone(),
                client.getCardType(),
                client.getCardID(),
                client.getAddress(),
                client.getQuarter(),
                client.getOccupation(),
                client.getContactPersonName(),
                client.getContactPersonPhone(),
                cfg,
                errors);
        // La version précédente du mobile ne relevait ni la position ni la confirmation du téléphone :
        // ses fiches en attente sont reçues sans ces deux points, à compléter ensuite.
        List<String> placeErrors = new ArrayList<>();
        validatePlaceAndCommercials(
                client.getLatitude(), client.getLongitude(), client.getQuarter(), client.isCustomQuarter(),
                client.getAgencyId(), client.getCollector(), client.getTontineCollector(), placeErrors);
        if (!currentCaptureRules) {
            placeErrors.remove(MISSING_POSITION);
        }
        errors.addAll(placeErrors);

        if (currentCaptureRules && !client.isPhoneVerifiedWithClient()) {
            errors.add("Confirmez que le numéro de téléphone a été vérifié avec le client.");
        }
        if (cfg.isIdCardPhotoRequired()
                && !hasCardPhotoBytes && !StringUtils.hasText(client.getCardPhotoUrl())) {
            errors.add("La photo de la pièce d'identité est obligatoire.");
        }

        if (!errors.isEmpty()) {
            throw new CustomValidationException(String.join(" ", errors));
        }
    }

    /**
     * Activation d'une inscription en ligne : mêmes critères d'identité, de téléphone, de pièce et de lieu
     * que la création (RG-01). La confirmation SMS du numéro remplace la case « vérifié avec le client ».
     */
    public void validateForRegistrationActivation(Client client) {
        ClientValidationConfig cfg = getOrDefaultConfig();
        List<String> errors = new ArrayList<>();
        validateCoreIdentityAndContact(
                client.getFirstname(),
                client.getLastname(),
                client.getDateOfBirth(),
                client.getPhone(),
                client.getCardType(),
                client.getCardID(),
                client.getAddress(),
                client.getQuarter(),
                client.getOccupation(),
                client.getContactPersonName(),
                client.getContactPersonPhone(),
                cfg,
                errors);
        validatePlaceAndCommercials(
                client.getLatitude(), client.getLongitude(), client.getQuarter(), false,
                client.getAgencyId(), client.getCollector(), client.getTontineCollector(), errors);
        if (cfg.isIdCardPhotoRequired() && !StringUtils.hasText(client.getCardPhotoUrl())) {
            errors.add("La photo de la pièce d'identité est obligatoire.");
        }
        if (!errors.isEmpty()) {
            throw new CustomValidationException(String.join(" ", errors));
        }
    }

    /**
     * Inscription espace client : âge, préfixes et numéros génériques du paramétrage (RG-01, RG-04).
     * La pièce d'identité, le GPS et les commerciaux restent facultatifs à cette étape.
     */
    public void validateForCustomerSpaceRegistration(
            String firstname,
            String lastname,
            LocalDate dateOfBirth,
            String phone,
            String cardType,
            String cardId,
            String address,
            String quarter,
            String occupation) {
        ClientValidationConfig cfg = getOrDefaultConfig();
        List<String> errors = new ArrayList<>();
        validateName(firstname, "Le prénom", errors);
        validateName(lastname, "Le nom", errors);
        validateDateOfBirth(dateOfBirth, cfg.getMinAge(), errors);
        validatePhone(phone, cfg, errors);
        if (StringUtils.hasText(cardType) || StringUtils.hasText(cardId)) {
            validateCard(cardType, cardId, cfg, errors);
        }
        if (!StringUtils.hasText(address)) {
            errors.add("L'adresse est obligatoire.");
        }
        if (!StringUtils.hasText(quarter)) {
            errors.add("Le quartier est obligatoire.");
        }
        if (!StringUtils.hasText(occupation)) {
            errors.add("La profession est obligatoire.");
        }
        if (!errors.isEmpty()) {
            throw new CustomValidationException(String.join(" ", errors));
        }
    }

    /**
     * Valide un téléphone seul (ex. mise à jour contact par le chef de recouvrement).
     */
    public void validatePhoneOnly(String rawPhone) {
        ClientValidationConfig cfg = getOrDefaultConfig();
        List<String> errors = new ArrayList<>();
        validatePhone(rawPhone, cfg, errors);
        if (!errors.isEmpty()) {
            throw new CustomValidationException(String.join(" ", errors));
        }
    }

    private void validateCoreIdentityAndContact(
            String firstname,
            String lastname,
            LocalDate dateOfBirth,
            String rawPhone,
            String cardType,
            String cardId,
            String address,
            String quarter,
            String occupation,
            String contactPersonName,
            String contactPersonPhone,
            ClientValidationConfig cfg,
            List<String> errors) {

        validateName(firstname, "Le prénom", errors);
        validateName(lastname, "Le nom", errors);
        validateDateOfBirth(dateOfBirth, cfg.getMinAge(), errors);
        String normalizedPhone = validatePhone(rawPhone, cfg, errors);
        validateCard(cardType, cardId, cfg, errors);

        if (!StringUtils.hasText(address)) {
            errors.add("L'adresse est obligatoire.");
        }
        if (!StringUtils.hasText(quarter)) {
            errors.add("Le quartier est obligatoire.");
        }
        if (!StringUtils.hasText(occupation)) {
            errors.add("La profession est obligatoire.");
        }

        if (cfg.isContactPersonRequired()) {
            if (!StringUtils.hasText(contactPersonName)) {
                errors.add("Le nom de la personne à contacter est obligatoire.");
            }
            if (!StringUtils.hasText(contactPersonPhone)) {
                errors.add("Le téléphone de la personne à contacter est obligatoire.");
            }
        }
        if (StringUtils.hasText(contactPersonPhone)) {
            String normalizedContact = normalizePhone(contactPersonPhone);
            if (!EIGHT_DIGITS.matcher(normalizedContact).matches()) {
                errors.add("Le téléphone de la personne à contacter doit comporter exactement 8 chiffres.");
            } else if (normalizedPhone != null && normalizedPhone.equals(normalizedContact)) {
                errors.add("Le téléphone de la personne à contacter doit être différent de celui du client.");
            }
        }
    }

    private void validateName(String value, String label, List<String> errors) {
        if (!StringUtils.hasText(value)) {
            errors.add(label + " est obligatoire.");
            return;
        }
        String trimmed = value.trim();
        if (!NAME_PATTERN.matcher(trimmed).matches()) {
            errors.add(label + " doit contenir au moins 2 lettres et aucun chiffre.");
        }
    }

    private void validateDateOfBirth(LocalDate dob, int minAge, List<String> errors) {
        if (dob == null) {
            errors.add("La date de naissance est obligatoire.");
            return;
        }
        LocalDate today = LocalDate.now(clock);
        if (dob.isAfter(today)) {
            errors.add("La date de naissance ne peut pas être dans le futur.");
            return;
        }
        int age = Period.between(dob, today).getYears();
        if (age < minAge) {
            errors.add("Le client doit avoir au moins " + minAge + " ans.");
        }
    }

    private String validatePhone(String rawPhone, ClientValidationConfig cfg, List<String> errors) {
        if (!StringUtils.hasText(rawPhone)) {
            errors.add("Le numéro de téléphone est obligatoire.");
            return null;
        }
        String normalized = normalizePhone(rawPhone);
        if (!EIGHT_DIGITS.matcher(normalized).matches()) {
            errors.add("Le numéro de téléphone doit comporter exactement 8 chiffres.");
            return normalized;
        }
        List<String> prefixes = cfg.allowedPhonePrefixList();
        if (!prefixes.isEmpty() && prefixes.stream().noneMatch(normalized::startsWith)) {
            errors.add("Préfixe téléphonique non autorisé (" + normalized.substring(0, 2) + ").");
        }
        Set<String> forbidden = cfg.forbiddenGenericPhoneList().stream()
                .map(ClientValidationRulesService::normalizePhone)
                .collect(Collectors.toSet());
        if (forbidden.contains(normalized)) {
            errors.add("Ce numéro de téléphone générique est interdit : saisissez un vrai numéro client (RG-04).");
        }
        return normalized;
    }

    private void validateCard(String rawType, String rawCardId, ClientValidationConfig cfg, List<String> errors) {
        if (!StringUtils.hasText(rawType)) {
            errors.add("Le type de pièce d'identité est obligatoire.");
        }
        if (!StringUtils.hasText(rawCardId)) {
            errors.add("Le numéro de pièce d'identité est obligatoire.");
            return;
        }
        String cardId = rawCardId.trim();
        Set<String> forbiddenCards = cfg.forbiddenGenericCardIdList().stream()
                .map(String::trim)
                .collect(Collectors.toSet());
        if (forbiddenCards.contains(cardId)) {
            errors.add("Ce numéro de pièce générique est interdit : saisissez un vrai numéro de pièce (RG-04).");
            return;
        }

        List<ClientIdCardType> activeTypes = getActiveIdCardTypes();
        if (activeTypes.isEmpty()) {
            errors.add("Aucun type de pièce d'identité n'est actif.");
            return;
        }
        if (!StringUtils.hasText(rawType)) {
            return;
        }
        String trimmedType = rawType.trim();
        ClientIdCardType matched = activeTypes.stream()
                .filter(t -> t.getCode().equalsIgnoreCase(trimmedType)
                        || t.getLabel().equalsIgnoreCase(trimmedType))
                .findFirst()
                .orElse(null);
        if (matched == null) {
            errors.add("Type de pièce d'identité inconnu.");
            return;
        }
        if (cardId.length() < matched.getMinLength() || cardId.length() > matched.getMaxLength()) {
            errors.add("Le numéro de pièce (" + matched.getLabel() + ") doit contenir entre "
                    + matched.getMinLength() + " et " + matched.getMaxLength() + " caractères.");
        } else if (StringUtils.hasText(matched.getRegexPattern())
                && !Pattern.compile(matched.getRegexPattern()).matcher(cardId).matches()) {
            errors.add("Le numéro de pièce ne respecte pas le format attendu pour " + matched.getLabel() + ".");
        }
    }

    private void validatePlaceAndCommercials(
            Double latitude,
            Double longitude,
            String quarter,
            boolean customQuarter,
            Long agencyId,
            String collector,
            String tontineCollector,
            List<String> errors) {
        if (latitude == null || longitude == null
                || latitude < -90 || latitude > 90
                || longitude < -180 || longitude > 180) {
            errors.add(MISSING_POSITION);
        }
        if (fieldReferencePort != null && !customQuarter && StringUtils.hasText(quarter)
                && !fieldReferencePort.localityExists(quarter.trim())) {
            errors.add("Le quartier doit correspondre à une localité connue, ou être saisi comme quartier libre.");
        }
        if (userAccountRepository != null && agencyId != null) {
            rejectCommercialOutsideAgency(collector, agencyId, errors);
            rejectCommercialOutsideAgency(tontineCollector, agencyId, errors);
        }
    }

    private void rejectCommercialOutsideAgency(String username, Long agencyId, List<String> errors) {
        if (!StringUtils.hasText(username)) {
            return;
        }
        userAccountRepository.findByUsername(username.trim()).ifPresent(account -> {
            if (account.getCurrentAgencyId() != null && !agencyId.equals(account.getCurrentAgencyId())) {
                errors.add("Le commercial " + username.trim() + " n'appartient pas à l'agence du client.");
            }
        });
    }

    public static String cardLookupKey(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("[^A-Za-z0-9]", "").toUpperCase(java.util.Locale.ROOT);
    }

    public static String normalizePhone(String raw) {
        if (raw == null) {
            return "";
        }
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.startsWith("00228") && digits.length() == 13) {
            return digits.substring(5);
        }
        if (digits.startsWith("228") && digits.length() == 11) {
            return digits.substring(3);
        }
        return digits;
    }

    private static String resolveCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }

    private static List<ClientIdCardType> defaultCardTypes() {
        return List.of(
                buildCardType("CNI", "Carte Nationale d'Identité (CNI)", 6, 26),
                buildCardType("CARTE_ELECTEUR", "Carte d'électeur", 6, 26),
                buildCardType("PASSEPORT", "Passeport", 6, 20),
                buildCardType("PERMIS_CONDUIRE", "Permis de conduire", 6, 26),
                buildCardType("ATTESTATION_IDENTITE", "Attestation d'identité", 6, 26),
                buildCardType("CARTE_SEJOUR", "Carte de séjour", 6, 26)
        );
    }

    private static ClientIdCardType buildCardType(String code, String label, int min, int max) {
        ClientIdCardType t = new ClientIdCardType();
        t.setCode(code);
        t.setLabel(label);
        t.setMinLength(min);
        t.setMaxLength(max);
        t.setRegexPattern("^[A-Za-z0-9\\-\\/ ]{" + min + "," + max + "}$");
        t.setActive(true);
        return t;
    }
}
