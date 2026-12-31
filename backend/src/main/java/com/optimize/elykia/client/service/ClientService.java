package com.optimize.elykia.client.service;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.service.GenericService;
import com.optimize.common.entities.util.Converter;
import com.optimize.elykia.client.config.ClientCacheNames;
import com.optimize.elykia.client.config.ClientCacheKeyHelper;
import com.optimize.elykia.client.config.EvictClientListCaches;
import com.optimize.elykia.client.config.ClientAutoInitProperties;
import com.optimize.elykia.client.config.ClientProperties;
import com.optimize.elykia.client.dto.*;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.entity.PhotoStore;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.enumeration.ClientRegistrationSource;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.enumeration.PhotoType;
import com.optimize.elykia.client.event.ClientCollectorChangeRecord;
import com.optimize.elykia.client.event.ClientCollectorsChangedEvent;
import com.optimize.elykia.client.event.ClientCreatedEvent;
import com.optimize.elykia.client.event.ClientPhoneUpdatedEvent;
import com.optimize.elykia.client.enumeration.ClientCollectorType;
import com.optimize.elykia.client.repository.ClientCollectorSnapshot;
import com.optimize.elykia.client.mapper.ClientMapper;
import com.optimize.elykia.client.repository.BusinessCreditAuthorizationEventRepository;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.repository.PhotoStoreRepository;
import com.optimize.elykia.client.enumeration.BusinessCreditAuthorizationAction;
import com.optimize.elykia.client.entity.BusinessCreditAuthorizationEvent;
import com.optimize.elykia.client.outbox.PhotoOutboxService;
import com.optimize.elykia.client.storage.ImageProcessingService;
import com.optimize.elykia.client.storage.MinioStorageService;
import com.optimize.elykia.client.storage.PhotoObjectKeyBuilder;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@Slf4j
public class ClientService extends GenericService<Client, Long> {

    private static final String ROLE_ASSIGN_CLIENT_COLLECTOR = "ROLE_ASSIGN_CLIENT_COLLECTOR";

    private final ClientMapper clientMapper;
    private final ClientProperties clientProperties;
    private final ClientAutoInitProperties clientAutoInitProperties;
    private final AccountService accountService;
    private final ApplicationEventPublisher eventPublisher;
    private final PhotoStoreRepository photoStoreRepository;
    private final BusinessCreditAuthorizationEventRepository businessCreditAuthorizationEventRepository;
    private final MinioStorageService minioStorageService;
    private final ImageProcessingService imageProcessingService;
    private final PhotoOutboxService photoOutboxService;

    @Value("${optimize.client.s3-photo-migration.enabled:false}")
    private boolean s3PhotoMigrationEnabled;

    @PersistenceContext
    private EntityManager entityManager;

    private java.time.Clock clock = java.time.Clock.systemUTC();
    private ClientValidationRulesService validationRulesService;
    private ClientHistoryService historyService;
    private com.optimize.elykia.client.repository.ClientRolloverRunRepository rolloverRunRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setClock(java.time.Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setValidationRulesService(ClientValidationRulesService validationRulesService) {
        this.validationRulesService = validationRulesService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setHistoryService(ClientHistoryService historyService) {
        this.historyService = historyService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setRolloverRunRepository(
            com.optimize.elykia.client.repository.ClientRolloverRunRepository rolloverRunRepository) {
        this.rolloverRunRepository = rolloverRunRepository;
    }

    private ClientSecretaryVerificationGuard secretaryVerificationGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setSecretaryVerificationGuard(ClientSecretaryVerificationGuard secretaryVerificationGuard) {
        this.secretaryVerificationGuard = secretaryVerificationGuard;
    }

    protected ClientService(ClientRepository repository, ClientMapper clientMapper,
            ClientProperties clientProperties,
            ClientAutoInitProperties clientAutoInitProperties, AccountService accountService,
            ApplicationEventPublisher eventPublisher,
            PhotoStoreRepository photoStoreRepository,
            BusinessCreditAuthorizationEventRepository businessCreditAuthorizationEventRepository,
            MinioStorageService minioStorageService,
            ImageProcessingService imageProcessingService,
            PhotoOutboxService photoOutboxService) {
        super(repository);
        this.clientMapper = clientMapper;
        this.clientProperties = clientProperties;
        this.clientAutoInitProperties = clientAutoInitProperties;
        this.accountService = accountService;
        this.eventPublisher = eventPublisher;
        this.photoStoreRepository = photoStoreRepository;
        this.businessCreditAuthorizationEventRepository = businessCreditAuthorizationEventRepository;
        this.minioStorageService = minioStorageService;
        this.imageProcessingService = imageProcessingService;
        this.photoOutboxService = photoOutboxService;
    }

    @Transactional(noRollbackFor = DataIntegrityViolationException.class)
    @EvictClientListCaches
    public ClientRespDto addClient(ClientDto dto) {
        Client client = clientMapper.toEntity(dto);
        if (StringUtils.hasText(client.getPhone())) {
            String normalized = ClientValidationRulesService.normalizePhone(client.getPhone());
            if (StringUtils.hasText(normalized)) {
                client.setPhone(normalized);
            }
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime capturedAt = (dto.getCapturedAt() != null && !dto.getCapturedAt().isAfter(now.plusMinutes(15)))
                ? dto.getCapturedAt()
                : now;
        client.setCapturedAt(capturedAt);
        client.setPhoneVerifiedWithClient(Boolean.TRUE.equals(dto.getPhoneVerifiedWithClient()));

        Client existingClient = resolveExistingClientForCreate(client);
        if (existingClient != null) {
            return ClientRespDto.fromClient(existingClient);
        }

        if (validationRulesService != null) {
            boolean hasCardBytes = client.getIDDoc() != null && client.getIDDoc().length > 0;
            validationRulesService.validateForCreation(client, hasCardBytes, !dto.isCapturedByPreviousVersion());
            client.setActiveCycleYear(validationRulesService.getOrDefaultConfig().getActiveCycleYear());
        }

        if (client.getAgencyId() == null) {
            client.setAgencyId(com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId());
        }
        client.setActivationStatus(classifyNewClient(client, capturedAt));
        client.setSecretaryVerificationStatus(secretaryVerificationGuard != null
                ? secretaryVerificationGuard.initialStatusForNewClient()
                : com.optimize.elykia.client.enumeration.SecretaryVerificationStatus.NOT_REQUIRED);

        try {
            ClientRespDto created = persistNewClient(client);
            if (historyService != null && created != null && created.id() != null) {
                com.optimize.elykia.client.enumeration.ClientChangeSource src = dto.getSource() != null
                        ? dto.getSource()
                        : com.optimize.elykia.client.enumeration.ClientChangeSource.WEB;
                historyService.recordStatusChange(
                        created.id(),
                        null,
                        client.getActivationStatus(),
                        getCurrentUsername(),
                        src,
                        "Création de la fiche client",
                        capturedAt);
            }
            return created;
        } catch (DataIntegrityViolationException ex) {
            entityManager.clear();
            return resolveExistingClientAfterUniqueViolation(client);
        }
    }

    private ClientRespDto persistNewClient(Client client) {
        acquireCreateLocks(client);
        byte[] profilBytes = client.getProfilPhoto();
        byte[] cardBytes = client.getIDDoc();
        client.removePhotos();
        Client savedClient = getRepository().saveAndFlush(client);

        if (s3PhotoMigrationEnabled) {
            uploadClientPhotos(savedClient.getId(), profilBytes, cardBytes);
            savedClient = getById(savedClient.getId());
        } else {
            PhotoStore profilPhoto = PhotoStore.ofProfil(savedClient.getId(), profilBytes);
            PhotoStore cardPhoto = PhotoStore.ofCard(savedClient.getId(), cardBytes);
            photoStoreRepository.saveProfilAndCard(profilPhoto, cardPhoto);
        }

        publishClientCreatedEvent(savedClient);
        return ClientRespDto.fromClient(savedClient);
    }

    private void acquireCreateLocks(Client client) {
        if (StringUtils.hasText(client.getPhone())) {
            acquireCreateAdvisoryLock("client:phone:" + client.getPhone().trim());
        }
        if (StringUtils.hasText(client.getCardID())) {
            acquireCreateAdvisoryLock("client:card:" + client.getCardID().trim());
        }
    }

    private void acquireCreateAdvisoryLock(String lockKey) {
        entityManager.createNativeQuery("SELECT pg_advisory_xact_lock(hashtext(?1))")
                .setParameter(1, lockKey)
                .getSingleResult();
    }

    private ClientRespDto resolveExistingClientAfterUniqueViolation(Client client) {
        Client existingAfterRace = resolveExistingClientForCreate(client);
        if (existingAfterRace != null) {
            return ClientRespDto.fromClient(existingAfterRace);
        }
        throw new CustomValidationException(
                "Impossible de créer le client : contrainte d'unicité violée.");
    }

    private void publishClientCreatedEvent(Client savedClient) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new ClientCreatedEvent(
                    this,
                    savedClient.getCollector(),
                    savedClient.getFirstname() + " " + savedClient.getLastname(),
                    savedClient.getId(),
                    savedClient.getPhone()));
        }
    }

    @Transactional
    @EvictClientListCaches
    public ClientRespDto updateClient(ClientDto dto, Long clientId) {
        dto.setId(clientId);
        var old = getById(clientId);
        String oldPhone = old.getPhone();
        String oldCollector = old.getCollector();
        String oldTontineCollector = old.getTontineCollector();
        String oldAgencyCollector = old.getAgencyCollector();
        Client client = clientMapper.toEntity(dto);
        client.setId(clientId);
        preservePhotoFields(old, client);
        validateClientUniquenessForUpdate(client);
        ensureCollectorChangeAllowed(oldCollector, client.getCollector(), oldTontineCollector,
                client.getTontineCollector());
        ClientRespDto result = ClientRespDto.fromClient(update(client));
        publishPhoneUpdatedIfChanged(clientId, oldPhone, client.getPhone());
        publishCollectorChangesIfNeeded(clientId, oldCollector, client.getCollector(), oldTontineCollector,
                client.getTontineCollector(), oldAgencyCollector, client.getAgencyCollector());
        return result;
    }

    @Transactional
    @EvictClientListCaches
    public ClientRespDto updateClientInfo(ClientInfoUpdateDto dto) {
        Client client = getById(dto.id());
        boolean isRenewal = Boolean.TRUE.equals(dto.renew());
        if (isRenewal && (client.isActivationPending() || client.isActivationRejected())) {
            throw new CustomValidationException(
                    "Une inscription espace client en attente ou refusée se traite depuis l'écran Inscriptions.");
        }

        if (Boolean.TRUE.equals(client.getCreditInProgress())) {
            boolean firstnameChange = dto.firstname() != null
                    && !Objects.equals(client.getFirstname(), dto.firstname());
            boolean lastnameChange = dto.lastname() != null
                    && !Objects.equals(client.getLastname(), dto.lastname());
            // RG-23 : la correction du nom avec crédit en cours est autorisée lors du renouvellement (et historisée)
            if ((firstnameChange || lastnameChange) && !Boolean.TRUE.equals(dto.allowNameUpdate()) && !isRenewal) {
                throw new CustomValidationException(
                        "Impossible de modifier le nom d'un client avec un crédit en cours.");
            }
        }

        String normalizedPhone = StringUtils.hasText(dto.phone())
                ? ClientValidationRulesService.normalizePhone(dto.phone())
                : dto.phone();
        String oldPhone = client.getPhone();
        com.optimize.elykia.client.enumeration.ClientActivationStatus previousStatus = client.getActivationStatus();
        Map<String, String[]> diffs = new java.util.LinkedHashMap<>();
        if (dto.firstname() != null && !Objects.equals(client.getFirstname(), dto.firstname())) {
            diffs.put("firstname", new String[]{client.getFirstname(), dto.firstname()});
        }
        if (dto.lastname() != null && !Objects.equals(client.getLastname(), dto.lastname())) {
            diffs.put("lastname", new String[]{client.getLastname(), dto.lastname()});
        }
        if (!Objects.equals(client.getPhone(), normalizedPhone)) {
            diffs.put("phone", new String[]{client.getPhone(), normalizedPhone});
        }
        if (!Objects.equals(client.getCardID(), dto.cardID())) {
            diffs.put("cardID", new String[]{client.getCardID(), dto.cardID()});
        }
        if (!Objects.equals(client.getAddress(), dto.address())) {
            diffs.put("address", new String[]{client.getAddress(), dto.address()});
        }
        if (!Objects.equals(client.getQuarter(), dto.quarter())) {
            diffs.put("quarter", new String[]{client.getQuarter(), dto.quarter()});
        }

        if (dto.firstname() != null) {
            client.setFirstname(dto.firstname());
        }
        if (dto.lastname() != null) {
            client.setLastname(dto.lastname());
        }
        client.setAddress(dto.address());
        client.setPhone(normalizedPhone);
        client.setCardID(dto.cardID());
        client.setCardType(dto.cardType());
        client.setDateOfBirth(dto.dateOfBirth());
        client.setContactPersonName(dto.contactPersonName());
        client.setContactPersonPhone(dto.contactPersonPhone());
        client.setContactPersonAddress(dto.contactPersonAddress());
        client.setQuarter(dto.quarter());
        client.setOccupation(dto.occupation());
        client.setLatitude(dto.latitude());
        client.setLongitude(dto.longitude());
        if (StringUtils.hasText(dto.mll())) {
            client.setMll(dto.mll());
        }
        if (!isRenewal && dto.phoneVerifiedWithClient() != null) {
            client.setPhoneVerifiedWithClient(Boolean.TRUE.equals(dto.phoneVerifiedWithClient()));
        }

        if (isRenewal && validationRulesService != null) {
            boolean hasCardPhoto = StringUtils.hasText(client.getCardPhotoUrl());
            if (!hasCardPhoto) {
                try {
                    PhotoStore card = photoStoreRepository.getClientCard(client.getId());
                    hasCardPhoto = card != null && card.getPhoto() != null && card.getPhoto().length >= 512;
                } catch (Exception ignored) {
                    hasCardPhoto = false;
                }
            }
            ClientRenewRequestDto renewRequest = new ClientRenewRequestDto(
                    client.getFirstname(),
                    client.getLastname(),
                    client.getAddress(),
                    client.getPhone(),
                    client.getCardID(),
                    client.getCardType(),
                    client.getDateOfBirth(),
                    client.getQuarter(),
                    client.getOccupation(),
                    client.getContactPersonName(),
                    client.getContactPersonPhone(),
                    client.getContactPersonAddress(),
                    client.getLatitude(),
                    client.getLongitude(),
                    client.getMll(),
                    client.getCollector(),
                    client.getTontineCollector(),
                    Boolean.TRUE.equals(dto.phoneVerifiedWithClient()),
                    null,
                    null,
                    dto.capturedAt(),
                    dto.source());
            validationRulesService.validateForRenewal(renewRequest, client, hasCardPhoto);
            LocalDateTime now = LocalDateTime.now(clock);
            client.setActivationStatus(com.optimize.elykia.client.enumeration.ClientActivationStatus.ACTIVE);
            client.setLastRenewedAt(now);
            client.setLastRenewedBy(getCurrentUsername());
            client.setActiveCycleYear(validationRulesService.getOrDefaultConfig().getActiveCycleYear());
            client.setPhoneVerifiedWithClient(true);
        }

        validateClientUniquenessForUpdate(client);
        Client updated = update(client);

        if (historyService != null && (isRenewal || !diffs.isEmpty())) {
            LocalDateTime now = LocalDateTime.now(clock);
            LocalDateTime capturedAt = (dto.capturedAt() != null && !dto.capturedAt().isAfter(now.plusMinutes(15)))
                    ? dto.capturedAt()
                    : now;
            com.optimize.elykia.client.enumeration.ClientChangeSource src = dto.source() != null
                    ? dto.source()
                    : com.optimize.elykia.client.enumeration.ClientChangeSource.MOBILE;
            historyService.recordFieldChanges(updated.getId(), java.util.UUID.randomUUID().toString(),
                    diffs, capturedAt, getCurrentUsername(), src);
            if (isRenewal) {
                historyService.recordStatusChange(
                        updated.getId(),
                        previousStatus,
                        com.optimize.elykia.client.enumeration.ClientActivationStatus.ACTIVE,
                        getCurrentUsername(),
                        src,
                        "Renouvellement terrain (info-update)",
                        capturedAt);
            }
        }

        publishPhoneUpdatedIfChanged(client.getId(), oldPhone, updated.getPhone());
        return ClientRespDto.fromClient(updated);
    }

    private void publishPhoneUpdatedIfChanged(Long clientId, String oldPhone, String newPhone) {
        if (eventPublisher != null && oldPhone != null && newPhone != null
                && !Objects.equals(oldPhone, newPhone)) {
            eventPublisher.publishEvent(new ClientPhoneUpdatedEvent(this, clientId, oldPhone, newPhone));
        }
    }

    private void preservePhotoFields(Client old, Client client) {
        
        if (!StringUtils.hasText(client.getProfilPhotoUrl())) {
            client.setProfilPhotoUrl(old.getProfilPhotoUrl());
        }
        if (!StringUtils.hasText(client.getCardPhotoUrl())) {
            client.setCardPhotoUrl(old.getCardPhotoUrl());
        }
        if (!StringUtils.hasText(client.getProfilPhotoThumbUrl())) {
            client.setProfilPhotoThumbUrl(old.getProfilPhotoThumbUrl());
        }
        if (!StringUtils.hasText(client.getCardPhotoThumbUrl())) {
            client.setCardPhotoThumbUrl(old.getCardPhotoThumbUrl());
        }
    }

    private boolean isEmptyBytes(byte[] bytes) {
        return bytes == null || bytes.length == 0;
    }

    @Transactional
    @EvictClientListCaches
    public Boolean updateClientLocation(LocationUpdate dto) {
        Client client = getById(dto.id());
        client.setLatitude(dto.latitude());
        client.setLongitude(dto.longitude());
        if (dto.latitude() != null && dto.longitude() != null) {
            client.setMll("https://www.google.com/maps/search/?api=1&query="
                    + dto.latitude() + "," + dto.longitude());
        }
        update(client);
        return Boolean.TRUE;
    }

    /**
     * Mise à jour contact limitée (téléphone + géoloc) pour le chef de recouvrement.
     * RG-25 : ne renouvelle jamais le client et préserve strictement son {@code activationStatus}.
     */
    @Transactional
    @EvictClientListCaches
    public ClientRespDto updatePhoneAndGeo(Long clientId, String phone, Double latitude, Double longitude, String mll) {
        if (!StringUtils.hasText(phone) && latitude == null && longitude == null && !StringUtils.hasText(mll)) {
            throw new CustomValidationException("Aucun champ contact à mettre à jour");
        }
        Client client = getById(clientId);
        String oldPhone = client.getPhone();
        com.optimize.elykia.client.enumeration.ClientActivationStatus preservedStatus = client.getActivationStatus();

        if (StringUtils.hasText(phone)) {
            String normalized = ClientValidationRulesService.normalizePhone(phone);
            if (validationRulesService != null) {
                validationRulesService.validatePhoneOnly(normalized);
            }
            client.setPhone(StringUtils.hasText(normalized) ? normalized : phone.trim());
        }
        if (latitude != null) {
            client.setLatitude(latitude);
        }
        if (longitude != null) {
            client.setLongitude(longitude);
        }
        if (StringUtils.hasText(mll)) {
            client.setMll(mll.trim());
        } else if (client.getLatitude() != null && client.getLongitude() != null) {
            client.setMll("https://www.google.com/maps/search/?api=1&query="
                    + client.getLatitude() + "," + client.getLongitude());
        }

        // RG-25 : garantir l'immutabilité du statut d'activation
        client.setActivationStatus(preservedStatus);
        validateClientUniquenessForUpdate(client);
        Client updated = update(client);
        publishPhoneUpdatedIfChanged(clientId, oldPhone, updated.getPhone());
        return ClientRespDto.fromClient(updated);
    }

    @Transactional
    @EvictClientListCaches
    public Boolean updateClientPhotoUrl(UpdatePhotoUrlDto dto) {
        Client client = getById(dto.id());
        if (StringUtils.hasText(dto.profilPhotoUrl())) {
            client.setProfilPhotoUrl(dto.profilPhotoUrl());
            if (StringUtils.hasText(dto.profilPhotoThumbUrl())) {
                client.setProfilPhotoThumbUrl(dto.profilPhotoThumbUrl());
            } else {
                client.setProfilPhotoThumbUrl(deriveThumbUrl(dto.profilPhotoUrl()));
            }
        }
        if (StringUtils.hasText(dto.cardPhotoUrl())) {
            client.setCardPhotoUrl(dto.cardPhotoUrl());
            if (StringUtils.hasText(dto.cardPhotoThumbUrl())) {
                client.setCardPhotoThumbUrl(dto.cardPhotoThumbUrl());
            } else {
                client.setCardPhotoThumbUrl(deriveThumbUrl(dto.cardPhotoUrl()));
            }
        }
        if (StringUtils.hasText(dto.profilPhotoThumbUrl()) && !StringUtils.hasText(dto.profilPhotoUrl())) {
            client.setProfilPhotoThumbUrl(dto.profilPhotoThumbUrl());
        }
        if (StringUtils.hasText(dto.cardPhotoThumbUrl()) && !StringUtils.hasText(dto.cardPhotoUrl())) {
            client.setCardPhotoThumbUrl(dto.cardPhotoThumbUrl());
        }
        update(client);
        return Boolean.TRUE;
    }

    /**
     * Upload original + thumbnail MinIO (feature/s3), puis met à jour les URLs client.
     */
    @Transactional
    @EvictClientListCaches
    public String uploadPhotoWithThumb(Long clientId, byte[] bytes, PhotoType type) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        byte[] thumbBytes = imageProcessingService.generateThumbnail(bytes, 200, 200);
        String originalKey = type == PhotoType.PROFIL
                ? PhotoObjectKeyBuilder.profilOriginal(clientId)
                : PhotoObjectKeyBuilder.cardOriginal(clientId);
        String thumbKey = type == PhotoType.PROFIL
                ? PhotoObjectKeyBuilder.profilThumb(clientId)
                : PhotoObjectKeyBuilder.cardThumb(clientId);

        String originalUrl = minioStorageService.uploadPhoto(originalKey, bytes, "image/jpeg");
        String thumbUrl = minioStorageService.uploadPhoto(thumbKey, thumbBytes, "image/jpeg");

        if (type == PhotoType.PROFIL) {
            updateClientPhotoUrl(new UpdatePhotoUrlDto(clientId, originalUrl, null, thumbUrl, null));
        } else {
            updateClientPhotoUrl(new UpdatePhotoUrlDto(clientId, null, originalUrl, null, thumbUrl));
        }
        return originalUrl;
    }

    /**
     * Upload profil/card vers MinIO (ou outbox si MinIO indisponible).
     */
    @Transactional
    @EvictClientListCaches
    public PhotoUploadResultDto uploadClientPhotos(Long clientId, byte[] profilPhotoBytes, byte[] cardPhotoBytes) {
        tryUploadOrFallback(clientId, profilPhotoBytes, PhotoType.PROFIL);
        tryUploadOrFallback(clientId, cardPhotoBytes, PhotoType.CARD);
        Client client = getById(clientId);
        return new PhotoUploadResultDto(
                clientId,
                client.getProfilPhotoUrl(),
                client.getCardPhotoUrl(),
                client.getProfilPhotoThumbUrl(),
                client.getCardPhotoThumbUrl());
    }

    private String tryUploadOrFallback(Long clientId, byte[] bytes, PhotoType type) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try {
            if (minioStorageService.isAvailable()) {
                return uploadPhotoWithThumb(clientId, bytes, type);
            }
            log.warn("MinIO indisponible — fallback outbox clientId={}, type={}", clientId, type);
        } catch (Exception e) {
            log.warn("Échec upload MinIO — fallback outbox clientId={}, type={}: {}",
                    clientId, type, e.getMessage());
        }
        photoOutboxService.saveFallback(clientId, type, bytes);
        return null;
    }

    private static String deriveThumbUrl(String originalUrl) {
        if (!StringUtils.hasText(originalUrl)) {
            return null;
        }
        if (originalUrl.contains("original.jpg")) {
            return originalUrl.replace("original.jpg", "thumb.jpg");
        }
        return originalUrl;
    }

    @Transactional
    @EvictClientListCaches
    public Boolean updateClientPhoto(UpdatePhotoDto dto) {
        if (!StringUtils.hasText(dto.cardPhoto()) && !StringUtils.hasText(dto.profilPhoto())) {
            throw new CustomValidationException("vous devez fournir au moins une photo pour la modification !!!");
        }
        Client client = getById(dto.clientId());
        byte[] profilBytes = StringUtils.hasText(dto.profilPhoto())
                ? Converter.convertToByteImage(Objects.requireNonNull(dto.profilPhoto()))
                : null;
        byte[] cardBytes = StringUtils.hasText(dto.cardPhoto())
                ? Converter.convertToByteImage(Objects.requireNonNull(dto.cardPhoto()))
                : null;

        if (s3PhotoMigrationEnabled) {
            uploadClientPhotos(dto.clientId(), profilBytes, cardBytes);
        } else {
            if (profilBytes != null) {
                photoStoreRepository.updateProfil(dto.clientId(), profilBytes);
            }
            if (cardBytes != null) {
                photoStoreRepository.updateCard(dto.clientId(), cardBytes);
            }
        }
        if (StringUtils.hasText(dto.cardType())) {
            client.setCardType(dto.cardType());
        }
        if (StringUtils.hasText(dto.cardNumber())) {
            client.setCardID(dto.cardNumber());
        }

        validateClientUniquenessForUpdate(client);
        update(client);

        return Boolean.TRUE;
    }

    @Transactional
    @EvictClientListCaches
    public Boolean updatePhotosBatch(List<ClientPhotoBatchUpdateDto> dtos) {
        for (ClientPhotoBatchUpdateDto dto : dtos) {
            byte[] profilBytes = StringUtils.hasText(dto.profilPhoto())
                    ? Converter.convertToByteImage(Objects.requireNonNull(dto.profilPhoto()))
                    : null;
            byte[] cardBytes = StringUtils.hasText(dto.cardPhoto())
                    ? Converter.convertToByteImage(Objects.requireNonNull(dto.cardPhoto()))
                    : null;
            if (s3PhotoMigrationEnabled) {
                if (profilBytes != null || cardBytes != null) {
                    uploadClientPhotos(dto.clientId(), profilBytes, cardBytes);
                }
            } else {
                if (profilBytes != null) {
                    photoStoreRepository.updateProfil(dto.clientId(), profilBytes);
                }
                if (cardBytes != null) {
                    photoStoreRepository.updateCard(dto.clientId(), cardBytes);
                }
            }
        }
        return Boolean.TRUE;
    }

    public List<ClientPhotoCheckDto> checkMissingPhotos(List<Long> ids) {
        List<ClientPhotoCheckDto> result = new ArrayList<>();

        for (Long id : ids) {
            Client client = getRepository().findById(id).orElse(null);
            boolean hasProfilUrl = client != null && StringUtils.hasText(client.getProfilPhotoUrl());
            boolean hasCardUrl = client != null && StringUtils.hasText(client.getCardPhotoUrl());

            boolean missingProfil = !hasProfilUrl;
            boolean missingCard = !hasCardUrl;
            if (missingProfil || missingCard) {
                PhotoStore clientPhoto = photoStoreRepository.getClientProfil(id);
                PhotoStore cardPhoto = photoStoreRepository.getClientCard(id);
                if (missingProfil) {
                    missingProfil = clientPhoto == null || clientPhoto.getPhoto() == null
                            || clientPhoto.getPhoto().length < 512;
                }
                if (missingCard) {
                    missingCard = cardPhoto == null || cardPhoto.getPhoto() == null
                            || cardPhoto.getPhoto().length < 512;
                }
            }

            if (missingProfil || missingCard) {
                result.add(new ClientPhotoCheckDto(id, missingProfil, missingCard));
            }
        }
        return result;
    }

    /**
     * Création idempotente (sync mobile après timeout) : si un client existe déjà avec le même
     * prénom, nom, téléphone et numéro de pièce, on le renvoie pour permettre au mobile
     * de récupérer l'id serveur. Sinon, lève une {@link CustomValidationException}.
     */
    private Client resolveExistingClientForCreate(Client client) {
        Long excludeId = 0L;
        Client existingByPhone = findConflictingClientByPhone(client.getPhone(), excludeId);
        Client existingByCard = findConflictingClientByCardId(client.getCardID(), excludeId);

        if (existingByPhone != null && existingByCard != null
                && !Objects.equals(existingByPhone.getId(), existingByCard.getId())) {
            throw new CustomValidationException(
                    "Incohérence : le téléphone appartient à "
                            + existingByPhone.getFirstname() + " " + existingByPhone.getLastname()
                            + " mais la pièce d'identité appartient à "
                            + existingByCard.getFirstname() + " " + existingByCard.getLastname());
        }

        if (existingByPhone != null) {
            if (hasSameCreateIdentity(existingByPhone, client)) {
                return existingByPhone;
            }
            throw phoneConflictException(existingByPhone);
        }

        if (existingByCard != null) {
            if (hasSameCreateIdentity(existingByCard, client)) {
                return existingByCard;
            }
            throw cardIdConflictException(existingByCard);
        }

        return null;
    }

    /**
     * Mise à jour : le téléphone et la pièce d'identité ne doivent appartenir à aucun autre client.
     */
    private void validateClientUniquenessForUpdate(Client client) {
        if (client.getId() == null) {
            throw new IllegalStateException(
                    "La validation d'unicité client en mise à jour requiert un identifiant.");
        }

        Long clientId = client.getId();
        Client existingByPhone = findConflictingClientByPhone(client.getPhone(), clientId);
        Client existingByCard = findConflictingClientByCardId(client.getCardID(), clientId);

        if (existingByPhone != null && existingByCard != null
                && !Objects.equals(existingByPhone.getId(), existingByCard.getId())) {
            throw new CustomValidationException(
                    "Incohérence : le téléphone appartient à "
                            + existingByPhone.getFirstname() + " " + existingByPhone.getLastname()
                            + " mais la pièce d'identité appartient à "
                            + existingByCard.getFirstname() + " " + existingByCard.getLastname());
        }

        if (existingByPhone != null) {
            throw phoneConflictException(existingByPhone);
        }

        if (existingByCard != null) {
            throw cardIdConflictException(existingByCard);
        }
    }

    private com.optimize.elykia.client.enumeration.ClientActivationStatus classifyNewClient(
            Client client, LocalDateTime capturedAt) {
        com.optimize.elykia.client.entity.ClientRolloverRun latest = null;
        if (rolloverRunRepository != null && validationRulesService != null) {
            int year = validationRulesService.getOrDefaultConfig().getActiveCycleYear();
            latest = rolloverRunRepository.findFirstByTargetYearOrderByExecutedAtDesc(year).orElse(null);
        }
        return ClientCycleClassifier.forNewClient(capturedAt, client.getClientType(), latest);
    }

    private Client findConflictingClientByPhone(String phone, Long excludeId) {
        String digits = ClientValidationRulesService.normalizePhone(phone);
        if (!StringUtils.hasText(digits)) {
            return null;
        }
        java.util.List<Long> ids = getRepository().findIdByNormalizedPhone(excludeId == null ? 0L : excludeId, digits);
        if (ids == null || ids.isEmpty() || ids.get(0) == null) {
            return null;
        }
        return getRepository().findById(ids.get(0)).orElse(null);
    }

    private Client findConflictingClientByCardId(String cardId, Long excludeId) {
        String key = ClientValidationRulesService.cardLookupKey(cardId);
        if (!StringUtils.hasText(key)) {
            return null;
        }
        java.util.List<Long> ids = getRepository().findIdByNormalizedCard(excludeId == null ? 0L : excludeId, key);
        if (ids == null || ids.isEmpty() || ids.get(0) == null) {
            return null;
        }
        return getRepository().findById(ids.get(0)).orElse(null);
    }

    private boolean hasSameCreateIdentity(Client existing, Client incoming) {
        return Objects.equals(existing.getFirstname(), incoming.getFirstname())
                && Objects.equals(existing.getLastname(), incoming.getLastname())
                && Objects.equals(existing.getPhone(), incoming.getPhone())
                && Objects.equals(existing.getCardID(), incoming.getCardID());
    }

    private CustomValidationException phoneConflictException(Client conflict) {
        return new CustomValidationException(
                "Ce numéro de téléphone est déjà utilisé par un autre client ("
                        + conflict.getFirstname() + " " + conflict.getLastname()
                        + ") | Commercial associé : " + conflict.getCollector());
    }

    private CustomValidationException cardIdConflictException(Client conflict) {
        return new CustomValidationException(
                "Ce numéro de pièce d'identité est déjà utilisé par un autre client ("
                        + conflict.getFirstname() + " " + conflict.getLastname() + ")");
    }

    @Cacheable(cacheNames = ClientCacheNames.CLIENTS_PAGE, key = "'list-' + T(com.optimize.elykia.client.config.ClientCacheKeyHelper).commercialFilterKey(#username) + '-' + T(java.util.Objects).toString(#collectorType, '') + '-' + T(java.util.Objects).toString(#registrationSource, '') + '-' + T(java.util.Objects).toString(#tontine, '') + '-' + T(java.util.Objects).toString(#mobile, '') + '-' + T(java.util.Objects).toString(#activeOnly, '') + '-' + T(java.util.Objects).toString(#activationStatus, '') + '-' + #pageable.pageNumber + '-' + #pageable.pageSize + '-' + T(com.optimize.common.entities.util.PageableCacheKeyHelper).sortKey(#pageable.sort)")
    public Page<ClientRespDto> getAll(String username, Boolean tontine, Boolean mobile, String collectorType,
            ClientRegistrationSource registrationSource, Boolean activeOnly,
            com.optimize.elykia.client.enumeration.ClientActivationStatus activationStatus, Pageable pageable) {
        String resolvedCommercial = ClientCacheKeyHelper.resolveCommercialUsername(username);
        if (activationStatus == null) {
            return getRepository().findClientsDto(
                    resolvedCommercial,
                    tontine,
                    mobile,
                    collectorType,
                    registrationSource,
                    activeOnly,
                    pageable);
        }
        return getRepository().findClientsDto(
                resolvedCommercial,
                tontine,
                mobile,
                collectorType,
                registrationSource,
                activeOnly,
                activationStatus,
                pageable);
    }

    public Page<ClientRespDto> getAll(String username, Boolean tontine, Boolean mobile, String collectorType,
            ClientRegistrationSource registrationSource, Boolean activeOnly, Pageable pageable) {
        return getAll(username, tontine, mobile, collectorType, registrationSource, activeOnly, null, pageable);
    }

    public Page<ClientRespDto> getAll(String username, Boolean tontine, Boolean mobile, String collectorType,
            ClientRegistrationSource registrationSource, Pageable pageable) {
        return getAll(username, tontine, mobile, collectorType, registrationSource, null, null, pageable);
    }

    public Page<ClientRespDto> getAll(String username, Boolean tontine, Boolean mobile, String collectorType,
            Pageable pageable) {
        return getAll(username, tontine, mobile, collectorType, null, null, null, pageable);
    }

    public Page<ClientRespDto> getAll(String username, Boolean tontine, Boolean mobile, Pageable pageable) {
        return getAll(username, tontine, mobile, null, null, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, Long> getClientKpis(String username, String collectorType) {
        String effectiveUsername = resolveCommercialUsername(username);
        long activeCount = getRepository().countActiveClients(effectiveUsername, collectorType);
        long dormantCount = getRepository().countClientsByActivationStatus(
                effectiveUsername, collectorType, com.optimize.elykia.client.enumeration.ClientActivationStatus.DORMANT);
        long archivedCount = getRepository().countClientsByActivationStatus(
                effectiveUsername, collectorType, com.optimize.elykia.client.enumeration.ClientActivationStatus.ARCHIVED);
        long pendingCount = getRepository().countClientsByActivationStatus(
                effectiveUsername, collectorType, com.optimize.elykia.client.enumeration.ClientActivationStatus.PENDING);
        long rejectedCount = getRepository().countClientsByActivationStatus(
                effectiveUsername, collectorType, com.optimize.elykia.client.enumeration.ClientActivationStatus.REJECTED);
        return java.util.Map.of(
                "totalRegistered", activeCount + dormantCount + archivedCount + pendingCount + rejectedCount,
                "activeClients", activeCount,
                "dormantClients", dormantCount,
                "archivedClients", archivedCount,
                "withActiveCredit", getRepository().countClientsWithCreditInProgress(effectiveUsername, collectorType),
                "tontineMembers", getRepository().countTontineMembers(effectiveUsername, collectorType),
                "withoutCreditNorTontine", getRepository().countClientsWithoutCreditNorTontine(effectiveUsername, collectorType));
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, Long> getClientKpis(String username) {
        return getClientKpis(username, null);
    }

    private String resolveCommercialUsername(String username) {
        return ClientCacheKeyHelper.resolveCommercialUsername(username);
    }

    public byte[] getProfilPhoto(Long id) {
        PhotoStore photo = photoStoreRepository.getClientProfil(id);
        return photo != null ? photo.getPhoto() : null;
    }

    public byte[] getCardPhoto(Long id) {
        return photoStoreRepository.getClientCard(id).getPhoto();
    }

    public List<ClientPhotoDto> getProfilPhotos(List<Long> ids) {
        return photoStoreRepository.getPhotos(ids, PhotoType.PROFIL);
    }

    public List<ClientPhotoDto> getCardPhotos(List<Long> ids) {
        return photoStoreRepository.getPhotos(ids, PhotoType.CARD);
    }

    public Page<Client> getByOperator(String username, Pageable pageable) {
        return getRepository().findByCreditCommercialUsernameAndCreditInProgressIsTrueAndStateOrderByQuarterAsc(username,
                State.ENABLED, pageable);
    }

    public List<Client> getByCollector(String username) {
        return getRepository().findByCreditCommercialUsernameAndCreditInProgressIsTrueAndStateOrderByQuarterAsc(username,
                State.ENABLED);
    }

    @Cacheable(cacheNames = ClientCacheNames.CLIENTS_BY_COMMERCIAL_PAGE, key = "'commercial-' + #username + '-' + T(java.util.Objects).toString(#activeOnly, '') + '-' + #pageable.pageNumber + '-' + #pageable.pageSize + '-' + T(com.optimize.common.entities.util.PageableCacheKeyHelper).sortKey(#pageable.sort)")
    public Page<ClientRespDto> getAllClientByCollector(String username, Boolean activeOnly, Pageable pageable) {
        // Un paramètre omis ne doit pas être traité comme « actifs seulement » :
        // en JPQL, `null <> true` exclut les fiches dormantes que le téléphone doit télécharger.
        return getRepository().findByCollectorAndClientTypeAndState(username, ClientType.CLIENT, State.ENABLED,
                Boolean.TRUE.equals(activeOnly), pageable);
    }

    public Page<ClientRespDto> getAllClientByCollector(String username, Pageable pageable) {
        return getAllClientByCollector(username, false, pageable);
    }

    @Transactional
    @EvictClientListCaches
    public Client assignCollector(AssignCollectorDto dto) {
        Client client = getById(dto.getClientId());
        String oldCollector = client.getCollector();
        if (Objects.equals(oldCollector, dto.getCollector())) {
            throw new CustomValidationException(
                    "Le nouveau commercial doit être différent de l'actuel.");
        }
        ensureCollectorChangeAllowed(oldCollector, dto.getCollector(), client.getTontineCollector(),
                client.getTontineCollector());
        client.setCollector(dto.getCollector());
        Client updated = update(client);
        publishCollectorChangesIfNeeded(client.getId(), oldCollector, dto.getCollector(), null, null, null, null);
        return updated;
    }

    @Transactional
    @EvictClientListCaches
    public void bulkAssignCollectors(BulkAssignCollectorsDto dto, String performedBy) {
        if (dto.getClientIds() == null || dto.getClientIds().isEmpty()) {
            throw new CustomValidationException("La liste des clients ne peut pas être vide.");
        }
        boolean hasCollector = StringUtils.hasText(dto.getCollector());
        boolean hasTontineCollector = StringUtils.hasText(dto.getTontineCollector());
        if (!hasCollector && !hasTontineCollector) {
            throw new CustomValidationException(
                    "Veuillez renseigner au moins un commercial crédit ou tontine.");
        }

        Map<Long, ClientCollectorSnapshot> snapshotsById = getRepository()
                .findCollectorSnapshotsByIds(dto.getClientIds())
                .stream()
                .collect(Collectors.toMap(ClientCollectorSnapshot::getId, Function.identity()));

        for (Long clientId : dto.getClientIds()) {
            if (!snapshotsById.containsKey(clientId)) {
                throw new CustomValidationException(
                        "Client introuvable ou supprimé : " + clientId);
            }
        }

        List<ClientCollectorChangeRecord> changes = new ArrayList<>();

        if (hasCollector) {
            List<Long> creditIdsToUpdate = new ArrayList<>();
            for (Long clientId : dto.getClientIds()) {
                ClientCollectorSnapshot snapshot = snapshotsById.get(clientId);
                if (!Objects.equals(snapshot.getCollector(), dto.getCollector())) {
                    creditIdsToUpdate.add(clientId);
                    changes.add(new ClientCollectorChangeRecord(
                            clientId,
                            ClientCollectorType.CREDIT,
                            snapshot.getCollector(),
                            dto.getCollector()));
                }
            }
            if (!creditIdsToUpdate.isEmpty()) {
                int affected = getRepository().bulkUpdateCollector(creditIdsToUpdate, dto.getCollector());
                if (affected != creditIdsToUpdate.size()) {
                    throw new CustomValidationException(
                            "Échec de la mise à jour du commercial crédit : "
                                    + affected + " client(s) mis à jour sur "
                                    + creditIdsToUpdate.size() + " attendu(s).");
                }
            }
        }
        if (hasTontineCollector) {
            List<Long> tontineIdsToUpdate = new ArrayList<>();
            for (Long clientId : dto.getClientIds()) {
                ClientCollectorSnapshot snapshot = snapshotsById.get(clientId);
                if (!Objects.equals(snapshot.getTontineCollector(), dto.getTontineCollector())) {
                    tontineIdsToUpdate.add(clientId);
                    changes.add(new ClientCollectorChangeRecord(
                            clientId,
                            ClientCollectorType.TONTINE,
                            snapshot.getTontineCollector(),
                            dto.getTontineCollector()));
                }
            }
            if (!tontineIdsToUpdate.isEmpty()) {
                int affected = getRepository().bulkUpdateTontineCollector(
                        tontineIdsToUpdate, dto.getTontineCollector());
                if (affected != tontineIdsToUpdate.size()) {
                    throw new CustomValidationException(
                            "Échec de la mise à jour du commercial tontine : "
                                    + affected + " client(s) mis à jour sur "
                                    + tontineIdsToUpdate.size() + " attendu(s).");
                }
            }
        }

        if (!changes.isEmpty()) {
            publishCollectorChanges(changes, performedBy);
        } else {
            throw new CustomValidationException(
                    "Aucun changement effectué : le(s) commercial(aux) sélectionné(s) sont déjà assignés aux clients.");
        }
    }

    /**
     * Met à jour le commercial de recouvrement et invalide les caches de listes clients.
     */
    @Transactional
    @EvictClientListCaches
    public void updateRecoveryCollector(Long clientId, String recoveryCollector) {
        Client client = getById(clientId);
        client.setRecoveryCollector(recoveryCollector);
        update(client);
    }

    /**
     * Mise à jour batch du recoveryCollector + invalidation des caches listes.
     */
    @Transactional
    @EvictClientListCaches
    public void bulkUpdateRecoveryCollectors(List<Long> clientIds, String recoveryCollector) {
        if (clientIds == null || clientIds.isEmpty() || !StringUtils.hasText(recoveryCollector)) {
            return;
        }
        getRepository().bulkUpdateRecoveryCollector(clientIds, recoveryCollector);
    }

    /**
     * No-op volontaire : l'annotation {@link EvictClientListCaches} purge
     * {@code clients-page} et {@code clients-by-commercial-page}.
     * À appeler après une mise à jour SQL directe hors de ce service.
     */
    @EvictClientListCaches
    public void evictClientListCaches() {
        // annotation-driven
    }

    private void publishCollectorChangesIfNeeded(Long clientId, String oldCollector, String newCollector,
            String oldTontineCollector, String newTontineCollector,
            String oldAgencyCollector, String newAgencyCollector) {
        List<ClientCollectorChangeRecord> changes = new ArrayList<>();
        if (!Objects.equals(oldCollector, newCollector)) {
            changes.add(new ClientCollectorChangeRecord(
                    clientId, ClientCollectorType.CREDIT, oldCollector, newCollector));
        }
        if (oldTontineCollector != null || newTontineCollector != null) {
            if (!Objects.equals(oldTontineCollector, newTontineCollector)) {
                changes.add(new ClientCollectorChangeRecord(
                        clientId, ClientCollectorType.TONTINE, oldTontineCollector, newTontineCollector));
            }
        }
        if (StringUtils.hasText(newAgencyCollector)
                && !Objects.equals(oldAgencyCollector, newAgencyCollector)) {
            changes.add(new ClientCollectorChangeRecord(
                    clientId, ClientCollectorType.AGENCY, oldAgencyCollector, newAgencyCollector));
        }
        publishCollectorChanges(changes, getCurrentUsername());
    }

    private void publishCollectorChanges(List<ClientCollectorChangeRecord> changes, String performedBy) {
        if (changes.isEmpty() || eventPublisher == null || !StringUtils.hasText(performedBy)) {
            return;
        }
        eventPublisher.publishEvent(new ClientCollectorsChangedEvent(this, changes, performedBy));
    }

    private void ensureCollectorChangeAllowed(String oldCollector, String newCollector,
            String oldTontineCollector, String newTontineCollector) {
        boolean creditChanged = !Objects.equals(oldCollector, newCollector);
        boolean tontineChanged = !Objects.equals(oldTontineCollector, newTontineCollector);
        if ((creditChanged || tontineChanged) && !hasAssignClientCollectorPermission()) {
            throw new CustomValidationException(
                    "Vous n'avez pas la permission de modifier le commercial des clients.");
        }
    }

    private boolean hasAssignClientCollectorPermission() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> ROLE_ASSIGN_CLIENT_COLLECTOR.equals(a.getAuthority()));
    }

    private String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !StringUtils.hasText(authentication.getName())) {
            return null;
        }
        return authentication.getName();
    }

    @Transactional
    public Client updateCreditStatus(Long clientId, Boolean status) {
        Client client = getById(clientId);
        client.setCreditInProgress(status);
        return super.update(client);
    }

    @Transactional
    public Client updateBusinessCreditInProgress(Long clientId, Boolean status) {
        Client client = getById(clientId);
        client.setBusinessCreditInProgress(status);
        return super.update(client);
    }

    @Transactional
    public Client updateEventCreditInProgress(Long clientId, Boolean status) {
        Client client = getById(clientId);
        client.setEventCreditInProgress(Boolean.TRUE.equals(status));
        return super.update(client);
    }

    @Transactional
    public void markBusinessCreditAuthorizedFromAdhesion(Long clientId, String performedBy) {
        Client client = getById(clientId);
        if (client.isBusinessCreditAuthorized()) {
            return;
        }
        client.setBusinessCreditAuthorized(true);
        client.setBusinessCreditAuthorizedBy(performedBy);
        client.setBusinessCreditAuthorizedAt(LocalDateTime.now());
        super.update(client);
        persistAuthorizationEvent(clientId, BusinessCreditAuthorizationAction.AUTHORIZED, performedBy);
    }

    @Transactional
    public ClientRespDto authorizeBusinessCredit(Long clientId, String performedBy) {
        Client client = getById(clientId);
        if (client.isBusinessCreditAuthorized()) {
            throw new CustomValidationException("Ce client est déjà habilité au crédit business.");
        }
        client.setBusinessCreditAuthorized(true);
        client.setBusinessCreditAuthorizedBy(performedBy);
        client.setBusinessCreditAuthorizedAt(LocalDateTime.now());
        Client saved = super.update(client);
        persistAuthorizationEvent(clientId, BusinessCreditAuthorizationAction.AUTHORIZED, performedBy);
        return ClientRespDto.fromClient(saved);
    }

    @Transactional
    public ClientRespDto revokeBusinessCreditAuthorization(Long clientId, String performedBy) {
        Client client = getById(clientId);
        if (!client.isBusinessCreditAuthorized()) {
            throw new CustomValidationException("Ce client n'est pas habilité au crédit business.");
        }
        client.setBusinessCreditAuthorized(false);
        client.setBusinessCreditAuthorizedBy(null);
        client.setBusinessCreditAuthorizedAt(null);
        Client saved = super.update(client);
        persistAuthorizationEvent(clientId, BusinessCreditAuthorizationAction.REVOKED, performedBy);
        return ClientRespDto.fromClient(saved);
    }

    public List<BusinessCreditAuthorizationEventDto> getBusinessCreditAuthorizationHistory(Long clientId) {
        getById(clientId);
        return businessCreditAuthorizationEventRepository.findByClientIdOrderByPerformedAtDesc(clientId)
                .stream()
                .map(BusinessCreditAuthorizationEventDto::fromEntity)
                .toList();
    }

    private void persistAuthorizationEvent(
            Long clientId, BusinessCreditAuthorizationAction action, String performedBy) {
        BusinessCreditAuthorizationEvent event = new BusinessCreditAuthorizationEvent();
        event.setClientId(clientId);
        event.setAction(action);
        event.setPerformedBy(performedBy);
        event.setPerformedAt(LocalDateTime.now());
        businessCreditAuthorizationEventRepository.save(event);
    }

    @Transactional
    public boolean updateTontineStatus(Long clientId, Boolean status) {
        Client client = getById(clientId);
        client.setTontineMember(status);
        update(client);
        return Boolean.TRUE;
    }

    @Transactional
    public boolean updateOrderStatus(Long clientId, Boolean status) {
        Client client = getById(clientId);
        client.setHasOrderInProgress(status);
        update(client);
        return Boolean.TRUE;
    }

    public Page<Client> elasticsearch(String keyword, String username, Boolean tontine, String collectorType,
            ClientRegistrationSource registrationSource, Boolean activeOnly,
            com.optimize.elykia.client.enumeration.ClientActivationStatus activationStatus, Pageable pageable) {
        if (activationStatus == null) {
            return getRepository().elasticsearch(keyword, username, tontine, collectorType, registrationSource, activeOnly,
                    pageable);
        }
        return getRepository().elasticsearch(keyword, username, tontine, collectorType, registrationSource, activeOnly,
                activationStatus, pageable);
    }

    public Page<Client> elasticsearch(String keyword, String username, Boolean tontine, String collectorType,
            ClientRegistrationSource registrationSource, Boolean activeOnly, Pageable pageable) {
        return elasticsearch(keyword, username, tontine, collectorType, registrationSource, activeOnly, null, pageable);
    }

    public Page<Client> elasticsearch(String keyword, String username, Boolean tontine, String collectorType,
            ClientRegistrationSource registrationSource, Pageable pageable) {
        return elasticsearch(keyword, username, tontine, collectorType, registrationSource, null, pageable);
    }

    public Page<Client> elasticsearch(String keyword, String username, Boolean tontine, String collectorType,
            Pageable pageable) {
        return elasticsearch(keyword, username, tontine, collectorType, null, null, pageable);
    }

    public Page<Client> elasticsearch(String keyword, String username, Boolean tontine, Pageable pageable) {
        return elasticsearch(keyword, username, tontine, null, null, null, pageable);
    }

    @Transactional
    public void initClient() {
        if (clientAutoInitProperties.isEnabled()) {
            clientProperties.getInfo().keySet().forEach(key -> {
                ClientProperties.ClientInfo clientInfo = clientProperties.getInfo().get(key);
                if (!getRepository().existsByFirstnameAndLastname(clientInfo.getFirstname(),
                        clientInfo.getLastname())) {
                    Client client = new Client();
                    client.setFirstname(clientInfo.getFirstname());
                    client.setLastname(clientInfo.getLastname());
                    client.setCollector(clientInfo.getCollector());
                    client.setQuarter(clientInfo.getQuarter());
                    client.setOccupation(clientInfo.getOccupation());
                    client.setClientType(ClientType.valueOf(clientInfo.getType()));
                    client.setAddress(clientInfo.getAddress());
                    client.setPhone(clientInfo.getPhone());
                    client.setCardID(clientInfo.getCardID());
                    client.setDateOfBirth(clientInfo.getDateOfBirth());
                    Account account = new Account();
                    account.setAccountNumber(clientInfo.getAccount().getAccountNumber());
                    account.setAccountBalance(clientInfo.getAccount().getAccountBalance());
                    account.setStatus(AccountStatus.ACTIF);
                    account.setClient(client);
                    client.setAccount(account);
                    repository.saveAndFlush(client);
                }
            });
        }
    }

    @Transactional
    @EvictClientListCaches
    @Override
    public boolean deleteSoft(Long id) throws ApplicationException {
        Client client = getById(id);
        if (Boolean.TRUE.equals(client.getCreditInProgress())) {
            throw new RuntimeException(
                    "Le client a deja une vente à son actif, veuillez supprimer la vente avant de supprimer le client");
        }
        if (client.getAccountId() != null && AccountStatus.ACTIF.equals(client.getAccount().getStatus())) {
            throw new ApplicationException("Supprimer le compte du client avant de supprimer le client");
        } else if (client.getAccountId() != null) {
            accountService.deleteSoft(client.getAccountId());

        }
        return super.deleteSoft(id);
    }

    public byte[] getProfilPhotoStream(Long clientId) {
        PhotoStore photo = photoStoreRepository.getClientProfil(clientId);
        return photo != null ? photo.getPhoto() : null;
    }


    @Transactional
    public void migratePhoto() {
        int page = 0;
        int size = 5;
        Page<Client> clients;
        do {
            clients = getRepository().findAll(Pageable.ofSize(size).withPage(page));
            page++;
            for (Client client : clients) {
                if (!photoStoreRepository.existsByClientId(client.getId())) {
                    PhotoStore profilPhoto = PhotoStore.buildClientProfil(client);
                    PhotoStore cardPhoto = PhotoStore.buildClientCard(client);
                    photoStoreRepository.saveProfilAndCard(profilPhoto, cardPhoto);
                    client.removePhotos();
                    repository.saveAndFlush(client);
                }

            }
        } while (clients.hasNext());
    }

    @Override
    public ClientRepository getRepository() {
        return (ClientRepository) repository;
    }
}
