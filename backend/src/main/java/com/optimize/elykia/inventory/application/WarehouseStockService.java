package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.inventory.api.WarehouseCommercialStockPort;
import com.optimize.elykia.inventory.api.WarehouseStockPort;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.*;
import com.optimize.elykia.inventory.web.dto.FifoConsumptionResult;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;

/**
 * Moteur canonique de gestion du stock magasin par agence ({@link WarehouseStockPort}) :
 * - Positions {@link WarehouseStockPosition} ({@code onHandQuantity}, {@code reservedQuantity}, {@code availableQuantity})
 * - Réservations Option A {@link WarehouseStockReservation} + ré-allocation FIFO automatique à la réception
 * - Grand livre magasin unifié {@link WarehouseStockLedgerEntry}
 * Ne lit ni n'écrit jamais les compteurs dépréciés {@code Articles.stockQuantity} / {@code reservedQuantity}.
 */
@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class WarehouseStockService implements WarehouseStockPort {

    private static final List<WarehouseReservationStatus> OPEN_RESERVATION_STATUSES = List.of(
            WarehouseReservationStatus.ACTIVE,
            WarehouseReservationStatus.PARTIALLY_RESERVED,
            WarehouseReservationStatus.BACKORDERED
    );

    private static final List<WarehouseReservationStatus> SHORTAGE_RESERVATION_STATUSES = List.of(
            WarehouseReservationStatus.PARTIALLY_RESERVED,
            WarehouseReservationStatus.BACKORDERED
    );

    private final WarehouseStockPositionRepository positionRepository;
    private final WarehouseStockReservationRepository reservationRepository;
    private final WarehouseStockLedgerEntryRepository ledgerRepository;
    private final ArticlesRepository articlesRepository;
    private final AgencyRepository agencyRepository;
    private final FifoStockValuationService fifoStockValuationService;

    /**
     * Résolu à l'usage : l'implémentation (stock commercial) dépend elle-même de ce service,
     * une injection directe créerait une dépendance circulaire au démarrage.
     */
    private ObjectProvider<WarehouseCommercialStockPort> commercialStockPort;

    @Autowired
    public void setCommercialStockPort(ObjectProvider<WarehouseCommercialStockPort> commercialStockPort) {
        this.commercialStockPort = commercialStockPort;
    }

    /**
     * Résout l'ID de l'agence courante (paramètre explicite, sinon {@link AgencyContext}, sinon agence {@code DEFAULT}).
     */
    @Override
    @Transactional(readOnly = true)
    public Long resolveAgencyId(Long requestedAgencyId) {
        Long contextAgencyId = AgencyContext.getCurrentAgencyId();
        if (contextAgencyId != null) {
            // Pour un profil terrain (ex. STOREKEEPER), AgencyScopeFilter impose son agence
            return contextAgencyId;
        }
        if (requestedAgencyId != null) {
            return requestedAgencyId;
        }
        return agencyRepository.findAll().stream()
                .filter(a -> "DEFAULT".equalsIgnoreCase(a.getCode()))
                .map(Agency::getId)
                .findFirst()
                .orElseGet(() -> agencyRepository.findAll().stream()
                        .map(Agency::getId)
                        .sorted()
                        .findFirst()
                        .orElseGet(this::ensureDefaultAgency));
    }

    private Long ensureDefaultAgency() {
        Agency defaultAgency = new Agency();
        defaultAgency.setCode("DEFAULT");
        defaultAgency.setName("Agence par défaut");
        defaultAgency.setActive(true);
        Agency saved = agencyRepository.saveAndFlush(defaultAgency);
        return saved.getId();
    }

    /**
     * Verrouille ou initialise la position magasin de l'article pour l'agence donnée (à 0 si inexistante).
     */
    public WarehouseStockPosition lockOrCreatePosition(Long agencyId, Long articleId) {
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        return positionRepository.findForUpdate(effectiveAgencyId, articleId).orElseGet(() -> {
            Articles article = articlesRepository.findById(articleId)
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));
            WarehouseStockPosition pos = WarehouseStockPosition.open(effectiveAgencyId, articleId);
            pos.setReorderPoint(article.getReorderPoint());
            pos.setOptimalStockLevel(article.getOptimalStockLevel());
            pos.setLastRestockDate(article.getLastRestockDate());
            try {
                return positionRepository.saveAndFlush(pos);
            } catch (DataIntegrityViolationException e) {
                return positionRepository.findForUpdate(effectiveAgencyId, articleId).orElseThrow(() -> e);
            }
        });
    }

    @Transactional(readOnly = true)
    public WarehouseStockPosition getOrBuildPositionView(Long agencyId, Articles article) {
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        return positionRepository.findByAgencyIdAndArticleId(effectiveAgencyId, article.getId())
                .orElseGet(() -> {
                    WarehouseStockPosition pos = WarehouseStockPosition.open(effectiveAgencyId, article.getId());
                    pos.setReorderPoint(article.getReorderPoint());
                    pos.setOptimalStockLevel(article.getOptimalStockLevel());
                    pos.setLastRestockDate(article.getLastRestockDate());
                    return pos;
                });
    }

    @Override
    @Transactional(readOnly = true)
    public WarehouseStockPosition getPositionView(Long agencyId, Long articleId) {
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        return positionRepository.findByAgencyIdAndArticleId(effectiveAgencyId, articleId)
                .orElseGet(() -> WarehouseStockPosition.open(effectiveAgencyId, articleId));
    }

    @Override
    @Transactional(readOnly = true)
    public int getAvailableQuantity(Long agencyId, Long articleId) {
        return getPositionView(agencyId, articleId).availableQuantity();
    }

    @Override
    @Transactional(readOnly = true)
    public int getTotalOnHandAcrossAgencies(Long articleId) {
        Integer total = positionRepository.sumOnHandByArticleId(articleId);
        return total != null ? total : 0;
    }

    @Override
    @Transactional(readOnly = true)
    public int getTotalAvailableAcrossAgencies(Long articleId) {
        Integer total = positionRepository.sumAvailableByArticleId(articleId);
        return total != null ? total : 0;
    }

    @Transactional(readOnly = true)
    public int getShortageQuantity(Long agencyId, Long articleId) {
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        Integer shortage = reservationRepository.sumShortageByAgencyAndArticle(
                effectiveAgencyId, articleId, SHORTAGE_RESERVATION_STATUSES);
        return shortage != null ? shortage : 0;
    }

    @Transactional(readOnly = true)
    public Map<Long, Integer> getShortagesByArticle(Long agencyId) {
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        Map<Long, Integer> map = new HashMap<>();
        for (Object[] row : reservationRepository.sumShortageGroupedByArticle(effectiveAgencyId, SHORTAGE_RESERVATION_STATUSES)) {
            Long articleId = ((Number) row[0]).longValue();
            int shortage = ((Number) row[1]).intValue();
            map.put(articleId, shortage);
        }
        return map;
    }

    private StockPeriodRepository stockPeriodRepository;

    @Autowired(required = false)
    public void setStockPeriodRepository(StockPeriodRepository stockPeriodRepository) {
        this.stockPeriodRepository = stockPeriodRepository;
    }

    private void assertPeriodOpen(Long agencyId, LocalDate operationDate) {
        if (stockPeriodRepository == null || agencyId == null || operationDate == null) {
            return;
        }
        if (stockPeriodRepository.existsByAgencyIdAndPeriodYearAndPeriodMonthAndStatus(
                agencyId, operationDate.getYear(), operationDate.getMonthValue(), StockPeriodStatus.CLOSED)) {
            throw new CustomValidationException(
                    "Impossible d'enregistrer un mouvement : la période "
                            + operationDate.getMonthValue() + "/" + operationDate.getYear()
                            + " est clôturée pour cette agence.");
        }
    }

    private void assertPositionNotFrozen(WarehouseStockPosition pos, Articles article) {
        if (pos.isFrozen()) {
            throw new CustomValidationException(
                    "L'article " + (article != null ? article.getCommercialName() : pos.getArticleId())
                            + " est gelé par la campagne d'inventaire #" + pos.getFrozenByCountId()
                            + " dans cette agence.");
        }
    }

    /**
     * Enregistre une entrée physique en stock magasin (réception fournisseur, retour commercial, transfert entrant, ajustement +)
     * et ré-alloue automatiquement en FIFO le stock disponible aux réservations en attente ({@code BACKORDERED} / {@code PARTIALLY_RESERVED}).
     */
    public WarehouseStockLedgerEntry recordStockEntry(
            Long agencyId,
            Articles article,
            int quantity,
            Double unitCost,
            String movementType,
            String referenceType,
            Long referenceId,
            String referenceCode,
            String beneficiary,
            String reason,
            String performedBy) {
        if (quantity <= 0) {
            throw new CustomValidationException("La quantité d'entrée magasin doit être strictement positive.");
        }
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        LocalDate opDate = LocalDate.now(ZoneOffset.UTC);
        assertPeriodOpen(effectiveAgencyId, opDate);
        WarehouseStockPosition pos = lockOrCreatePosition(effectiveAgencyId, article.getId());
        assertPositionNotFrozen(pos, article);
        int onHandBefore = pos.getOnHandQuantity();
        int reservedBefore = pos.getReservedQuantity();

        pos.addOnHand(quantity);
        positionRepository.saveAndFlush(pos);

        // Ré-allocation automatique aux réservations en attente (Option A / Scénario B)
        autoAllocateIncomingStockToBackorders(pos, performedBy);

        WarehouseStockLedgerEntry entry = new WarehouseStockLedgerEntry();
        entry.setAgencyId(effectiveAgencyId);
        entry.setArticleId(article.getId());
        entry.setMovementType(movementType != null ? movementType : "ENTREE");
        entry.setQuantityDelta(quantity);
        entry.setOnHandBefore(onHandBefore);
        entry.setOnHandAfter(pos.getOnHandQuantity());
        entry.setReservedBefore(reservedBefore);
        entry.setReservedAfter(pos.getReservedQuantity());
        entry.setUnitCost(unitCost);
        entry.setTotalCost(unitCost != null ? unitCost * quantity : null);
        entry.setReferenceType(referenceType);
        entry.setReferenceId(referenceId);
        entry.setReferenceCode(referenceCode);
        entry.setBeneficiary(beneficiary);
        entry.setReason(reason);
        entry.setPerformedBy(performedBy);
        entry.setOperationDate(LocalDate.now(ZoneOffset.UTC));
        entry.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
        return ledgerRepository.save(entry);
    }

    /**
     * Ré-alloue en FIFO le stock disponible de la position aux réservations {@code BACKORDERED} ou {@code PARTIALLY_RESERVED}.
     */
    public int autoAllocateIncomingStockToBackorders(WarehouseStockPosition pos, String performedBy) {
        if (pos.availableQuantity() <= 0) {
            return 0;
        }
        List<WarehouseStockReservation> backorders = reservationRepository
                .findByAgencyIdAndArticleIdAndStatusInOrderByCreatedAtAscIdAsc(
                        pos.getAgencyId(), pos.getArticleId(), SHORTAGE_RESERVATION_STATUSES);
        int totalAllocated = 0;
        for (WarehouseStockReservation reservation : backorders) {
            int available = pos.availableQuantity();
            if (available <= 0) {
                break;
            }
            int needed = Math.max(0, reservation.getShortageQuantity());
            if (needed <= 0) {
                continue;
            }
            int allocated = pos.reserveAvailableUpTo(needed);
            if (allocated > 0) {
                reservation.allocateAdditional(allocated);
                reservationRepository.save(reservation);
                totalAllocated += allocated;
                WarehouseCommercialStockPort port =
                        commercialStockPort != null ? commercialStockPort.getIfAvailable() : null;
                if (port != null
                        && reservation.getReservationType() == WarehouseReservationType.COMMERCIAL_STOCK_REQUEST) {
                    port.onReservationAutoAllocated(
                            reservation.getReferenceId(),
                            reservation.getArticleId(),
                            reservation.getQuantityReserved(),
                            reservation.getShortageQuantity());
                }
            }
        }
        if (totalAllocated > 0) {
            positionRepository.saveAndFlush(pos);
        }
        return totalAllocated;
    }

    /**
     * Crée ou met à jour une réservation magasin (Option A : à la validation d'une demande commerciale,
     * d'une vente comptant ou d'un transfert inter-agences).
     * Pour {@code COMMERCIAL_STOCK_REQUEST}, réserve {@code min(requested, available)} et place le reste en {@code shortageQuantity}.
     * Pour {@code TRANSFER} ou {@code CASH_SALE} avec {@code requireFullAvailability = true}, lève une exception si disponible < demandé.
     */
    public WarehouseStockReservation reserveStock(
            Long agencyId,
            Long articleId,
            WarehouseReservationType reservationType,
            Long referenceId,
            String referenceCode,
            String beneficiary,
            int quantityRequested,
            boolean requireFullAvailability,
            String performedBy) {
        if (quantityRequested <= 0) {
            throw new CustomValidationException("La quantité à réserver doit être strictement positive.");
        }
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        WarehouseStockPosition pos = lockOrCreatePosition(effectiveAgencyId, articleId);
        int available = pos.availableQuantity();
        if (requireFullAvailability && available < quantityRequested) {
            throw new CustomValidationException(
                    "Stock magasin disponible insuffisant pour l'article " + articleId
                            + " (disponible : " + available + ", demandé : " + quantityRequested + ").");
        }
        int reservedBefore = pos.getReservedQuantity();
        int reservedQty = pos.reserveAvailableUpTo(quantityRequested);
        positionRepository.saveAndFlush(pos);

        WarehouseStockReservation reservation = WarehouseStockReservation.create(
                effectiveAgencyId,
                articleId,
                reservationType,
                referenceId,
                referenceCode,
                beneficiary,
                quantityRequested,
                reservedQty,
                performedBy);
        WarehouseStockReservation saved = reservationRepository.save(reservation);

        WarehouseStockLedgerEntry entry = new WarehouseStockLedgerEntry();
        entry.setAgencyId(effectiveAgencyId);
        entry.setArticleId(articleId);
        entry.setMovementType("RESERVATION");
        entry.setQuantityDelta(0);
        entry.setOnHandBefore(pos.getOnHandQuantity());
        entry.setOnHandAfter(pos.getOnHandQuantity());
        entry.setReservedBefore(reservedBefore);
        entry.setReservedAfter(pos.getReservedQuantity());
        entry.setReferenceType(reservationType.name());
        entry.setReferenceId(referenceId);
        entry.setReferenceCode(referenceCode);
        entry.setBeneficiary(beneficiary);
        entry.setReason("Réservation " + (referenceCode != null ? referenceCode : referenceId)
                + " (réservé=" + reservedQty + ", manquant=" + saved.getShortageQuantity() + ")");
        entry.setPerformedBy(performedBy);
        entry.setOperationDate(LocalDate.now(ZoneOffset.UTC));
        entry.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
        ledgerRepository.save(entry);

        return saved;
    }

    /**
     * Libère toutes les réservations ouvertes associées à une référence (annulation ou refus de demande / transfert / vente comptant).
     */
    @Override
    public void releaseReservationsForReference(
            WarehouseReservationType reservationType,
            Long referenceId,
            String performedBy) {
        List<WarehouseStockReservation> reservations = reservationRepository
                .findByReservationTypeAndReferenceId(reservationType, referenceId);
        for (WarehouseStockReservation res : reservations) {
            if (res.getStatus() == WarehouseReservationStatus.FULFILLED
                    || res.getStatus() == WarehouseReservationStatus.RELEASED) {
                continue;
            }
            WarehouseStockPosition pos = lockOrCreatePosition(res.getAgencyId(), res.getArticleId());
            int reservedBefore = pos.getReservedQuantity();
            int toRelease = res.getQuantityReserved() != null ? res.getQuantityReserved() : 0;
            pos.releaseReserved(toRelease);
            res.markReleased();
            reservationRepository.save(res);
            positionRepository.saveAndFlush(pos);

            // Le stock libéré peut immédiatement couvrir d'autres demandes en attente en FIFO
            autoAllocateIncomingStockToBackorders(pos, performedBy);

            WarehouseStockLedgerEntry entry = new WarehouseStockLedgerEntry();
            entry.setAgencyId(res.getAgencyId());
            entry.setArticleId(res.getArticleId());
            entry.setMovementType("RESERVATION_RELEASE");
            entry.setQuantityDelta(0);
            entry.setOnHandBefore(pos.getOnHandQuantity());
            entry.setOnHandAfter(pos.getOnHandQuantity());
            entry.setReservedBefore(reservedBefore);
            entry.setReservedAfter(pos.getReservedQuantity());
            entry.setReferenceType(reservationType.name());
            entry.setReferenceId(referenceId);
            entry.setReferenceCode(res.getReferenceCode());
            entry.setBeneficiary(res.getBeneficiary());
            entry.setReason("Libération de réservation " + (res.getReferenceCode() != null ? res.getReferenceCode() : referenceId));
            entry.setPerformedBy(performedBy);
            entry.setOperationDate(LocalDate.now(ZoneOffset.UTC));
            entry.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
            ledgerRepository.save(entry);
        }
    }

    /**
     * Exécute une sortie physique du stock magasin (livraison demande commerciale, vente comptant, transfert sortant, perte/ajustement),
     * consomme la réservation éventuelle et journalise dans {@link WarehouseStockLedgerEntry}.
     */
    public WarehouseStockLedgerEntry recordStockRelease(
            Long agencyId,
            Articles article,
            int quantityToDeliver,
            int reservedQuantityConsumed,
            Double unitCost,
            String movementType,
            String referenceType,
            Long referenceId,
            String referenceCode,
            String beneficiary,
            String reason,
            String performedBy) {
        if (quantityToDeliver <= 0) {
            throw new CustomValidationException("La quantité de sortie magasin doit être strictement positive.");
        }
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        assertPeriodOpen(effectiveAgencyId, LocalDate.now(ZoneOffset.UTC));
        WarehouseStockPosition pos = lockOrCreatePosition(effectiveAgencyId, article.getId());
        assertPositionNotFrozen(pos, article);
        int onHandBefore = pos.getOnHandQuantity();
        int reservedBefore = pos.getReservedQuantity();

        int actualReservedConsumed = Math.min(reservedBefore, Math.max(0, reservedQuantityConsumed));
        int unreservedNeeded = Math.max(0, quantityToDeliver - actualReservedConsumed);
        if (pos.getOnHandQuantity() < quantityToDeliver) {
            throw new CustomValidationException("Stock physique magasin insuffisant pour l'article "
                    + article.getCommercialName() + " (en stock : " + pos.getOnHandQuantity()
                    + ", demandé : " + quantityToDeliver + ").");
        }
        if (pos.availableQuantity() < unreservedNeeded) {
            throw new CustomValidationException("Stock magasin disponible insuffisant pour l'article "
                    + article.getCommercialName() + " (disponible : " + pos.availableQuantity()
                    + ", non réservé requis : " + unreservedNeeded + ").");
        }
        if (actualReservedConsumed > 0) {
            pos.releaseReserved(actualReservedConsumed);
        }
        pos.deductOnHand(quantityToDeliver);
        positionRepository.saveAndFlush(pos);

        WarehouseStockLedgerEntry entry = new WarehouseStockLedgerEntry();
        entry.setAgencyId(effectiveAgencyId);
        entry.setArticleId(article.getId());
        entry.setMovementType(movementType != null ? movementType : "SORTIE");
        entry.setQuantityDelta(-quantityToDeliver);
        entry.setOnHandBefore(onHandBefore);
        entry.setOnHandAfter(pos.getOnHandQuantity());
        entry.setReservedBefore(reservedBefore);
        entry.setReservedAfter(pos.getReservedQuantity());
        entry.setUnitCost(unitCost);
        entry.setTotalCost(unitCost != null ? unitCost * quantityToDeliver : null);
        entry.setReferenceType(referenceType);
        entry.setReferenceId(referenceId);
        entry.setReferenceCode(referenceCode);
        entry.setBeneficiary(beneficiary);
        entry.setReason(reason);
        entry.setPerformedBy(performedBy);
        entry.setOperationDate(LocalDate.now(ZoneOffset.UTC));
        entry.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
        return ledgerRepository.save(entry);
    }

    @Override
    public FifoConsumptionResult releaseStockWithFifo(
            Long agencyId,
            Long articleId,
            int quantity,
            int reservedQuantityConsumed,
            String movementType,
            String documentType,
            Long documentId,
            String documentCode,
            String beneficiary,
            String reason,
            String performedBy) {
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        Articles article = articlesRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));

        // Lock position first to ensure consistency
        lockOrCreatePosition(effectiveAgencyId, articleId);

        // Consume FIFO lots strictly for this agency if open lots exist, otherwise fall back to catalog cost
        FifoConsumptionResult consumption;
        int agencyOpenLots = fifoStockValuationService.getRemainingLotQuantityForAgency(effectiveAgencyId, articleId);
        if (agencyOpenLots >= quantity) {
            consumption = fifoStockValuationService.consumeForAgency(
                    effectiveAgencyId,
                    article,
                    quantity,
                    ArticleStockLotMovementType.WAREHOUSE_RELEASE,
                    documentType,
                    documentId);
        } else {
            double fallbackUnitCost = article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 0.0;
            consumption = FifoConsumptionResult.builder()
                    .quantityConsumed(quantity)
                    .averageUnitCost(fallbackUnitCost)
                    .totalCost(fallbackUnitCost * quantity)
                    .slices(List.of())
                    .build();
        }

        recordStockRelease(
                effectiveAgencyId,
                article,
                quantity,
                reservedQuantityConsumed,
                consumption.getAverageUnitCost(),
                movementType,
                documentType,
                documentId,
                documentCode,
                beneficiary,
                reason,
                performedBy);
        return consumption;
    }

    @Override
    public WarehouseStockLedgerEntry enterStockWithFifo(
            Long agencyId,
            Long articleId,
            int quantity,
            Double unitCost,
            String movementType,
            String documentType,
            Long documentId,
            String documentCode,
            String beneficiary,
            String reason,
            String performedBy) {
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        Articles article = articlesRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));
        double effectiveCost = (unitCost != null && unitCost > 0)
                ? unitCost
                : (article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 1.0);
        ArticleStockLotSourceType sourceType = "STOCK_RETURN".equals(documentType) || "STOCK_TONTINE_RETURN".equals(documentType)
                ? ArticleStockLotSourceType.STOCK_RETURN
                : ArticleStockLotSourceType.STOCK_RECEPTION;
        fifoStockValuationService.registerEntryForAgency(
                effectiveAgencyId,
                article,
                quantity,
                effectiveCost,
                sourceType,
                null,
                null,
                LocalDate.now(ZoneOffset.UTC));
        return recordStockEntry(
                effectiveAgencyId,
                article,
                quantity,
                effectiveCost,
                movementType,
                documentType,
                documentId,
                documentCode,
                beneficiary,
                reason,
                performedBy);
    }

    /**
     * Applique un ajustement positif ou négatif sur la position de l'agence, aligne les lots FIFO de l'agence
     * et enregistre l'écriture correspondante au grand livre unique.
     */
    public WarehouseStockLedgerEntry adjustPositionStock(
            Long agencyId,
            Articles article,
            int quantityDelta,
            Double unitCost,
            String movementType,
            String documentType,
            Long documentId,
            String documentCode,
            String reason,
            String performedBy) {
        if (quantityDelta == 0) {
            return null;
        }
        Long effectiveAgencyId = resolveAgencyId(agencyId);
        WarehouseStockPosition pos = lockOrCreatePosition(effectiveAgencyId, article.getId());
        int onHandBefore = pos.getOnHandQuantity();
        int reservedBefore = pos.getReservedQuantity();
        int targetOnHand = Math.max(0, onHandBefore + quantityDelta);
        int appliedDelta = targetOnHand - onHandBefore;

        if (appliedDelta > 0) {
            pos.addOnHand(appliedDelta);
            positionRepository.saveAndFlush(pos);
            fifoStockValuationService.alignLotsForAgencyPosition(
                    effectiveAgencyId, article, targetOnHand, documentType, documentId);
            autoAllocateIncomingStockToBackorders(pos, performedBy);
        } else if (appliedDelta < 0) {
            pos.deductOnHand(Math.abs(appliedDelta));
            positionRepository.saveAndFlush(pos);
            fifoStockValuationService.alignLotsForAgencyPosition(
                    effectiveAgencyId, article, targetOnHand, documentType, documentId);
        }

        double effectiveUnitCost = (unitCost != null && unitCost > 0)
                ? unitCost
                : (article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 0.0);

        WarehouseStockLedgerEntry entry = new WarehouseStockLedgerEntry();
        entry.setAgencyId(effectiveAgencyId);
        entry.setArticleId(article.getId());
        entry.setMovementType(movementType != null ? movementType : "ADJUSTMENT");
        entry.setQuantityDelta(appliedDelta);
        entry.setOnHandBefore(onHandBefore);
        entry.setOnHandAfter(pos.getOnHandQuantity());
        entry.setReservedBefore(reservedBefore);
        entry.setReservedAfter(pos.getReservedQuantity());
        entry.setUnitCost(effectiveUnitCost);
        entry.setTotalCost(effectiveUnitCost * Math.abs(appliedDelta));
        entry.setReferenceType(documentType);
        entry.setReferenceId(documentId);
        entry.setReferenceCode(documentCode);
        entry.setBeneficiary(performedBy);
        entry.setReason(reason);
        entry.setPerformedBy(performedBy);
        entry.setOperationDate(LocalDate.now(ZoneOffset.UTC));
        entry.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
        return ledgerRepository.save(entry);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WarehouseStockPosition> getPositionsByAgency(Long agencyId) {
        return positionRepository.findByAgencyId(resolveAgencyId(agencyId));
    }

    @Transactional(readOnly = true)
    public List<WarehouseStockReservation> getOpenReservationsByAgency(Long agencyId) {
        return reservationRepository.findByAgencyIdAndStatusInOrderByCreatedAtDesc(
                resolveAgencyId(agencyId), OPEN_RESERVATION_STATUSES);
    }

    @Transactional(readOnly = true)
    public Page<WarehouseStockLedgerEntry> searchLedger(
            Long agencyId,
            Long articleId,
            String movementType,
            LocalDate startDate,
            LocalDate endDate,
            Pageable pageable) {
        Long effectiveAgencyId = AgencyContext.getCurrentAgencyId() != null
                ? AgencyContext.getCurrentAgencyId()
                : agencyId;
        return ledgerRepository.search(effectiveAgencyId, articleId, movementType, startDate, endDate, pageable);
    }
}
