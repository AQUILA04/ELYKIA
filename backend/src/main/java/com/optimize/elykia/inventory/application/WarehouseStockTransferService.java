package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.domain.*;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockTransferRepository;
import com.optimize.elykia.inventory.web.dto.FifoConsumptionResult;
import com.optimize.elykia.inventory.web.dto.FifoLotSlice;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.security.UserProfilConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;

/**
 * Service de transfert de stock inter-agences ({@link WarehouseStockTransfer}),
 * piloté par le Chef Magasinier ({@code STOREKEEPER_MANAGER}) :
 * - {@code CREATED} -> {@code VALIDATED} (réservation source) -> {@code SHIPPED} (sortie FIFO source) -> {@code RECEIVED} (entrée FIFO cible avec {@code parentLotId = sourceLotId}).
 */
@Service
@Transactional
@RequiredArgsConstructor
public class WarehouseStockTransferService {

    private final WarehouseStockTransferRepository transferRepository;
    private final WarehouseStockService warehouseStockService;
    private final FifoStockValuationService fifoStockValuationService;
    private final StockAdjustmentService stockAdjustmentService;
    private final ArticlesRepository articlesRepository;
    private final UserService userService;

    public record TransferItemRequest(Long articleId, int quantity) {
    }

    public record CreateTransferRequest(Long sourceAgencyId, Long targetAgencyId, String note,
                                        List<TransferItemRequest> items) {
    }

    public WarehouseStockTransfer createTransfer(CreateTransferRequest req) {
        assertCanManageInterAgencyTransfer();
        if (req.sourceAgencyId() == null || req.targetAgencyId() == null) {
            throw new CustomValidationException("L'agence source et l'agence cible sont obligatoires.");
        }
        if (Objects.equals(req.sourceAgencyId(), req.targetAgencyId())) {
            throw new CustomValidationException("L'agence source et l'agence cible doivent être différentes.");
        }
        if (req.items() == null || req.items().isEmpty()) {
            throw new CustomValidationException("Le transfert doit contenir au moins un article.");
        }

        WarehouseStockTransfer transfer = new WarehouseStockTransfer();
        Long maxId = transferRepository.findMaxId();
        long nextId = (maxId != null ? maxId : 0) + 1;
        LocalDate now = LocalDate.now(ZoneOffset.UTC);
        transfer.setReference(String.format("XFER-%04d-%02d-%08X", now.getYear(), now.getMonthValue(), nextId));
        transfer.setSourceAgencyId(req.sourceAgencyId());
        transfer.setTargetAgencyId(req.targetAgencyId());
        transfer.setStatus(WarehouseTransferStatus.CREATED);
        transfer.setNote(req.note());
        transfer.setCreatedBy(currentUsername());
        transfer.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));

        for (TransferItemRequest line : req.items()) {
            if (line.quantity() <= 0) {
                throw new CustomValidationException("La quantité à transférer doit être strictement positive.");
            }
            Articles article = articlesRepository.findById(line.articleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + line.articleId()));
            WarehouseStockTransferItem item = new WarehouseStockTransferItem();
            item.setArticleId(article.getId());
            item.setArticleName(article.getCommercialName() + " " + article.getName());
            item.setQuantityRequested(line.quantity());
            transfer.addItem(item);
        }

        return transferRepository.save(transfer);
    }

    public WarehouseStockTransfer validateTransfer(Long transferId) {
        assertCanManageInterAgencyTransfer();
        WarehouseStockTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfert introuvable : " + transferId));
        if (transfer.getStatus() != WarehouseTransferStatus.CREATED) {
            throw new CustomValidationException("Seul un transfert au statut CREATED peut être validé.");
        }

        String actor = currentUsername();
        for (WarehouseStockTransferItem item : transfer.getItems()) {
            warehouseStockService.reserveStock(
                    transfer.getSourceAgencyId(),
                    item.getArticleId(),
                    WarehouseReservationType.TRANSFER,
                    transfer.getId(),
                    transfer.getReference(),
                    "AGENCE-" + transfer.getTargetAgencyId(),
                    item.getQuantityRequested(),
                    true,
                    actor);
        }

        transfer.setStatus(WarehouseTransferStatus.VALIDATED);
        transfer.setValidatedBy(actor);
        transfer.setValidatedAt(LocalDateTime.now(ZoneOffset.UTC));
        return transferRepository.save(transfer);
    }

    public WarehouseStockTransfer shipTransfer(Long transferId) {
        assertCanManageInterAgencyTransfer();
        WarehouseStockTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfert introuvable : " + transferId));
        if (transfer.getStatus() != WarehouseTransferStatus.VALIDATED) {
            throw new CustomValidationException("Seul un transfert au statut VALIDATED peut être expédié.");
        }

        String actor = currentUsername();
        for (WarehouseStockTransferItem item : transfer.getItems()) {
            Articles article = articlesRepository.findById(item.getArticleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + item.getArticleId()));

            int qty = item.getQuantityRequested();
            // Sortie unique par le moteur : consomme la réservation du transfert puis la clôture
            int reservedConsumed = Math.min(qty, warehouseStockService.getOpenReservedQuantity(
                    WarehouseReservationType.TRANSFER, transfer.getId(), article.getId()));
            FifoConsumptionResult consumption = warehouseStockService.releaseStockWithFifo(
                    transfer.getSourceAgencyId(),
                    article.getId(),
                    qty,
                    reservedConsumed,
                    ArticleStockLotMovementType.AGENCY_TRANSFER_OUT,
                    "AGENCY_TRANSFER_OUT",
                    "WAREHOUSE_TRANSFER",
                    transfer.getId(),
                    transfer.getReference(),
                    "AGENCE-" + transfer.getTargetAgencyId(),
                    "Transfert sortant " + transfer.getReference(),
                    actor);
            warehouseStockService.fulfillReservations(
                    WarehouseReservationType.TRANSFER, transfer.getId(), article.getId(), reservedConsumed, actor);

            item.setQuantityShipped(qty);
            item.setAverageUnitCost(consumption.getAverageUnitCost());
            // En transit vers l'agence destination (visible et valorisé jusqu'à la réception)
            warehouseStockService.addInTransit(transfer.getTargetAgencyId(), article.getId(), qty);

            if (consumption.getSlices() != null && !consumption.getSlices().isEmpty()) {
                for (FifoLotSlice slice : consumption.getSlices()) {
                    WarehouseStockTransferLotSlice lotSlice = new WarehouseStockTransferLotSlice();
                    lotSlice.setSourceLotId(slice.getLotId());
                    lotSlice.setQuantity(slice.getQuantity());
                    lotSlice.setUnitPurchasePrice(slice.getUnitPurchasePrice());
                    lotSlice.setUnitSalePrice(slice.getUnitSalePrice());
                    item.addLotSlice(lotSlice);
                }
            }
        }

        transfer.setStatus(WarehouseTransferStatus.SHIPPED);
        transfer.setShippedBy(actor);
        transfer.setShippedAt(LocalDateTime.now(ZoneOffset.UTC));
        return transferRepository.save(transfer);
    }

    public WarehouseStockTransfer receiveTransfer(Long transferId) {
        return receiveTransferWithCounts(transferId, java.util.Map.of(), java.util.Map.of());
    }

    public WarehouseStockTransfer receiveTransferWithCounts(
            Long transferId,
            java.util.Map<Long, Integer> receivedByItemId,
            java.util.Map<Long, String> reasonByItemId) {
        WarehouseStockTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfert introuvable : " + transferId));
        if (transfer.getStatus() != WarehouseTransferStatus.SHIPPED) {
            throw new CustomValidationException("Seul un transfert expédié (SHIPPED) peut être réceptionné.");
        }
        assertCanReceiveTransfer(transfer.getTargetAgencyId());

        String actor = currentUsername();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        boolean hasDiscrepancy = false;
        List<java.util.Map<String, Object>> gapLines = new java.util.ArrayList<>();

        for (WarehouseStockTransferItem item : transfer.getItems()) {
            Articles article = articlesRepository.findById(item.getArticleId())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + item.getArticleId()));
            int qtyShipped = item.getQuantityShipped() != null && item.getQuantityShipped() > 0
                    ? item.getQuantityShipped()
                    : item.getQuantityRequested();
            int qtyToReceive = (item.getId() != null && receivedByItemId != null && receivedByItemId.containsKey(item.getId()))
                    ? Math.max(0, Math.min(qtyShipped, receivedByItemId.get(item.getId())))
                    : qtyShipped;
            int discrepancy = qtyShipped - qtyToReceive;
            if (discrepancy > 0) {
                hasDiscrepancy = true;
                item.setDiscrepancyQuantity(discrepancy);
                item.setDiscrepancyReason((item.getId() != null && reasonByItemId != null) ? reasonByItemId.get(item.getId()) : null);
            } else {
                item.setDiscrepancyQuantity(0);
            }

            // La totalité expédiée quitte le transit et entre en stock à destination (lots d'origine conservés) ;
            // la partie manquante est mise en litige (réservée, donc indisponible) jusqu'à l'approbation de
            // l'ajustement d'écart par une autre personne que le réceptionnaire.
            warehouseStockService.removeFromTransit(transfer.getTargetAgencyId(), article.getId(), qtyShipped);

            if (item.getLotSlices() != null && !item.getLotSlices().isEmpty()) {
                for (WarehouseStockTransferLotSlice slice : item.getLotSlices()) {
                    double unitCost = slice.getUnitPurchasePrice() != null && slice.getUnitPurchasePrice() > 0
                            ? slice.getUnitPurchasePrice()
                            : (article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 1.0);
                    ArticleStockLot targetLot = fifoStockValuationService.registerEntryForAgency(
                            transfer.getTargetAgencyId(),
                            article,
                            slice.getQuantity(),
                            unitCost,
                            ArticleStockLotSourceType.AGENCY_TRANSFER_IN,
                            null,
                            slice.getSourceLotId(),
                            today);
                    slice.setTargetLotId(targetLot.getId());
                }
            } else {
                double unitCost = item.getAverageUnitCost() != null && item.getAverageUnitCost() > 0
                        ? item.getAverageUnitCost()
                        : (article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 1.0);
                fifoStockValuationService.registerEntryForAgency(
                        transfer.getTargetAgencyId(),
                        article,
                        qtyShipped,
                        unitCost,
                        ArticleStockLotSourceType.AGENCY_TRANSFER_IN,
                        null,
                        null,
                        today);
            }

            warehouseStockService.recordStockEntry(
                    transfer.getTargetAgencyId(),
                    article,
                    qtyShipped,
                    item.getAverageUnitCost(),
                    "AGENCY_TRANSFER_IN",
                    "WAREHOUSE_TRANSFER",
                    transfer.getId(),
                    transfer.getReference(),
                    "AGENCE-" + transfer.getSourceAgencyId(),
                    "Réception transfert " + transfer.getReference()
                            + (discrepancy > 0 ? " (écart -" + discrepancy + " en litige)" : ""),
                    actor);

            if (discrepancy > 0) {
                warehouseStockService.reserveStock(
                        transfer.getTargetAgencyId(),
                        article.getId(),
                        WarehouseReservationType.TRANSFER,
                        transfer.getId(),
                        transfer.getReference(),
                        "LITIGE-" + transfer.getReference(),
                        discrepancy,
                        true,
                        actor);
                java.util.Map<String, Object> line = new java.util.LinkedHashMap<>();
                line.put("articleId", article.getId());
                line.put("quantityDelta", -discrepancy);
                line.put("unitCost", item.getAverageUnitCost());
                line.put("notes", item.getDiscrepancyReason());
                gapLines.add(line);
            }

            item.setQuantityReceived(qtyToReceive);
        }

        if (!gapLines.isEmpty()) {
            // Écart de transfert : ajustement motivé soumis, à approuver par le chef magasinier destination
            StockAdjustment gap = stockAdjustmentService.createAdjustment(
                    transfer.getTargetAgencyId(),
                    "TRANSFER_GAP",
                    StockAdjustmentOrigin.TRANSFER,
                    transfer.getId(),
                    "Écart de réception du transfert " + transfer.getReference(),
                    gapLines,
                    actor);
            stockAdjustmentService.submit(gap.getId(), actor);
        }
        transfer.setStatus(hasDiscrepancy ? WarehouseTransferStatus.RECEIVED_WITH_DISCREPANCY : WarehouseTransferStatus.RECEIVED);
        transfer.setReceivedBy(actor);
        transfer.setReceivedAt(LocalDateTime.now(ZoneOffset.UTC));
        return transferRepository.save(transfer);
    }

    public WarehouseStockTransfer cancelTransfer(Long transferId) {
        assertCanManageInterAgencyTransfer();
        WarehouseStockTransfer transfer = transferRepository.findByIdForUpdate(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfert introuvable : " + transferId));
        if (transfer.getStatus() == WarehouseTransferStatus.SHIPPED
                || transfer.getStatus() == WarehouseTransferStatus.RECEIVED) {
            throw new CustomValidationException("Un transfert déjà expédié ou réceptionné ne peut plus être annulé.");
        }
        if (transfer.getStatus() == WarehouseTransferStatus.CANCELLED) {
            return transfer;
        }
        String actor = currentUsername();
        if (transfer.getStatus() == WarehouseTransferStatus.VALIDATED) {
            warehouseStockService.releaseReservationsForReference(
                    WarehouseReservationType.TRANSFER, transfer.getId(), actor);
        }
        transfer.setStatus(WarehouseTransferStatus.CANCELLED);
        transfer.setCancelledBy(actor);
        transfer.setCancelledAt(LocalDateTime.now(ZoneOffset.UTC));
        return transferRepository.save(transfer);
    }

    @Transactional(readOnly = true)
    public WarehouseStockTransfer getById(Long transferId) {
        return transferRepository.findByIdWithItems(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfert introuvable : " + transferId));
    }

    @Transactional(readOnly = true)
    public Page<WarehouseStockTransfer> search(Long agencyId, WarehouseTransferStatus status, Pageable pageable) {
        Long effectiveAgencyId = AgencyContext.getCurrentAgencyId() != null
                ? AgencyContext.getCurrentAgencyId()
                : agencyId;
        return transferRepository.search(effectiveAgencyId, status, pageable);
    }

    private void assertCanManageInterAgencyTransfer() {
        User user = userService.getCurrentUser();
        if (user == null) {
            return;
        }
        boolean allowed = hasPermission(user, UserPermissionConstant.INTER_AGENCY_STOCK_TRANSFER)
                || hasPermission(user, "ROLE_ADMIN");
        if (!allowed) {
            throw new CustomValidationException(
                    "Seul le Chef Magasinier (STOREKEEPER_MANAGER) ou un gestionnaire/administrateur peut piloter les transferts inter-agences.");
        }
    }

    private void assertCanReceiveTransfer(Long targetAgencyId) {
        User user = userService.getCurrentUser();
        if (user == null) {
            return;
        }
        boolean isGlobal = hasPermission(user, UserPermissionConstant.INTER_AGENCY_STOCK_TRANSFER)
                || hasPermission(user, "ROLE_ADMIN");
        if (isGlobal) {
            return;
        }
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        if (hasPermission(user, UserPermissionConstant.STOREKEEPER) && Objects.equals(currentAgency, targetAgencyId)) {
            return;
        }
        throw new CustomValidationException("Vous n'avez pas le droit de réceptionner ce transfert pour cette agence.");
    }

    private static boolean hasPermission(User user, String permission) {
        if (user == null || user.getPermissions() == null) {
            return false;
        }
        return user.getPermissions().stream().map(UserPermission::getName).anyMatch(permission::equals);
    }

    private String currentUsername() {
        User user = userService.getCurrentUser();
        return user != null && user.getUsername() != null ? user.getUsername() : "system";
    }
}
