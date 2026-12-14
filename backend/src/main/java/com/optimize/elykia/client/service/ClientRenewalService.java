package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.Converter;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.client.config.EvictClientListCaches;
import com.optimize.elykia.client.dto.ClientLifecycleDtos;
import com.optimize.elykia.client.dto.ClientRenewRequestDto;
import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.entity.ClientValidationConfig;
import com.optimize.elykia.client.entity.PhotoStore;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.event.ClientPhoneUpdatedEvent;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.repository.PhotoStoreRepository;
import lombok.RequiredArgsConstructor;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Service de renouvellement des clients dormants / archivés (Modules 4 & 5, RG-06..RG-29)
 * et de recherche exacte dans l'agence (CH-06 A).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClientRenewalService {

    private final ClientRepository clientRepository;
    private final ClientService clientService;
    private final ClientValidationRulesService validationRulesService;
    private final ClientHistoryService historyService;
    private final PhotoStoreRepository photoStoreRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${optimize.client.s3-photo-migration.enabled:false}")
    private boolean s3PhotoMigrationEnabled;

    private Clock clock = Clock.systemUTC();
    private EntityManager entityManager;

    @Autowired(required = false)
    public void setEntityManager(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    /**
     * Renouvelle un client dormant ou archivé (ou re-valide une fiche) : applique 100 % des critères communs,
     * autorise la correction du nom même avec un crédit en cours (RG-23), historise les champs (RG-07)
     * et le changement d'état (RG-06), puis active le client immédiatement (RG-11).
     */
    @Transactional
    @EvictClientListCaches
    public ClientRespDto renew(Long clientId, ClientRenewRequestDto dto) {
        Client client = clientService.getById(clientId);
        if (client.isActivationPending() || client.isActivationRejected()) {
            throw new CustomValidationException(
                    "Une inscription espace client en attente ou refusée se traite depuis l'écran Inscriptions.");
        }

        boolean hasExistingCardBytes = hasStoredCardPhoto(clientId);
        validationRulesService.validateForRenewal(dto, client, hasExistingCardBytes);

        String normalizedPhone = ClientValidationRulesService.normalizePhone(dto.phone());
        String trimmedCardId = dto.cardID().trim();
        String cardKey = ClientValidationRulesService.cardLookupKey(trimmedCardId);
        lockIdentity(normalizedPhone, cardKey);

        findByNormalizedPhone(normalizedPhone, clientId).ifPresent(conflict -> {
            throw new CustomValidationException(
                    "Ce numéro de téléphone est déjà utilisé par un autre client ("
                            + conflict.getFirstname() + " " + conflict.getLastname()
                            + ") | Commercial associé : " + conflict.getCollector());
        });
        findByNormalizedCard(cardKey, clientId).ifPresent(conflict -> {
            throw new CustomValidationException(
                    "Ce numéro de pièce d'identité est déjà utilisé par un autre client ("
                            + conflict.getFirstname() + " " + conflict.getLastname() + ")");
        });

        String actor = resolveCurrentActor();
        boolean noCommercial = hasNoCommercial(client);
        if (client.getActivationStatus() != ClientActivationStatus.ARCHIVED
                && !noCommercial
                && isKnownUser(actor)
                && !isAssignedTo(client, actor)) {
            throw new CustomValidationException(
                    "Ce client est suivi par un autre commercial. Demandez une réaffectation à l'agence.");
        }
        ClientChangeSource source = dto.source() != null ? dto.source() : ClientChangeSource.WEB;
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime capturedAt = resolveCapturedAt(dto.capturedAt(), now);

        Map<String, String[]> diffs = new LinkedHashMap<>();
        recordDiff(diffs, "firstname", client.getFirstname(), dto.firstname().trim());
        recordDiff(diffs, "lastname", client.getLastname(), dto.lastname().trim());
        recordDiff(diffs, "phone", client.getPhone(), normalizedPhone);
        recordDiff(diffs, "address", client.getAddress(), dto.address().trim());
        recordDiff(diffs, "quarter", client.getQuarter(), dto.quarter().trim());
        recordDiff(diffs, "occupation", client.getOccupation(), dto.occupation().trim());
        recordDiff(diffs, "cardType", client.getCardType(), dto.cardType().trim());
        recordDiff(diffs, "cardID", client.getCardID(), trimmedCardId);
        recordDiff(diffs, "dateOfBirth",
                client.getDateOfBirth() != null ? client.getDateOfBirth().toString() : null,
                dto.dateOfBirth().toString());
        recordDiff(diffs, "contactPersonName", client.getContactPersonName(), trimOrNull(dto.contactPersonName()));
        recordDiff(diffs, "contactPersonPhone", client.getContactPersonPhone(),
                StringUtils.hasText(dto.contactPersonPhone())
                        ? ClientValidationRulesService.normalizePhone(dto.contactPersonPhone())
                        : null);
        recordDiff(diffs, "contactPersonAddress", client.getContactPersonAddress(), trimOrNull(dto.contactPersonAddress()));

        String oldPhone = client.getPhone();
        ClientActivationStatus previousStatus = client.getActivationStatus();

        // Appliquer les champs validés (nom modifiable même si crédit en cours : RG-23)
        client.setFirstname(dto.firstname().trim());
        client.setLastname(dto.lastname().trim());
        client.setAddress(dto.address().trim());
        client.setPhone(normalizedPhone);
        client.setCardID(trimmedCardId);
        client.setCardType(dto.cardType().trim());
        client.setDateOfBirth(dto.dateOfBirth());
        client.setQuarter(dto.quarter().trim());
        client.setOccupation(dto.occupation().trim());
        client.setContactPersonName(trimOrNull(dto.contactPersonName()));
        client.setContactPersonPhone(StringUtils.hasText(dto.contactPersonPhone())
                ? ClientValidationRulesService.normalizePhone(dto.contactPersonPhone())
                : null);
        client.setContactPersonAddress(trimOrNull(dto.contactPersonAddress()));
        if (dto.latitude() != null) {
            client.setLatitude(dto.latitude());
        }
        if (dto.longitude() != null) {
            client.setLongitude(dto.longitude());
        }
        if (StringUtils.hasText(dto.mll())) {
            client.setMll(dto.mll().trim());
        } else if (client.getLatitude() != null && client.getLongitude() != null) {
            client.setMll("https://www.google.com/maps/search/?api=1&query="
                    + client.getLatitude() + "," + client.getLongitude());
        }
        if (StringUtils.hasText(dto.collector()) && !StringUtils.hasText(client.getCollector())) {
            client.setCollector(dto.collector().trim());
        }
        if (StringUtils.hasText(dto.tontineCollector()) && !StringUtils.hasText(client.getTontineCollector())) {
            client.setTontineCollector(dto.tontineCollector().trim());
        }

        if ((previousStatus == ClientActivationStatus.ARCHIVED || noCommercial) && isKnownUser(actor)) {
            client.setCollector(actor);
        }

        ClientValidationConfig cfg = validationRulesService.getOrDefaultConfig();
        client.setPhoneVerifiedWithClient(true);
        client.setActivationStatus(ClientActivationStatus.ACTIVE);
        client.setLastRenewedAt(now);
        client.setLastRenewedBy(actor);
        client.setActiveCycleYear(cfg.getActiveCycleYear());
        if (client.getCapturedAt() == null) {
            client.setCapturedAt(capturedAt);
        }

        Client saved = clientRepository.saveAndFlush(client);

        // Photos optionnelles (dépôt fichier / webcam / mobile — RG-29)
        persistRenewalPhotos(saved.getId(), dto.profilPhoto(), dto.cardPhoto());

        // Traçabilité RG-06 & RG-07
        String batchId = UUID.randomUUID().toString();
        historyService.recordFieldChanges(saved.getId(), batchId, diffs, capturedAt, actor, source);
        historyService.recordStatusChange(
                saved.getId(),
                previousStatus,
                ClientActivationStatus.ACTIVE,
                actor,
                source,
                "Renouvellement client " + cfg.getActiveCycleYear(),
                capturedAt);

        if (eventPublisher != null && oldPhone != null && !Objects.equals(oldPhone, saved.getPhone())) {
            eventPublisher.publishEvent(new ClientPhoneUpdatedEvent(this, saved.getId(), oldPhone, saved.getPhone()));
        }

        return ClientRespDto.fromClient(clientService.getById(saved.getId()));
    }

    /**
     * Recherche exacte dans l'agence par téléphone ou numéro de pièce (CH-06 A, PU-03).
     * Empêche toute consultation du portefeuille d'un autre commercial.
     */
    public ClientLifecycleDtos.AgencyLookupResponse lookupInAgency(String phone, String cardId) {
        boolean hasPhone = StringUtils.hasText(phone);
        boolean hasCard = StringUtils.hasText(cardId);
        if (!hasPhone && !hasCard) {
            throw new CustomValidationException("Indiquez un numéro de téléphone ou un numéro de pièce exact.");
        }

        Optional<Client> found = Optional.empty();
        if (hasPhone) {
            found = findByNormalizedPhone(ClientValidationRulesService.normalizePhone(phone), 0L);
        }
        if (found.isEmpty() && hasCard) {
            found = findByNormalizedCard(ClientValidationRulesService.cardLookupKey(cardId), 0L);
        }

        if (found.isEmpty() || State.DELETED.equals(found.get().getState())) {
            return new ClientLifecycleDtos.AgencyLookupResponse(
                    "NOT_FOUND",
                    "Aucun client trouvé avec ce numéro exact dans l'agence.",
                    null,
                    null);
        }

        Client client = found.get();
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        if (currentAgency != null && (client.getAgencyId() == null || !currentAgency.equals(client.getAgencyId()))) {
            return new ClientLifecycleDtos.AgencyLookupResponse(
                    "NOT_FOUND",
                    "Aucun client trouvé avec ce numéro exact dans votre agence.",
                    null,
                    null);
        }

        String actor = resolveCurrentActor();
        boolean isOwnClient = isAssignedTo(client, actor);
        String holder = firstCommercial(client);
        boolean hasNoCommercial = holder == null;
        boolean isArchived = client.isActivationArchived();

        if (isArchived || hasNoCommercial || isOwnClient) {
            return new ClientLifecycleDtos.AgencyLookupResponse(
                    "CLAIMABLE",
                    "Client retrouvé : ajoutez-le à votre vue « Clients existants » pour le renouveler.",
                    holder,
                    ClientRespDto.fromClient(client));
        }

        return new ClientLifecycleDtos.AgencyLookupResponse(
                "ASSIGNED_OTHER_COMMERCIAL",
                "Ce client est actuellement suivi par " + holder
                        + ". Demandez une réaffectation à l'agence.",
                holder,
                null);
    }

    private Optional<Client> findByNormalizedPhone(String digits, long excludeId) {
        if (!StringUtils.hasText(digits)) {
            return Optional.empty();
        }
        List<Long> ids = clientRepository.findIdByNormalizedPhone(excludeId, digits);
        if (ids == null || ids.isEmpty() || ids.get(0) == null) {
            return Optional.empty();
        }
        return clientRepository.findById(ids.get(0));
    }

    private Optional<Client> findByNormalizedCard(String cardKey, long excludeId) {
        if (!StringUtils.hasText(cardKey)) {
            return Optional.empty();
        }
        List<Long> ids = clientRepository.findIdByNormalizedCard(excludeId, cardKey);
        if (ids == null || ids.isEmpty() || ids.get(0) == null) {
            return Optional.empty();
        }
        return clientRepository.findById(ids.get(0));
    }

    private void lockIdentity(String phone, String cardKey) {
        if (entityManager == null) {
            return;
        }
        if (StringUtils.hasText(phone)) {
            entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(?1))")
                    .setParameter(1, "client:phone:" + phone.trim())
                    .getSingleResult();
        }
        if (StringUtils.hasText(cardKey)) {
            entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(?1))")
                    .setParameter(1, "client:card:" + cardKey.trim())
                    .getSingleResult();
        }
    }

    private static boolean hasNoCommercial(Client client) {
        return firstCommercial(client) == null;
    }

    private static String firstCommercial(Client client) {
        if (StringUtils.hasText(client.getCollector())) {
            return client.getCollector().trim();
        }
        if (StringUtils.hasText(client.getTontineCollector())) {
            return client.getTontineCollector().trim();
        }
        if (StringUtils.hasText(client.getRecoveryCollector())) {
            return client.getRecoveryCollector().trim();
        }
        return null;
    }

    private static boolean isKnownUser(String actor) {
        return StringUtils.hasText(actor) && !"System".equalsIgnoreCase(actor.trim());
    }

    private void persistRenewalPhotos(Long clientId, String profilPhotoBase64, String cardPhotoBase64) {
        byte[] profilBytes = StringUtils.hasText(profilPhotoBase64)
                ? Converter.convertToByteImage(profilPhotoBase64)
                : null;
        byte[] cardBytes = StringUtils.hasText(cardPhotoBase64)
                ? Converter.convertToByteImage(cardPhotoBase64)
                : null;
        if (profilBytes == null && cardBytes == null) {
            return;
        }
        if (s3PhotoMigrationEnabled) {
            clientService.uploadClientPhotos(clientId, profilBytes, cardBytes);
        } else {
            if (profilBytes != null && profilBytes.length > 0) {
                photoStoreRepository.updateProfil(clientId, profilBytes);
            }
            if (cardBytes != null && cardBytes.length > 0) {
                photoStoreRepository.updateCard(clientId, cardBytes);
            }
        }
    }

    private boolean hasStoredCardPhoto(Long clientId) {
        try {
            PhotoStore card = photoStoreRepository.getClientCard(clientId);
            return card != null && card.getPhoto() != null && card.getPhoto().length >= 512;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isAssignedTo(Client client, String username) {
        if (!StringUtils.hasText(username)) {
            return false;
        }
        return username.equalsIgnoreCase(client.getCollector())
                || username.equalsIgnoreCase(client.getTontineCollector())
                || username.equalsIgnoreCase(client.getRecoveryCollector());
    }

    private static void recordDiff(Map<String, String[]> diffs, String field, String oldVal, String newVal) {
        if (!Objects.equals(oldVal, newVal)) {
            diffs.put(field, new String[]{oldVal, newVal});
        }
    }

    private static String trimOrNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private static LocalDateTime resolveCapturedAt(LocalDateTime incoming, LocalDateTime now) {
        if (incoming == null || incoming.isAfter(now.plusMinutes(15))) {
            return now;
        }
        return incoming;
    }

    private static String resolveCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
