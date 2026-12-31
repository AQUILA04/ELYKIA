package com.optimize.elykia.mobilesync.application;

import com.optimize.common.entities.exception.ApplicationException;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.client.dto.AccountDto;
import com.optimize.elykia.client.dto.ClientDto;
import com.optimize.elykia.client.dto.ClientInfoUpdateDto;
import com.optimize.elykia.client.dto.ClientRenewRequestDto;
import com.optimize.elykia.client.dto.LocationUpdate;
import com.optimize.elykia.client.dto.UpdatePhotoDto;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.AccountStatus;
import com.optimize.elykia.client.enumeration.ClientChangeSource;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.service.AccountCommandResult;
import com.optimize.elykia.client.service.AccountService;
import com.optimize.elykia.client.service.ClientRenewalService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.inventory.web.dto.StockEntry;
import com.optimize.elykia.inventory.web.dto.StockEntryDto;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository;
import com.optimize.elykia.mobilesync.infrastructure.SyncUidResolver;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.MutationItem;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.MutationResult;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.PushRequest;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.PushResponse;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.SyncRecord;
import com.optimize.elykia.organization.application.LocalityService;
import com.optimize.elykia.organization.domain.Locality;
import com.optimize.elykia.organization.web.dto.LocalityDto;
import com.optimize.elykia.sale.api.CreditRecoveryUseCase;
import com.optimize.elykia.sale.api.RecordRecoveryCommand;
import com.optimize.elykia.sale.api.SaleSyncFailureRecorder;
import com.optimize.elykia.sale.application.ClientReliquatService;
import com.optimize.elykia.sale.application.CreditSaleService;
import com.optimize.elykia.sale.application.OrderSaleTrace;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.application.OrderService;
import com.optimize.elykia.sale.domain.ClientReliquat;
import com.optimize.elykia.sale.domain.CreditPurpose;
import com.optimize.elykia.sale.domain.CreditTimeline;
import com.optimize.elykia.sale.domain.Order;
import com.optimize.elykia.sale.domain.RecoverySource;
import com.optimize.elykia.sale.web.dto.DistributeArticleDto;
import com.optimize.elykia.sale.web.dto.OrderDto;
import com.optimize.elykia.sale.web.dto.OrderItemDto;
import com.optimize.elykia.tontine.application.TontineDeliveryService;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.elykia.tontine.application.TontineSocietyShareAdjustmentService;
import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineMemberUpdateScope;
import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentSource;
import com.optimize.elykia.tontine.web.dto.AdjustTontineSocietyShareDto;
import com.optimize.elykia.tontine.web.dto.CreateDeliveryDto;
import com.optimize.elykia.tontine.web.dto.DeliveryItemDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberDto;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import jakarta.persistence.EntityManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.Collection;
import java.util.UUID;

/**
 * Moteur de push batch idempotent du Mobile Sync Engine v2 ({@code POST /api/v2/mobile/sync/push}).
 *
 * <ul>
 *   <li>Chaque mutation s'exécute dans sa propre transaction {@code REQUIRES_NEW} : un refus métier
 *       sur une mutation n'annule pas le reste du lot.</li>
 *   <li>Idempotence absolue via {@code mobile_mutation_receipt(mutation_id)} + {@code UNIQUE(sync_uid)}.</li>
 *   <li>Résolution des relations parent/enfant directement par {@code sync_uid} (zéro {@code id_mappings}).</li>
 *   <li>Merge automatique par champ sur {@code CLIENT.UPDATE_INFO} avec priorité serveur sur collision.</li>
 *   <li>Prise en charge unifiée des mutations du Chef de Recouvrement (RM — Lot 5).</li>
 * </ul>
 */
@Slf4j
@Service
public class MobileSyncPushService {

    private static final Set<String> CLIENT_MERGEABLE_FIELDS = Set.of(
            "firstname", "lastname", "address", "phone", "cardID", "cardType",
            "dateOfBirth", "contactPersonName", "contactPersonPhone", "contactPersonAddress",
            "quarter", "occupation", "latitude", "longitude", "mll"
    );

    private final TransactionTemplate requiresNewTx;
    private final EntityManager entityManager;
    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    private final SyncUidResolver uidResolver;
    private final MobileSyncEventRepository eventRepository;
    private final MobileSyncHydratorService hydratorService;

    private final LocalityService localityService;
    private final ClientService clientService;
    private final ClientRenewalService clientRenewalService;
    private final ClientRepository clientRepository;
    private final AccountService accountService;
    private final CreditSaleService creditSaleService;
    private final CreditRecoveryUseCase creditRecoveryUseCase;
    private final OrderService orderService;
    private final ClientReliquatService clientReliquatService;
    private final TontineService tontineService;
    private final TontineDeliveryService tontineDeliveryService;
    private final TontineSocietyShareAdjustmentService societyShareAdjustmentService;
    private final com.optimize.elykia.tontine.application.TontineCollectionCancelRequestService cancelRequestService;
    private final RmMobileSyncPushHandler rmPushHandler;
    private final SaleSyncFailureRecorder saleSyncFailures;

    private com.optimize.elykia.tontine.application.TontinePackChoiceAccessService packChoiceAccessService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setPackChoiceAccessService(
            com.optimize.elykia.tontine.application.TontinePackChoiceAccessService packChoiceAccessService) {
        this.packChoiceAccessService = packChoiceAccessService;
    }

    public MobileSyncPushService(
            PlatformTransactionManager transactionManager,
            EntityManager entityManager,
            JdbcClient jdbc,
            ObjectMapper objectMapper,
            Clock clock,
            SyncUidResolver uidResolver,
            MobileSyncEventRepository eventRepository,
            MobileSyncHydratorService hydratorService,
            LocalityService localityService,
            ClientService clientService,
            ClientRenewalService clientRenewalService,
            ClientRepository clientRepository,
            AccountService accountService,
            CreditSaleService creditSaleService,
            CreditRecoveryUseCase creditRecoveryUseCase,
            OrderService orderService,
            ClientReliquatService clientReliquatService,
            TontineService tontineService,
            TontineDeliveryService tontineDeliveryService,
            TontineSocietyShareAdjustmentService societyShareAdjustmentService,
            com.optimize.elykia.tontine.application.TontineCollectionCancelRequestService cancelRequestService,
            RmMobileSyncPushHandler rmPushHandler,
            SaleSyncFailureRecorder saleSyncFailures
    ) {
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.entityManager = entityManager;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.uidResolver = uidResolver;
        this.eventRepository = eventRepository;
        this.hydratorService = hydratorService;
        this.localityService = localityService;
        this.clientService = clientService;
        this.clientRenewalService = clientRenewalService;
        this.clientRepository = clientRepository;
        this.accountService = accountService;
        this.creditSaleService = creditSaleService;
        this.creditRecoveryUseCase = creditRecoveryUseCase;
        this.orderService = orderService;
        this.clientReliquatService = clientReliquatService;
        this.tontineService = tontineService;
        this.tontineDeliveryService = tontineDeliveryService;
        this.societyShareAdjustmentService = societyShareAdjustmentService;
        this.cancelRequestService = cancelRequestService;
        this.rmPushHandler = rmPushHandler;
        this.saleSyncFailures = saleSyncFailures;
    }

    public PushResponse push(PushRequest request, String commercialUsername, Long agencyId) {
        boolean agencyOwned = false;
        if (com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId() == null && agencyId != null) {
            com.optimize.common.securities.security.agency.AgencyContext.setCurrentAgencyId(agencyId);
            agencyOwned = true;
        }
        try {
            List<MutationItem> mutations = request.mutations() != null ? request.mutations() : List.of();
            List<MutationResult> results = new ArrayList<>(mutations.size());

            for (MutationItem item : mutations) {
                MutationResult outcome = executeSingleMutation(item, request.syncConsentCode(), commercialUsername, agencyId);
                results.add(outcome);
                recordRefusedSale(item, outcome, commercialUsername, agencyId);
            }

            long latestCursor = eventRepository.getSafeLatestCursor();
            return new PushResponse(Instant.now(clock), latestCursor, results);
        } finally {
            if (agencyOwned) {
                com.optimize.common.securities.security.agency.AgencyContext.clear();
            }
        }
    }

    /** Une vente refusée reste sur le téléphone : l'agence la voit dans l'historique des échecs. */
    private void recordRefusedSale(MutationItem item, MutationResult outcome, String commercialUsername, Long agencyId) {
        if (!"REJECTED".equals(outcome.status())
                || SyncEntityType.fromCode(item.aggregateType()).orElse(null) != SyncEntityType.DISTRIBUTION) {
            return;
        }
        Object reference = item.payload() == null ? null : item.payload().get("reference");
        try {
            saleSyncFailures.record(
                    agencyId,
                    commercialUsername,
                    nonBlank(reference == null ? null : reference.toString(), String.valueOf(item.aggregateUid())),
                    outcome.errorMessage(),
                    "/api/v2/mobile/sync/push");
        } catch (RuntimeException exception) {
            log.warn("Historique de synchro non écrit : {}", exception.getMessage());
        }
    }

    /**
     * Upload découplé de médias (photos profil/CNI client) identifiés par {@code clientUid}.
     */
    public MutationResult pushClientMedia(
            UUID mutationId,
            UUID clientUid,
            String profilPhoto,
            String cardPhoto,
            String cardType,
            String cardNumber,
            String commercialUsername,
            Long agencyId
    ) {
        return requiresNewTx.execute(status -> {
            var existing = checkIdempotentReceipt(mutationId, commercialUsername, agencyId);
            if (existing.isPresent()) {
                return existing.get();
            }
            try {
                Long clientId = requireServerId(SyncEntityType.CLIENT, clientUid, "Client introuvable pour sync_uid=" + clientUid);
                clientService.updateClientPhoto(new UpdatePhotoDto(clientId, profilPhoto, cardPhoto, cardType, cardNumber));
                entityManager.flush();
                long seq = uidResolver.latestSeqForEntity(SyncEntityType.CLIENT, clientId);
                SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.CLIENT, clientUid, seq, commercialUsername, agencyId);
                MutationResult result = MutationResult.applied(mutationId, clientUid, clientId, seq, canonical, List.of("profilPhoto", "cardPhoto"), List.of());
                persistReceipt(result, commercialUsername, SyncEntityType.CLIENT.name());
                return result;
            } catch (Exception ex) {
                status.setRollbackOnly();
                return classifyError(mutationId, clientUid, SyncEntityType.CLIENT, Map.of(), ex);
            }
        });
    }

    private MutationResult executeSingleMutation(
            MutationItem item,
            String syncConsentCode,
            String commercialUsername,
            Long agencyId
    ) {
        return requiresNewTx.execute(status -> {
            var existingReceipt = checkIdempotentReceipt(item.mutationId(), commercialUsername, agencyId);
            if (existingReceipt.isPresent()) {
                return existingReceipt.get();
            }

            Map<String, Object> payload = item.payload() != null ? item.payload() : Map.of();
            String previousAttempt = com.optimize.elykia.client.service.LocalRenewalAttemptContext.get();
            String payloadAttempt = payload.get("localRenewalAttemptId") != null
                    ? payload.get("localRenewalAttemptId").toString().trim()
                    : null;
            if (payloadAttempt != null && !payloadAttempt.isBlank()) {
                com.optimize.elykia.client.service.LocalRenewalAttemptContext.set(payloadAttempt);
            }
            try {
                if (rmPushHandler != null && rmPushHandler.supports(item.aggregateType())) {
                    String rmType = item.aggregateType().trim().toUpperCase(Locale.ROOT);
                    try {
                        MutationResult result = rmPushHandler.handle(item, payload, commercialUsername);
                        persistReceipt(result, commercialUsername, rmType);
                        return result;
                    } catch (Exception ex) {
                        log.warn("[MobileSyncPush] RM mutation {} ({}:{} op={}) failed: {}",
                                item.mutationId(), rmType, item.aggregateUid(), item.operation(), ex.getMessage());
                        status.setRollbackOnly();
                        return classifyError(item.mutationId(), item.aggregateUid(), null, payload, ex);
                    }
                }

                Optional<SyncEntityType> typeOpt = SyncEntityType.fromCode(item.aggregateType());
                if (typeOpt.isEmpty()) {
                    return MutationResult.rejected(
                            item.mutationId(), item.aggregateUid(), "UNKNOWN_AGGREGATE_TYPE",
                            "Type d'entité non supporté : " + item.aggregateType(), null
                    );
                }
                SyncEntityType entityType = typeOpt.get();

                try {
                    MutationResult result = dispatch(entityType, item, payload, syncConsentCode, commercialUsername, agencyId);
                    persistReceipt(result, commercialUsername, entityType.name());
                    return result;
                } catch (Exception ex) {
                    log.warn("[MobileSyncPush] Mutation {} ({}:{} op={}) failed: {}",
                            item.mutationId(), entityType, item.aggregateUid(), item.operation(), ex.getMessage());
                    status.setRollbackOnly();
                    return classifyError(item.mutationId(), item.aggregateUid(), entityType, payload, ex);
                }
            } finally {
                if (previousAttempt != null && !previousAttempt.isBlank()) {
                    com.optimize.elykia.client.service.LocalRenewalAttemptContext.set(previousAttempt);
                } else {
                    com.optimize.elykia.client.service.LocalRenewalAttemptContext.clear();
                }
            }
        });
    }

    private MutationResult dispatch(
            SyncEntityType entityType,
            MutationItem item,
            Map<String, Object> payload,
            String syncConsentCode,
            String commercialUsername,
            Long agencyId
    ) {
        String op = item.operation().trim().toUpperCase(Locale.ROOT);
        return switch (entityType) {
            case LOCALITY -> handleLocality(item, op, payload, commercialUsername, agencyId);
            case CLIENT -> handleClient(item, op, payload, commercialUsername, agencyId);
            case ACCOUNT -> handleAccount(item, op, payload, commercialUsername, agencyId);
            case ORDER -> handleOrder(item, op, payload, syncConsentCode, commercialUsername, agencyId);
            case DISTRIBUTION -> handleDistribution(item, op, payload, syncConsentCode, commercialUsername, agencyId);
            case RECOVERY -> handleRecovery(item, op, payload, syncConsentCode, commercialUsername, agencyId);
            case RELIQUAT -> handleReliquat(item, op, payload, commercialUsername, agencyId);
            case TONTINE_MEMBER -> handleTontineMember(item, op, payload, syncConsentCode, commercialUsername, agencyId);
            case TONTINE_COLLECTION -> handleTontineCollection(item, op, payload, syncConsentCode, commercialUsername, agencyId);
            case TONTINE_COLLECTION_CANCEL_REQUEST -> handleTontineCollectionCancelRequest(item, op, payload, commercialUsername, agencyId);
            case TONTINE_DELIVERY -> handleTontineDelivery(item, op, payload, syncConsentCode, commercialUsername, agencyId);
            default -> throw new CustomValidationException("Opération push non supportée pour " + entityType);
        };
    }

    // ------------------------------------------------------------------------
    // Handlers métier par agrégat
    // ------------------------------------------------------------------------

    private MutationResult handleLocality(
            MutationItem item, String op, Map<String, Object> payload, String commercialUsername, Long agencyId
    ) {
        if (!"CREATE".equals(op)) {
            throw new CustomValidationException("Opération localité non supportée : " + op);
        }
        String name = str(payload, "name");
        if (name == null || name.isBlank()) {
            throw new CustomValidationException("Le nom de la localité est obligatoire.");
        }
        // Dédoublonnage naturel par nom normalisé : si elle existe déjà, on enregistre un alias transparent
        Optional<Map<String, Object>> existing = jdbc.sql("""
                SELECT id, sync_uid FROM public.locality
                WHERE lower(trim(name)) = lower(trim(:name))
                  AND upper(COALESCE(visibility, 'ENABLED')) <> 'DELETED'
                LIMIT 1
                """)
                .param("name", name)
                .query((rs, rowNum) -> Map.<String, Object>of(
                        "id", rs.getLong("id"),
                        "sync_uid", rs.getObject("sync_uid", UUID.class)
                ))
                .optional();

        if (existing.isPresent()) {
            Long serverId = (Long) existing.get().get("id");
            UUID canonicalUid = (UUID) existing.get().get("sync_uid");
            uidResolver.registerAlias(item.aggregateUid(), SyncEntityType.LOCALITY, canonicalUid);
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.LOCALITY, serverId);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.LOCALITY, canonicalUid, seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), canonicalUid, serverId, seq, canonical, List.of(), List.of());
        }

        LocalityDto dto = new LocalityDto();
        dto.setName(name.trim());
        Locality created = localityService.createLocality(dto);
        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.LOCALITY, created.getId(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.LOCALITY, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), created.getId(), seq, canonical, List.of(), List.of());
    }

    private MutationResult handleClient(
            MutationItem item, String op, Map<String, Object> payload, String commercialUsername, Long agencyId
    ) {
        return switch (op) {
            case "CREATE" -> handleCreateClient(item, payload, commercialUsername, agencyId);
            case "UPDATE_INFO" -> handleUpdateClientInfoWithMerge(item, payload, commercialUsername, agencyId);
            case "UPDATE_LOCATION" -> handleUpdateClientLocation(item, payload, commercialUsername, agencyId);
            case "RENEW" -> handleRenewClient(item, payload, commercialUsername, agencyId);
            default -> throw new CustomValidationException("Opération client non supportée : " + op);
        };
    }

    private MutationResult handleCreateClient(
            MutationItem item, Map<String, Object> payload, String commercialUsername, Long agencyId
    ) {
        // Si le sync_uid existe déjà (retry réseau après commit sans reçu), idempotence immédiate
        Optional<Long> alreadyByUid = uidResolver.resolveServerId(SyncEntityType.CLIENT, item.aggregateUid());
        if (alreadyByUid.isPresent()) {
            Long id = alreadyByUid.get();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.CLIENT, id);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.CLIENT, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), id, seq, canonical, List.of(), List.of());
        }

        ClientDto dto = new ClientDto();
        dto.setFirstname(str(payload, "firstname"));
        dto.setLastname(str(payload, "lastname"));
        dto.setAddress(str(payload, "address"));
        dto.setPhone(str(payload, "phone"));
        dto.setCardID(str(payload, "cardID"));
        dto.setCardType(str(payload, "cardType"));
        dto.setDateOfBirth(parseLocalDate(str(payload, "dateOfBirth")));
        dto.setContactPersonName(str(payload, "contactPersonName"));
        dto.setContactPersonPhone(str(payload, "contactPersonPhone"));
        dto.setContactPersonAddress(str(payload, "contactPersonAddress"));
        dto.setCollector(commercialUsername);
        dto.setTontineCollector(nonBlank(str(payload, "tontineCollector"), commercialUsername));
        dto.setQuarter(str(payload, "quarter"));
        dto.setOccupation(str(payload, "occupation"));
        dto.setClientType(parseEnum(str(payload, "clientType"), ClientType.class, ClientType.CLIENT));
        dto.setLatitude(dbl(payload, "latitude"));
        dto.setLongitude(dbl(payload, "longitude"));
        dto.setMll(str(payload, "mll"));
        dto.setProfilPhoto(str(payload, "profilPhoto"));
        dto.setIDDoc(str(payload, "cardPhoto"));
        dto.setPhoneVerifiedWithClient(bool(payload, "phoneVerifiedWithClient"));
        dto.setCapturedByPreviousVersion(Boolean.TRUE.equals(bool(payload, "capturedByPreviousVersion")));
        dto.setCapturedAt(parseLocalDateTime(str(payload, "capturedAt")));
        dto.setSource(ClientChangeSource.MOBILE);

        var created = clientService.addClient(dto);
        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.CLIENT, created.id(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.CLIENT, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), created.id(), seq, canonical, List.of(), List.of());
    }

    /**
     * Merge automatique par champ avec priorité serveur sur collision :
     * - Les champs modifiés sur le mobile ({@code dirtyFields}) et NON touchés sur le serveur
     *   depuis {@code baseServerSeq} sont appliqués intégralement (aucun écrasement du travail local).
     * - Si un champ de {@code dirtyFields} a aussi été modifié sur le serveur depuis {@code baseServerSeq}
     *   (détecté via {@code client_field_change_history} + {@code mobile_sync_event}), la valeur serveur
     *   l'emporte et le champ est retourné dans {@code serverOverriddenFields}.
     */
    private MutationResult handleUpdateClientInfoWithMerge(
            MutationItem item, Map<String, Object> payload, String commercialUsername, Long agencyId
    ) {
        Long clientId = requireServerId(SyncEntityType.CLIENT, item.aggregateUid(), "Client introuvable pour sync_uid=" + item.aggregateUid());
        Client current = clientRepository.findById(clientId)
                .orElseThrow(() -> new ResourceNotFoundException("Client introuvable : " + clientId));

        Set<String> requestedDirty = new LinkedHashSet<>();
        if (item.dirtyFields() != null && !item.dirtyFields().isEmpty()) {
            for (String f : item.dirtyFields()) {
                if (CLIENT_MERGEABLE_FIELDS.contains(f)) {
                    requestedDirty.add(f);
                }
            }
        } else {
            for (String k : payload.keySet()) {
                if (CLIENT_MERGEABLE_FIELDS.contains(k)) {
                    requestedDirty.add(k);
                }
            }
        }

        // Détermine les champs modifiés côté serveur depuis baseServerSeq
        Set<String> serverTouchedFields = findServerTouchedClientFieldsSince(clientId, item.baseServerSeq());

        List<String> mergedFields = new ArrayList<>();
        List<String> serverOverriddenFields = new ArrayList<>();

        Map<String, Object> effective = new LinkedHashMap<>();
        effective.put("firstname", current.getFirstname());
        effective.put("lastname", current.getLastname());
        effective.put("address", current.getAddress());
        effective.put("phone", current.getPhone());
        effective.put("cardID", current.getCardID());
        effective.put("cardType", current.getCardType());
        effective.put("dateOfBirth", current.getDateOfBirth());
        effective.put("contactPersonName", current.getContactPersonName());
        effective.put("contactPersonPhone", current.getContactPersonPhone());
        effective.put("contactPersonAddress", current.getContactPersonAddress());
        effective.put("quarter", current.getQuarter());
        effective.put("occupation", current.getOccupation());
        effective.put("latitude", current.getLatitude());
        effective.put("longitude", current.getLongitude());
        effective.put("mll", current.getMll());

        for (String field : requestedDirty) {
            Object incomingVal = "dateOfBirth".equals(field)
                    ? parseLocalDate(str(payload, field))
                    : ("latitude".equals(field) || "longitude".equals(field) ? dbl(payload, field) : payload.get(field));
            Object currentVal = effective.get(field);

            if (Objects.equals(incomingVal, currentVal)) {
                continue;
            }
            if (serverTouchedFields.contains(field)) {
                // Collision sur le même champ -> priorité serveur
                serverOverriddenFields.add(field);
            } else {
                // Champ non touché sur le serveur -> modification locale conservée et appliquée !
                effective.put(field, incomingVal);
                mergedFields.add(field);
            }
        }

        if (!mergedFields.isEmpty()) {
            ClientInfoUpdateDto updateDto = new ClientInfoUpdateDto(
                    clientId,
                    (String) effective.get("firstname"),
                    (String) effective.get("lastname"),
                    nonBlank((String) effective.get("address"), current.getAddress()),
                    nonBlank((String) effective.get("phone"), current.getPhone()),
                    nonBlank((String) effective.get("cardID"), current.getCardID()),
                    nonBlank((String) effective.get("cardType"), current.getCardType()),
                    (LocalDate) effective.get("dateOfBirth"),
                    (String) effective.get("contactPersonName"),
                    (String) effective.get("contactPersonPhone"),
                    (String) effective.get("contactPersonAddress"),
                    nonBlank((String) effective.get("quarter"), current.getQuarter()),
                    nonBlank((String) effective.get("occupation"), current.getOccupation()),
                    (Double) effective.get("latitude"),
                    (Double) effective.get("longitude"),
                    (String) effective.get("mll"),
                    mergedFields.contains("firstname") || mergedFields.contains("lastname"),
                    bool(payload, "phoneVerifiedWithClient"),
                    Boolean.FALSE,
                    parseLocalDateTime(str(payload, "capturedAt")),
                    ClientChangeSource.MOBILE
            );
            clientService.updateClientInfo(updateDto);
            entityManager.flush();
        }

        long seq = uidResolver.latestSeqForEntity(SyncEntityType.CLIENT, clientId);
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.CLIENT, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(
                item.mutationId(), item.aggregateUid(), clientId, seq, canonical, mergedFields, serverOverriddenFields
        );
    }

    private Set<String> findServerTouchedClientFieldsSince(Long clientId, Long baseServerSeq) {
        if (baseServerSeq == null || baseServerSeq <= 0) {
            return Set.of();
        }
        Optional<Instant> baseEventTime = jdbc.sql("""
                SELECT occurred_at
                FROM public.mobile_sync_event
                WHERE seq = :baseSeq
                """)
                .param("baseSeq", baseServerSeq)
                .query((rs, rowNum) -> rs.getTimestamp("occurred_at").toInstant())
                .optional();

        // Vérifie si le client a eu des événements serveur après baseServerSeq
        boolean movedOnServer = jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM public.mobile_sync_event
                    WHERE entity_type = 'CLIENT'
                      AND entity_id = :clientId
                      AND seq > :baseSeq
                )
                """)
                .param("clientId", clientId.toString())
                .param("baseSeq", baseServerSeq)
                .query(Boolean.class)
                .single();

        if (!movedOnServer) {
            return Set.of();
        }

        if (baseEventTime.isEmpty()) {
            return Set.of();
        }

        List<String> fields = jdbc.sql("""
                SELECT DISTINCT field_name
                FROM public.client_field_change_history
                WHERE client_id = :clientId
                  AND changed_at > :since
                """)
                .param("clientId", clientId)
                .param("since", java.sql.Timestamp.from(baseEventTime.get()))
                .query(String.class)
                .list();

        Set<String> touched = new HashSet<>();
        for (String raw : fields) {
            if (raw != null) {
                touched.add(normalizeClientFieldName(raw));
            }
        }
        return touched;
    }

    private static String normalizeClientFieldName(String raw) {
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "card_id", "cardid" -> "cardID";
            case "card_type", "cardtype" -> "cardType";
            case "date_of_birth", "dateofbirth" -> "dateOfBirth";
            case "contact_person_name", "contactpersonname" -> "contactPersonName";
            case "contact_person_phone", "contactpersonphone" -> "contactPersonPhone";
            case "contact_person_address", "contactpersonaddress" -> "contactPersonAddress";
            default -> raw.trim();
        };
    }

    private MutationResult handleUpdateClientLocation(
            MutationItem item, Map<String, Object> payload, String commercialUsername, Long agencyId
    ) {
        Long clientId = requireServerId(SyncEntityType.CLIENT, item.aggregateUid(), "Client introuvable pour sync_uid=" + item.aggregateUid());
        Double lat = dbl(payload, "latitude");
        Double lng = dbl(payload, "longitude");
        clientService.updateClientLocation(new LocationUpdate(clientId, lat, lng));
        entityManager.flush();
        long seq = uidResolver.latestSeqForEntity(SyncEntityType.CLIENT, clientId);
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.CLIENT, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), clientId, seq, canonical, List.of("latitude", "longitude"), List.of());
    }

    private MutationResult handleRenewClient(
            MutationItem item, Map<String, Object> payload, String commercialUsername, Long agencyId
    ) {
        Long clientId = requireServerId(SyncEntityType.CLIENT, item.aggregateUid(), "Client introuvable pour sync_uid=" + item.aggregateUid());
        ClientRenewRequestDto dto = new ClientRenewRequestDto(
                str(payload, "firstname"),
                str(payload, "lastname"),
                str(payload, "address"),
                str(payload, "phone"),
                str(payload, "cardID"),
                str(payload, "cardType"),
                parseLocalDate(str(payload, "dateOfBirth")),
                str(payload, "quarter"),
                str(payload, "occupation"),
                str(payload, "contactPersonName"),
                str(payload, "contactPersonPhone"),
                str(payload, "contactPersonAddress"),
                dbl(payload, "latitude"),
                dbl(payload, "longitude"),
                str(payload, "mll"),
                commercialUsername,
                str(payload, "tontineCollector"),
                Boolean.TRUE.equals(bool(payload, "phoneVerifiedWithClient")),
                str(payload, "profilPhoto"),
                str(payload, "cardPhoto"),
                parseLocalDateTime(str(payload, "capturedAt")),
                ClientChangeSource.MOBILE
        );
        clientRenewalService.renew(clientId, dto);
        entityManager.flush();
        long seq = uidResolver.latestSeqForEntity(SyncEntityType.CLIENT, clientId);
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.CLIENT, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), clientId, seq, canonical, List.of(), List.of());
    }

    private MutationResult handleAccount(
            MutationItem item, String op, Map<String, Object> payload, String commercialUsername, Long agencyId
    ) {
        UUID clientUid = requireUuid(payload, "clientUid");
        Long clientId = requireServerId(SyncEntityType.CLIENT, clientUid, "Client parent introuvable pour compte");

        AccountDto dto = new AccountDto();
        dto.setClientId(clientId);
        dto.setAccountNumber(str(payload, "accountNumber"));
        Double balance = dbl(payload, "accountBalance");
        dto.setAccountBalance(balance != null ? balance : 0.0);
        dto.setStatus(parseEnum(str(payload, "status"), AccountStatus.class, AccountStatus.ACTIF));

        if ("UPDATE".equals(op)) {
            Long accountId = requireServerId(SyncEntityType.ACCOUNT, item.aggregateUid(), "Compte introuvable");
            accountService.updateAccount(dto, accountId);
            entityManager.flush();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.ACCOUNT, accountId);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.ACCOUNT, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), accountId, seq, canonical, List.of(), List.of());
        }

        // CREATE : si le client a déjà un compte en agence, on adopte son sync_uid canonique via alias
        Optional<Map<String, Object>> existingForClient = jdbc.sql("""
                SELECT id, sync_uid FROM public.account
                WHERE client_id = :clientId AND upper(COALESCE(visibility, 'ENABLED')) <> 'DELETED'
                LIMIT 1
                """)
                .param("clientId", clientId)
                .query((rs, rowNum) -> Map.<String, Object>of(
                        "id", rs.getLong("id"),
                        "sync_uid", rs.getObject("sync_uid", UUID.class)
                ))
                .optional();

        if (existingForClient.isPresent()) {
            Long existingId = (Long) existingForClient.get().get("id");
            UUID canonicalUid = (UUID) existingForClient.get().get("sync_uid");
            uidResolver.registerAlias(item.aggregateUid(), SyncEntityType.ACCOUNT, canonicalUid);
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.ACCOUNT, existingId);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.ACCOUNT, canonicalUid, seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), canonicalUid, existingId, seq, canonical, List.of(), List.of());
        }

        // Comme la version en production (accounts/sync) : le compte du terrain est actif, la vente peut suivre.
        AccountCommandResult created = accountService.syncAccountResult(dto);
        entityManager.flush();
        Long accountId = created.account().id();
        long seq = uidResolver.bindSyncUid(SyncEntityType.ACCOUNT, accountId, item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.ACCOUNT, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), accountId, seq, canonical, List.of(), List.of());
    }

    @SuppressWarnings("unchecked")
    private MutationResult handleOrder(
            MutationItem item, String op, Map<String, Object> payload, String syncConsentCode,
            String commercialUsername, Long agencyId
    ) {
        if (!"CREATE".equals(op)) {
            throw new CustomValidationException("Opération commande non supportée : " + op);
        }
        Optional<Long> alreadyByUid = uidResolver.resolveServerId(SyncEntityType.ORDER, item.aggregateUid());
        if (alreadyByUid.isPresent()) {
            Long id = alreadyByUid.get();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.ORDER, id);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.ORDER, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), id, seq, canonical, List.of(), List.of());
        }
        UUID clientUid = requireUuid(payload, "clientUid");
        Long clientId = requireServerId(SyncEntityType.CLIENT, clientUid, "Client parent introuvable pour commande");

        OrderDto dto = new OrderDto();
        dto.setClientId(clientId);
        dto.setCreditPurpose(parseEnum(str(payload, "creditPurpose"), CreditPurpose.class, CreditPurpose.PERSONAL));
        dto.setOperationConsentCode(item.operationConsentCode() != null ? item.operationConsentCode() : str(payload, "operationConsentCode"));
        dto.setConfirmedAmount(dbl(payload, "confirmedAmount"));
        dto.setSyncConsentCode(syncConsentCode);

        Set<OrderItemDto> orderItems = new LinkedHashSet<>();
        List<Map<String, Object>> rawItems = (List<Map<String, Object>>) payload.get("items");
        if (rawItems != null) {
            for (Map<String, Object> ri : rawItems) {
                OrderItemDto oi = new OrderItemDto();
                oi.setArticleId(resolveArticleId(ri));
                oi.setQuantity(integer(ri, "quantity"));
                oi.setSubstitutedFromArticleId(resolveOptionalArticleId(ri, "substitutedFromArticleUid", "substitutedFromArticleId"));
                orderItems.add(oi);
            }
        }
        dto.setItems(orderItems);

        Order created = orderService.createOrder(dto);
        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.ORDER, created.getId(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.ORDER, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), created.getId(), seq, canonical, List.of(), List.of());
    }

    @SuppressWarnings("unchecked")
    private MutationResult handleDistribution(
            MutationItem item, String op, Map<String, Object> payload, String syncConsentCode,
            String commercialUsername, Long agencyId
    ) {
        if (!"CREATE".equals(op)) {
            throw new CustomValidationException("Opération distribution non supportée : " + op);
        }
        Optional<Long> alreadyByUid = uidResolver.resolveServerId(SyncEntityType.DISTRIBUTION, item.aggregateUid());
        if (alreadyByUid.isPresent()) {
            Long id = alreadyByUid.get();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.DISTRIBUTION, id);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.DISTRIBUTION, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), id, seq, canonical, List.of(), List.of());
        }

        UUID clientUid = requireUuid(payload, "clientUid");
        Long clientId = requireServerId(SyncEntityType.CLIENT, clientUid, "Client parent introuvable pour distribution");

        if (nonBlank(str(payload, "orderUid"), null) != null) {
            return sellOrder(item, payload, syncConsentCode, commercialUsername, agencyId, clientId);
        }

        DistributeArticleDto dto = new DistributeArticleDto();
        dto.setClientId(clientId);
        dto.setAdvance(dblOrZero(payload, "advance"));
        dto.setDailyStake(dblOrZero(payload, "dailyPayment"));
        dto.setStartDate(parseLocalDate(str(payload, "startDate")));
        dto.setEndDate(parseLocalDate(str(payload, "endDate")));
        dto.setTotalAmount(dblOrZero(payload, "totalAmount"));
        dto.setTotalAmountPaid(dblOrZero(payload, "paidAmount"));
        dto.setTotalAmountRemaining(dblOrZero(payload, "remainingAmount"));
        dto.setMobile(Boolean.TRUE);
        dto.setReference(nonBlank(str(payload, "reference"), item.aggregateUid().toString()));
        dto.setConfirmedAmount(dbl(payload, "confirmedAmount"));
        dto.setOperationConsentCode(item.operationConsentCode() != null ? item.operationConsentCode() : str(payload, "operationConsentCode"));
        dto.setSyncConsentCode(syncConsentCode);
        dto.setCreditPurpose(parseEnum(str(payload, "creditPurpose"), CreditPurpose.class, CreditPurpose.PERSONAL));

        StockEntryDto stockEntryDto = new StockEntryDto();
        Set<StockEntry> entries = new LinkedHashSet<>();
        List<Map<String, Object>> rawItems = (List<Map<String, Object>>) payload.get("items");
        if (rawItems != null) {
            for (Map<String, Object> ri : rawItems) {
                StockEntry se = new StockEntry();
                se.setArticleId(resolveArticleId(ri));
                se.setQuantity(integer(ri, "quantity"));
                se.setUnitPrice(dbl(ri, "unitPrice"));
                se.setSubstitutedFromArticleId(resolveOptionalArticleId(ri, "substitutedFromArticleUid", "substitutedFromArticleId"));
                entries.add(se);
            }
        }
        stockEntryDto.setArticleEntries(entries);
        dto.setArticles(stockEntryDto);

        var created = creditSaleService.distributeArticlesV2(dto);
        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.DISTRIBUTION, created.id(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.DISTRIBUTION, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), created.id(), seq, canonical, List.of(), List.of());
    }

    /**
     * Vente d'une commande acceptée : mêmes règles que le bouton « Vendre » du web. Les lignes et les
     * prix viennent de la commande et du stock du commercial ; le total imprimé sur le téléphone doit
     * correspondre, sinon rien n'est enregistré.
     */
    private MutationResult sellOrder(
            MutationItem item, Map<String, Object> payload, String syncConsentCode,
            String commercialUsername, Long agencyId, Long clientId
    ) {
        Long orderId = requireServerId(SyncEntityType.ORDER, requireUuid(payload, "orderUid"),
                "Commande introuvable pour la vente");
        Order order = orderService.getById(orderId);
        if (order.getClient() == null || !clientId.equals(order.getClient().getId())) {
            throw new CustomValidationException("La commande n'appartient pas à ce client.");
        }

        OrderSaleTrace trace = new OrderSaleTrace(
                nonBlank(str(payload, "reference"), item.aggregateUid().toString()),
                dbl(payload, "confirmedAmount"),
                item.operationConsentCode() != null ? item.operationConsentCode() : str(payload, "operationConsentCode"),
                syncConsentCode);
        Credit credit;
        try {
            credit = orderService.soldOrder(orderId, trace);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new CustomValidationException(ex.getMessage());
        }

        Double printed = dbl(payload, "totalAmount");
        if (printed != null && credit.getTotalAmount() != null && Math.abs(printed - credit.getTotalAmount()) > 0.5) {
            throw new CustomValidationException(String.format(
                    "Le total de la vente (%,.0f F) ne correspond pas au prix du stock (%,.0f F). "
                            + "Synchronisez le stock du téléphone puis refaites la vente.",
                    printed, credit.getTotalAmount()));
        }

        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.DISTRIBUTION, credit.getId(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.DISTRIBUTION, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), credit.getId(), seq, canonical, List.of(), List.of());
    }

    private MutationResult handleRecovery(
            MutationItem item, String op, Map<String, Object> payload, String syncConsentCode,
            String commercialUsername, Long agencyId
    ) {
        if (!"CREATE".equals(op)) {
            throw new CustomValidationException("Opération recouvrement non supportée : " + op);
        }
        Optional<Long> alreadyByUid = uidResolver.resolveServerId(SyncEntityType.RECOVERY, item.aggregateUid());
        if (alreadyByUid.isPresent()) {
            Long id = alreadyByUid.get();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.RECOVERY, id);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.RECOVERY, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), id, seq, canonical, List.of(), List.of());
        }

        UUID distUid = requireUuid(payload, "distributionUid");
        Long creditId = requireServerId(SyncEntityType.DISTRIBUTION, distUid, "Crédit parent introuvable pour recouvrement");

        RecordRecoveryCommand cmd = new RecordRecoveryCommand(
                creditId,
                dbl(payload, "amount"),
                nonBlank(str(payload, "reference"), item.aggregateUid().toString()),
                commercialUsername,
                dblOrZero(payload, "reliquatGeneratedAmount"),
                dblOrZero(payload, "reliquatUsedAmount"),
                item.operationConsentCode() != null ? item.operationConsentCode() : str(payload, "operationConsentCode"),
                dbl(payload, "confirmedAmount"),
                syncConsentCode,
                RecoverySource.MOBILE_SYNC,
                parseLocalDateTime(str(payload, "operationDate"))
        );

        CreditTimeline created = creditRecoveryUseCase.recordRecoveryInCurrentTransaction(cmd);
        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.RECOVERY, created.getId(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.RECOVERY, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), created.getId(), seq, canonical, List.of(), List.of());
    }

    private MutationResult handleReliquat(
            MutationItem item, String op, Map<String, Object> payload, String commercialUsername, Long agencyId
    ) {
        UUID clientUid = requireUuid(payload, "clientUid");
        Long clientId = requireServerId(SyncEntityType.CLIENT, clientUid, "Client parent introuvable pour reliquat");
        Double delta = dbl(payload, "deltaAmount");
        if (delta == null || delta <= 0) {
            throw new CustomValidationException("deltaAmount doit être strictement positif.");
        }
        String recoveryRef = str(payload, "lastRecoveryId");
        LocalDate accountedDate = parseLocalDate(str(payload, "lastAccountedDate"));

        ClientReliquat saved;
        if ("ADD_DELTA".equals(op)) {
            saved = clientReliquatService.addReliquat(clientId, delta, recoveryRef, accountedDate);
        } else if ("CONSUME_DELTA".equals(op)) {
            saved = clientReliquatService.consumeReliquat(clientId, delta, recoveryRef, accountedDate);
        } else {
            throw new CustomValidationException("Opération reliquat non supportée : " + op);
        }
        entityManager.flush();
        UUID canonicalUid = uidResolver.resolveSyncUid(SyncEntityType.RELIQUAT, saved.getId()).orElse(item.aggregateUid());
        uidResolver.registerAlias(item.aggregateUid(), SyncEntityType.RELIQUAT, canonicalUid);
        long seq = uidResolver.latestSeqForEntity(SyncEntityType.RELIQUAT, saved.getId());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.RELIQUAT, canonicalUid, seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), canonicalUid, saved.getId(), seq, canonical, List.of(), List.of());
    }

    private MutationResult handleTontineMember(
            MutationItem item, String op, Map<String, Object> payload, String syncConsentCode,
            String commercialUsername, Long agencyId
    ) {
        if ("ADJUST_SOCIETY_SHARE".equals(op)) {
            Long memberId = requireServerId(SyncEntityType.TONTINE_MEMBER, item.aggregateUid(), "Membre tontine introuvable");
            AdjustTontineSocietyShareDto adj = new AdjustTontineSocietyShareDto();
            adj.setReference(nonBlank(str(payload, "reference"), item.mutationId().toString()));
            adj.setDeclaredSocietyShare(dbl(payload, "declaredSocietyShare"));
            adj.setComment(str(payload, "comment"));
            adj.setSource(parseEnum(str(payload, "source"), TontineSocietyShareAdjustmentSource.class, TontineSocietyShareAdjustmentSource.MOBILE_MEMBER));
            adj.setObservedAt(parseLocalDateTime(str(payload, "observedAt")));
            societyShareAdjustmentService.adjust(memberId, adj);
            entityManager.flush();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_MEMBER, memberId);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_MEMBER, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), memberId, seq, canonical, List.of(), List.of());
        }

        if (!"UPDATE".equals(op)) {
            Optional<Long> alreadyByUid = uidResolver.resolveServerId(SyncEntityType.TONTINE_MEMBER, item.aggregateUid());
            if (alreadyByUid.isPresent()) {
                Long id = alreadyByUid.get();
                long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_MEMBER, id);
                SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_MEMBER, item.aggregateUid(), seq, commercialUsername, agencyId);
                return MutationResult.applied(item.mutationId(), item.aggregateUid(), id, seq, canonical, List.of(), List.of());
            }
        }

        TontineMemberDto dto = new TontineMemberDto();
        if (payload.get("clientUid") != null) {
            dto.setClientId(requireServerId(SyncEntityType.CLIENT, requireUuid(payload, "clientUid"), "Client parent introuvable pour tontine"));
        }
        if (payload.get("tontineSessionUid") != null) {
            dto.setSessionId(requireServerId(SyncEntityType.TONTINE_SESSION, requireUuid(payload, "tontineSessionUid"), "Session tontine introuvable"));
        }
        dto.setFrequency(parseEnum(str(payload, "frequency"), TontineMemberFrequency.class, TontineMemberFrequency.DAILY));
        dto.setAmount(dbl(payload, "amount"));
        dto.setMembershipFeeAmount(dbl(payload, "membershipFeeAmount"));
        dto.setMembershipFeeConfirmed(bool(payload, "membershipFeeConfirmed"));
        dto.setNotes(str(payload, "notes"));
        dto.setUpdateScope(parseEnum(str(payload, "updateScope"), TontineMemberUpdateScope.class, null));
        dto.setOperationConsentCode(item.operationConsentCode() != null ? item.operationConsentCode() : str(payload, "operationConsentCode"));
        dto.setSyncConsentCode(syncConsentCode);
        if (payload.get("tontinePackUid") != null) {
            dto.setTontinePackId(requireServerId(SyncEntityType.TONTINE_PACK, requireUuid(payload, "tontinePackUid"), "Pack tontine introuvable"));
        } else if (payload.get("tontinePackId") != null) {
            dto.setTontinePackId(longVal(payload, "tontinePackId"));
        }

        List<Long> packIds = serverIds(SyncEntityType.TONTINE_PACK, payload.get("tontinePackUids"), "Pack tontine introuvable");
        if (!packIds.isEmpty()) {
            dto.setTontinePackIds(packIds);
        }

        dto.setPackChoices(packChoices(payload));

        // Personnalisation avant commande : seuls les choix changent, l'adhésion n'est pas réécrite.
        if ("UPDATE".equals(op) && Boolean.TRUE.equals(bool(payload, "packChoicesOnly"))) {
            Long memberId = requireServerId(SyncEntityType.TONTINE_MEMBER, item.aggregateUid(), "Membre tontine introuvable");
            Map<Long, List<TontinePackDtos.PackChoiceRequest>> byPack = dto.getPackChoices().stream()
                    .peek(choice -> {
                        if (choice.packId() == null) {
                            throw new CustomValidationException("Un choix d'article n'indique pas son pack.");
                        }
                    })
                    .collect(java.util.stream.Collectors.groupingBy(TontinePackDtos.PackChoiceRequest::packId));
            byPack.forEach((packId, choices) ->
                    packChoiceAccessService.updateByStaff(memberId, packId, choices, agencyId));
            entityManager.flush();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_MEMBER, memberId);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_MEMBER, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), memberId, seq, canonical, List.of(), List.of());
        }

        if ("UPDATE".equals(op)) {
            Long memberId = requireServerId(SyncEntityType.TONTINE_MEMBER, item.aggregateUid(), "Membre tontine introuvable");
            tontineService.updateMember(memberId, dto);
            entityManager.flush();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_MEMBER, memberId);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_MEMBER, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), memberId, seq, canonical, List.of(), List.of());
        }

        var created = tontineService.registerMember(dto);
        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.TONTINE_MEMBER, created.id(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_MEMBER, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), created.id(), seq, canonical, List.of(), List.of());
    }

    /** {@code packChoices[]} : pack (uid ou id serveur), poste et article. */
    private List<TontinePackDtos.PackChoiceRequest> packChoices(Map<String, Object> payload) {
        if (!(payload.get("packChoices") instanceof Collection<?> values)) {
            return List.of();
        }
        List<TontinePackDtos.PackChoiceRequest> choices = new java.util.ArrayList<>();
        for (Object value : values) {
            if (!(value instanceof Map<?, ?> raw)) {
                continue;
            }
            Long packId = raw.get("tontinePackUid") != null
                    ? requireServerId(SyncEntityType.TONTINE_PACK,
                    UUID.fromString(raw.get("tontinePackUid").toString()), "Pack tontine introuvable")
                    : number(raw.get("packId"));
            choices.add(new TontinePackDtos.PackChoiceRequest(
                    packId, number(raw.get("packItemId")), number(raw.get("articleId"))));
        }
        return choices;
    }

    private static Long number(Object value) {
        return value == null ? null : Long.valueOf(new java.math.BigDecimal(value.toString()).longValue());
    }

    private List<Long> serverIds(SyncEntityType type, Object uids, String notFound) {
        if (!(uids instanceof Collection<?> values)) {
            return List.of();
        }
        return values.stream()
                .map(value -> requireServerId(type, UUID.fromString(value.toString()), notFound))
                .toList();
    }

    private MutationResult handleTontineCollection(
            MutationItem item, String op, Map<String, Object> payload, String syncConsentCode,
            String commercialUsername, Long agencyId
    ) {
        if (!"CREATE".equals(op)) {
            throw new CustomValidationException("Opération collecte tontine non supportée : " + op);
        }
        Optional<Long> alreadyByUid = uidResolver.resolveServerId(SyncEntityType.TONTINE_COLLECTION, item.aggregateUid());
        if (alreadyByUid.isPresent()) {
            Long id = alreadyByUid.get();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_COLLECTION, id);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_COLLECTION, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), id, seq, canonical, List.of(), List.of());
        }

        UUID memberUid = requireUuid(payload, "tontineMemberUid");
        Long memberId = requireServerId(SyncEntityType.TONTINE_MEMBER, memberUid, "Membre tontine parent introuvable");

        TontineCollectionDto dto = new TontineCollectionDto();
        dto.setMemberId(memberId);
        dto.setAmount(dbl(payload, "amount"));
        dto.setCoveredPackIds(new LinkedHashSet<>(
                serverIds(SyncEntityType.TONTINE_PACK, payload.get("coveredPackUids"), "Pack tontine introuvable")));
        dto.setIsDeliveryCollection(Boolean.TRUE.equals(bool(payload, "isDeliveryCollection")));
        dto.setDeliveryReference(str(payload, "deliveryReference"));
        dto.setReference(nonBlank(str(payload, "reference"), item.aggregateUid().toString()));
        dto.setNotes(str(payload, "notes"));
        dto.setOperationConsentCode(item.operationConsentCode() != null ? item.operationConsentCode() : str(payload, "operationConsentCode"));
        dto.setConfirmedAmount(dbl(payload, "confirmedAmount"));
        dto.setSyncConsentCode(syncConsentCode);
        // Un téléphone plus ancien n'envoie que la date de saisie : elle vaut date de cotisation et de réception.
        LocalDate capturedOn = parseLocalDate(str(payload, "collectionDate"));
        LocalDate cotisationDate = parseLocalDate(str(payload, "cotisationDate"));
        LocalDate receivedOn = parseLocalDate(str(payload, "receivedOn"));
        dto.setCollectionDate(capturedOn);
        dto.setCotisationDate(cotisationDate != null ? cotisationDate : capturedOn);
        dto.setReceivedOn(receivedOn != null ? receivedOn : capturedOn);
        dto.setOperationDate(parseLocalDateTime(str(payload, "operationDate")));
        dto.setAdvanceToNextMonth(Boolean.TRUE.equals(bool(payload, "advanceToNextMonth")));

        var created = tontineService.recordCollection(dto);
        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.TONTINE_COLLECTION, created.id(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_COLLECTION, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), created.id(), seq, canonical, List.of(), List.of());
    }

    private MutationResult handleTontineCollectionCancelRequest(
            MutationItem item, String op, Map<String, Object> payload,
            String commercialUsername, Long agencyId
    ) {
        if (!"CREATE".equals(op)) {
            throw new CustomValidationException("Opération demande d'annulation non supportée : " + op);
        }
        UUID collectionUid = requireUuid(payload, "collectionUid");
        Long collectionId = requireServerId(
                SyncEntityType.TONTINE_COLLECTION, collectionUid, "Collecte tontine introuvable");
        var created = cancelRequestService.requestCancellation(
                collectionId, str(payload, "reason"), str(payload, "attachmentUrl"));
        entityManager.flush();
        return MutationResult.applied(
                item.mutationId(), item.aggregateUid(), created.getId(), 0L, null, List.of(), List.of());
    }

    @SuppressWarnings("unchecked")
    private MutationResult handleTontineDelivery(
            MutationItem item, String op, Map<String, Object> payload, String syncConsentCode,
            String commercialUsername, Long agencyId
    ) {
        if ("DELIVER".equals(op)) {
            Long deliveryId = requireServerId(SyncEntityType.TONTINE_DELIVERY, item.aggregateUid(), "Livraison tontine introuvable");
            tontineDeliveryService.deliverDelivery(deliveryId);
            entityManager.flush();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_DELIVERY, deliveryId);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_DELIVERY, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), deliveryId, seq, canonical, List.of(), List.of());
        }
        if ("REPLACE_ITEMS".equals(op)) {
            Long deliveryId = requireServerId(SyncEntityType.TONTINE_DELIVERY, item.aggregateUid(), "Livraison tontine introuvable");
            List<DeliveryItemDto> items = mapDeliveryItems((List<Map<String, Object>>) payload.get("items"));
            tontineDeliveryService.replaceItems(deliveryId, items);
            entityManager.flush();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_DELIVERY, deliveryId);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_DELIVERY, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), deliveryId, seq, canonical, List.of(), List.of());
        }

        Optional<Long> alreadyByUid = uidResolver.resolveServerId(SyncEntityType.TONTINE_DELIVERY, item.aggregateUid());
        if (alreadyByUid.isPresent()) {
            Long id = alreadyByUid.get();
            long seq = uidResolver.latestSeqForEntity(SyncEntityType.TONTINE_DELIVERY, id);
            SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_DELIVERY, item.aggregateUid(), seq, commercialUsername, agencyId);
            return MutationResult.applied(item.mutationId(), item.aggregateUid(), id, seq, canonical, List.of(), List.of());
        }

        UUID memberUid = requireUuid(payload, "tontineMemberUid");
        Long memberId = requireServerId(SyncEntityType.TONTINE_MEMBER, memberUid, "Membre tontine parent introuvable");

        CreateDeliveryDto dto = new CreateDeliveryDto();
        dto.setTontineMemberId(memberId);
        dto.setReference(nonBlank(str(payload, "reference"), item.aggregateUid().toString()));
        dto.setAuthenticityCode(str(payload, "authenticityCode"));
        dto.setRequestDate(parseLocalDateTime(str(payload, "requestDate")));
        dto.setPlannedDeliveryDate(parseLocalDate(str(payload, "plannedDeliveryDate")));
        dto.setItems(mapDeliveryItems((List<Map<String, Object>>) payload.get("items")));
        dto.setOperationConsentCode(item.operationConsentCode() != null ? item.operationConsentCode() : str(payload, "operationConsentCode"));
        dto.setSyncConsentCode(syncConsentCode);

        boolean directDeliver = "CREATE_AND_DELIVER".equals(op) || "DELIVERED".equalsIgnoreCase(str(payload, "status"));
        var created = directDeliver
                ? tontineDeliveryService.distributeTontineDelivery(dto)
                : tontineDeliveryService.createDelivery(dto);
        entityManager.flush();
        long seq = uidResolver.bindSyncUid(SyncEntityType.TONTINE_DELIVERY, created.getId(), item.aggregateUid());
        SyncRecord canonical = hydratorService.hydrateSingle(SyncEntityType.TONTINE_DELIVERY, item.aggregateUid(), seq, commercialUsername, agencyId);
        return MutationResult.applied(item.mutationId(), item.aggregateUid(), created.getId(), seq, canonical, List.of(), List.of());
    }

    private List<DeliveryItemDto> mapDeliveryItems(List<Map<String, Object>> rawItems) {
        if (rawItems == null) {
            return List.of();
        }
        List<DeliveryItemDto> list = new ArrayList<>(rawItems.size());
        for (Map<String, Object> ri : rawItems) {
            DeliveryItemDto d = new DeliveryItemDto();
            d.setArticleId(resolveArticleId(ri));
            d.setQuantity(integer(ri, "quantity"));
            d.setUnitPrice(dbl(ri, "unitPrice"));
            d.setSalePackMode(parseSalePackMode(str(ri, "salePackMode")));
            d.setPackCount(integer(ri, "packCount"));
            d.setUnitsPerPack(integer(ri, "unitsPerPack"));
            d.setSubstitutedFromArticleId(resolveOptionalArticleId(ri, "substitutedFromArticleUid", "substitutedFromArticleId"));
            list.add(d);
        }
        return list;
    }

    private static com.optimize.elykia.inventory.domain.SalePackMode parseSalePackMode(String raw) {
        return raw == null || raw.isBlank()
                ? null
                : com.optimize.elykia.inventory.domain.SalePackMode.valueOf(raw.trim());
    }

    // ------------------------------------------------------------------------
    // Idempotence, résolution & classification d'erreurs
    // ------------------------------------------------------------------------

    private Optional<MutationResult> checkIdempotentReceipt(UUID mutationId, String commercialUsername, Long agencyId) {
        return eventRepository.findReceipt(mutationId).map(r -> {
            SyncRecord canonical = null;
            if ("APPLIED".equals(r.status()) && r.aggregateUid() != null) {
                var typeOpt = SyncEntityType.fromCode(r.aggregateType());
                if (typeOpt.isPresent()) {
                    canonical = hydratorService.hydrateSingle(
                            typeOpt.get(), r.aggregateUid(),
                            r.serverSeq() != null ? r.serverSeq() : 0L,
                            commercialUsername, agencyId
                    );
                } else if (r.responseJson() != null && !r.responseJson().isBlank()) {
                    try {
                        return objectMapper.readValue(r.responseJson(), MutationResult.class);
                    } catch (Exception ignored) {
                        // Repli sur la reconstruction standard ci-dessous
                    }
                }
            }
            Long serverId = r.serverEntityId() != null ? Long.valueOf(r.serverEntityId()) : null;
            return new MutationResult(
                    r.mutationId(), r.status(), r.aggregateUid(), serverId, r.serverSeq(),
                    canonical, r.errorCode(), r.errorMessage(), null, List.of(), List.of()
            );
        });
    }

    private void persistReceipt(MutationResult result, String commercialUsername, String aggregateType) {
        String json;
        try {
            json = objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            json = null;
        }
        eventRepository.saveReceipt(
                result.mutationId(),
                commercialUsername,
                aggregateType,
                result.uid(),
                result.serverId() != null ? result.serverId().toString() : null,
                result.status(),
                result.errorCode(),
                result.errorMessage(),
                json,
                result.serverSeq(),
                Instant.now(clock)
        );
    }

    private MutationResult classifyError(
            UUID mutationId, UUID aggregateUid, SyncEntityType entityType, Map<String, Object> payload, Exception ex
    ) {
        String message = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
        String code = "BUSINESS_ERROR";
        UUID existingUid = null;

        if (ex instanceof AccessDeniedException) {
            code = "FORBIDDEN";
        } else if (ex instanceof ResourceNotFoundException) {
            code = "PARENT_NOT_FOUND";
        } else if (ex instanceof DataIntegrityViolationException || message.toLowerCase(Locale.ROOT).contains("exist")) {
            code = "DUPLICATE_ENTITY";
            if (entityType == SyncEntityType.CLIENT) {
                existingUid = findExistingClientUidByNaturalKeys(str(payload, "phone"), str(payload, "cardID"));
            }
        } else if (ex instanceof CustomValidationException || ex instanceof ApplicationException) {
            code = "VALIDATION_ERROR";
            if (entityType == SyncEntityType.CLIENT && message.toLowerCase(Locale.ROOT).contains("téléphone")) {
                code = "DUPLICATE_ENTITY";
                existingUid = findExistingClientUidByNaturalKeys(str(payload, "phone"), str(payload, "cardID"));
            }
        }
        return MutationResult.rejected(mutationId, aggregateUid, code, message, existingUid);
    }

    private UUID findExistingClientUidByNaturalKeys(String phone, String cardId) {
        if (phone != null && !phone.isBlank()) {
            Optional<UUID> byPhone = jdbc.sql("""
                    SELECT sync_uid FROM public.client
                    WHERE trim(phone) = trim(:phone) AND upper(COALESCE(visibility, 'ENABLED')) <> 'DELETED'
                    LIMIT 1
                    """)
                    .param("phone", phone)
                    .query(UUID.class)
                    .optional();
            if (byPhone.isPresent()) {
                return byPhone.get();
            }
        }
        if (cardId != null && !cardId.isBlank()) {
            return jdbc.sql("""
                    SELECT sync_uid FROM public.client
                    WHERE trim(cardid) = trim(:cardId) AND upper(COALESCE(visibility, 'ENABLED')) <> 'DELETED'
                    LIMIT 1
                    """)
                    .param("cardId", cardId)
                    .query(UUID.class)
                    .optional()
                    .orElse(null);
        }
        return null;
    }

    private Long requireServerId(SyncEntityType type, UUID uid, String errorMessage) {
        return uidResolver.resolveServerId(type, uid)
                .orElseThrow(() -> new ResourceNotFoundException(errorMessage));
    }

    private Long resolveArticleId(Map<String, Object> item) {
        if (item.get("articleUid") != null) {
            UUID artUid = UUID.fromString(item.get("articleUid").toString());
            return requireServerId(SyncEntityType.ARTICLE, artUid, "Article introuvable pour sync_uid=" + artUid);
        }
        Long legacyId = longVal(item, "articleId");
        if (legacyId != null) {
            return legacyId;
        }
        throw new CustomValidationException("articleUid est obligatoire.");
    }

    private Long resolveOptionalArticleId(Map<String, Object> item, String uidKey, String idKey) {
        if (item.get(uidKey) != null && !item.get(uidKey).toString().isBlank()) {
            UUID artUid = UUID.fromString(item.get(uidKey).toString());
            return uidResolver.resolveServerId(SyncEntityType.ARTICLE, artUid).orElse(null);
        }
        return longVal(item, idKey);
    }

    // ------------------------------------------------------------------------
    // Helpers de parsing sûrs
    // ------------------------------------------------------------------------

    private static UUID requireUuid(Map<String, Object> map, String key) {
        Object raw = map.get(key);
        if (raw == null || raw.toString().isBlank()) {
            throw new CustomValidationException("Champ UUID obligatoire manquant : " + key);
        }
        return UUID.fromString(raw.toString().trim());
    }

    private static String str(Map<String, Object> map, String key) {
        Object v = map.get(key);
        return v != null ? v.toString() : null;
    }

    private static String nonBlank(String candidate, String fallback) {
        return candidate != null && !candidate.isBlank() ? candidate : fallback;
    }

    private static Double dbl(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.doubleValue();
        String s = v.toString().trim();
        return s.isEmpty() ? null : Double.parseDouble(s);
    }

    private static double dblOrZero(Map<String, Object> map, String key) {
        Double d = dbl(map, key);
        return d != null ? d : 0.0;
    }

    private static Integer integer(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.intValue();
        String s = v.toString().trim();
        return s.isEmpty() ? null : Integer.parseInt(s);
    }

    private static Long longVal(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        String s = v.toString().trim();
        return s.isEmpty() ? null : Long.parseLong(s);
    }

    private static Boolean bool(Map<String, Object> map, String key) {
        Object v = map.get(key);
        if (v == null) return null;
        if (v instanceof Boolean b) return b;
        return Boolean.parseBoolean(v.toString().trim());
    }

    private static LocalDate parseLocalDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.trim();
        int t = clean.indexOf('T');
        return LocalDate.parse(t > 0 ? clean.substring(0, t) : clean);
    }

    private static LocalDateTime parseLocalDateTime(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String clean = raw.trim();
        if (clean.endsWith("Z")) {
            return LocalDateTime.ofInstant(Instant.parse(clean), java.time.ZoneOffset.UTC);
        }
        return clean.length() == 10 ? LocalDate.parse(clean).atStartOfDay() : LocalDateTime.parse(clean);
    }

    private static <E extends Enum<E>> E parseEnum(String raw, Class<E> enumType, E fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Enum.valueOf(enumType, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }
}
