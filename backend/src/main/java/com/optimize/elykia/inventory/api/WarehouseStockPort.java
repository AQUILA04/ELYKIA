package com.optimize.elykia.inventory.api;

import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.inventory.domain.WarehouseStockLedgerEntry;
import com.optimize.elykia.inventory.domain.WarehouseStockPosition;
import com.optimize.elykia.inventory.domain.WarehouseStockReservation;
import com.optimize.elykia.inventory.web.dto.FifoConsumptionResult;

import java.util.List;

/**
 * Port unique d'accès au stock magasin par agence pour les modules consommateurs
 * ({@code sale}, {@code tontine}, {@code commercialstock}, {@code bi}, {@code customer}).
 * Garantit qu'aucun module externe n'écrit {@code Articles.stockQuantity} ni les tables de stock directement.
 */
public interface WarehouseStockPort {

    Long resolveAgencyId(Long requestedAgencyId);

    WarehouseStockPosition getPositionView(Long agencyId, Long articleId);

    List<WarehouseStockPosition> getPositionsByAgency(Long agencyId);

    int getAvailableQuantity(Long agencyId, Long articleId);

    int getTotalOnHandAcrossAgencies(Long articleId);

    int getTotalAvailableAcrossAgencies(Long articleId);

    WarehouseStockReservation reserveStock(
            Long agencyId,
            Long articleId,
            WarehouseReservationType reservationType,
            Long referenceId,
            String referenceCode,
            String beneficiary,
            int quantityRequested,
            boolean requireFullAvailability,
            String performedBy);

    void releaseReservationsForReference(
            WarehouseReservationType reservationType,
            Long referenceId,
            String performedBy);

    /** Quantité réservée encore ouverte pour une référence et un article. */
    int getOpenReservedQuantity(WarehouseReservationType reservationType, Long referenceId, Long articleId);

    /**
     * Clôture les réservations d'une référence pour un article après la sortie qui les a consommées ;
     * seul l'excédent non sorti est rendu au disponible.
     */
    void fulfillReservations(
            WarehouseReservationType reservationType,
            Long referenceId,
            Long articleId,
            int consumedQuantity,
            String performedBy);

    /**
     * Exécute une sortie magasin atomique (contrôle gel, consommation FIFO de l'agence,
     * décrément de la position + réservation consommée, écriture au grand livre unique).
     */
    FifoConsumptionResult releaseStockWithFifo(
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
            String performedBy);

    /**
     * Place en quarantaine une quantité déjà entrée au magasin (article défectueux rendu par un client).
     */
    void moveToQuarantine(
            Long agencyId,
            com.optimize.elykia.inventory.domain.Articles article,
            int quantity,
            Double unitCost,
            String documentType,
            Long documentId,
            String documentCode,
            String reason,
            String performedBy);

    /**
     * Exécute une entrée magasin atomique (création du lot FIFO de l'agence, incrément de la position,
     * ré-allocation FIFO aux reliquats, écriture au grand livre unique).
     */
    WarehouseStockLedgerEntry enterStockWithFifo(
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
            String performedBy);
}
