package com.optimize.elykia.inventory.application;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.domain.ArticleWarehouseReservation;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.WarehouseReservationStatus;
import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.inventory.domain.WarehouseStockReservation;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleWarehouseReservationRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockReservationRepository;
import com.optimize.elykia.inventory.web.dto.ArticleReservationLineDto;
import com.optimize.elykia.inventory.web.dto.ArticleReservationsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tient {@code article_warehouse_reservation} : qui détient la quantité {@code articles.reserved_quantity}.
 *
 * <p>Le moteur de stock signale les articles touchés ({@link #touch}) ; les lignes sont recalculées une seule
 * fois, juste avant le commit, à partir des positions et des réservations du moteur. Un recalcul en cours de
 * transaction serait faux : une sortie diminue la position avant de clôturer la réservation consommée.
 *
 * <p>Les lignes reprises par {@code V060} (ventes comptant antérieures au moteur) n'ont pas de réservation
 * moteur : elles sont conservées tant que le compteur les couvre et que la vente reste ouverte.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class ArticleWarehouseReservationBook {

    private static final List<WarehouseReservationStatus> OPEN_STATUSES = List.of(
            WarehouseReservationStatus.ACTIVE,
            WarehouseReservationStatus.PARTIALLY_RESERVED,
            WarehouseReservationStatus.BACKORDERED);

    private final ArticleWarehouseReservationRepository repository;
    private final WarehouseStockReservationRepository engineRepository;
    private final WarehouseStockPositionRepository positionRepository;
    private final ArticlesRepository articlesRepository;

    /** Programme le recalcul d'un article avant le commit (immédiat hors transaction). */
    public void touch(Long articleId) {
        if (articleId == null) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            sync(articleId);
            return;
        }
        for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
            if (synchronization instanceof PendingSync pending && pending.owner() == this) {
                pending.articleIds.add(articleId);
                return;
            }
        }
        PendingSync pending = new PendingSync();
        pending.articleIds.add(articleId);
        TransactionSynchronizationManager.registerSynchronization(pending);
    }

    /**
     * Une vente ou une demande dont le moteur ne connaît aucune réservation est livrée ou annulée :
     * sa ligne reprise n'a plus d'opération ouverte. Ce que le compteur garde devient une réservation antérieure.
     *
     * @param articleId article concerné, ou {@code null} pour toute la référence
     */
    public void closeUntracked(WarehouseReservationType type, Long referenceId, Long articleId) {
        if (type == null || referenceId == null) {
            return;
        }
        for (ArticleWarehouseReservation row : repository
                .findBySourceTypeAndSourceIdAndQuantityGreaterThan(type.name(), referenceId, 0)) {
            if ((articleId == null || articleId.equals(row.getArticleId()))
                    && !engineKnows(type, referenceId, row.getArticleId())) {
                setQuantity(row, 0);
                touch(row.getArticleId());
            }
        }
    }

    /** Recalcule les lignes d'un article : leur somme égale la quantité réservée des positions. */
    public void sync(Long articleId) {
        Integer total = positionRepository.sumReservedByArticleId(articleId);
        int remaining = total != null ? total : 0;

        Map<Key, List<WarehouseStockReservation>> engine = new LinkedHashMap<>();
        for (WarehouseStockReservation reservation : engineRepository
                .findByArticleIdAndStatusInOrderByCreatedAtAscIdAsc(articleId, OPEN_STATUSES)) {
            if (reservation.getQuantityReserved() != null && reservation.getQuantityReserved() > 0) {
                engine.computeIfAbsent(
                        new Key(reservation.getReservationType().name(), reservation.getReferenceId()),
                        key -> new ArrayList<>()).add(reservation);
            }
        }

        Map<Key, ArticleWarehouseReservation> tracked = new LinkedHashMap<>();
        List<ArticleWarehouseReservation> legacy = new ArrayList<>();
        ArticleWarehouseReservation unattributed = null;
        for (ArticleWarehouseReservation row : repository
                .findByArticleIdAndQuantityGreaterThanOrderByReservedAtAscIdAsc(articleId, 0)) {
            if (ArticleWarehouseReservation.UNATTRIBUTED.equals(row.getSourceType())) {
                if (unattributed == null) {
                    unattributed = row;
                } else {
                    setQuantity(row, 0);
                }
                continue;
            }
            Key key = new Key(row.getSourceType(), row.getSourceId());
            if (engine.containsKey(key)) {
                if (tracked.putIfAbsent(key, row) != null) {
                    setQuantity(row, 0);
                }
            } else if (isUntracked(row)) {
                legacy.add(row);
            } else {
                setQuantity(row, 0);
            }
        }

        for (Map.Entry<Key, List<WarehouseStockReservation>> entry : engine.entrySet()) {
            int held = entry.getValue().stream().mapToInt(WarehouseStockReservation::getQuantityReserved).sum();
            int quantity = Math.min(held, remaining);
            remaining -= quantity;
            ArticleWarehouseReservation row = tracked.get(entry.getKey());
            if (row != null) {
                setQuantity(row, quantity);
            } else if (quantity > 0) {
                repository.save(fromEngine(entry.getValue().get(0), quantity));
            }
        }

        // Les lignes reprises les plus anciennes cèdent les premières si le compteur ne les couvre plus.
        Collections.reverse(legacy);
        for (ArticleWarehouseReservation row : legacy) {
            int quantity = Math.min(row.getQuantity(), remaining);
            remaining -= quantity;
            setQuantity(row, quantity);
        }

        if (unattributed != null) {
            setQuantity(unattributed, remaining);
        } else if (remaining > 0) {
            ArticleWarehouseReservation row = new ArticleWarehouseReservation();
            row.setArticleId(articleId);
            row.setSourceType(ArticleWarehouseReservation.UNATTRIBUTED);
            row.setQuantity(remaining);
            repository.save(row);
        }
    }

    /** Recalcule tous les articles qui ont du stock réservé ou des lignes ouvertes (démarrage, nuit). */
    public void syncAll() {
        Set<Long> articleIds = new LinkedHashSet<>(positionRepository.findArticleIdsWithReservedStock());
        articleIds.addAll(repository.findArticleIdsWithOpenLines());
        articleIds.forEach(this::sync);
    }

    @Transactional(readOnly = true)
    public ArticleReservationsDto list(Long articleId) {
        Articles article = articlesRepository.findById(articleId)
                .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + articleId));
        Integer reservedSum = positionRepository.sumReservedByArticleId(articleId);
        int reserved = reservedSum != null ? reservedSum : 0;
        List<ArticleReservationLineDto> lines = repository
                .findByArticleIdAndQuantityGreaterThanOrderByReservedAtAscIdAsc(articleId, 0)
                .stream()
                .map(row -> new ArticleReservationLineDto(
                        row.getId(),
                        row.getQuantity(),
                        row.getSourceType(),
                        label(row.getSourceType()),
                        row.getSourceId(),
                        row.getReference(),
                        row.getCommercial(),
                        blankToNull(row.getClientName()),
                        row.getClientType(),
                        row.getReservedAt(),
                        !ArticleWarehouseReservation.UNATTRIBUTED.equals(row.getSourceType())))
                .toList();
        return new ArticleReservationsDto(articleId, reserved, lines);
    }

    static String label(String sourceType) {
        if (WarehouseReservationType.CASH_SALE.name().equals(sourceType)) {
            return "Vente comptant";
        }
        if (WarehouseReservationType.COMMERCIAL_STOCK_REQUEST.name().equals(sourceType)) {
            return "Demande de stock commercial";
        }
        if (WarehouseReservationType.TRANSFER.name().equals(sourceType)) {
            return "Transfert entre agences";
        }
        if (WarehouseReservationType.CUSTOMER_ORDER.name().equals(sourceType)) {
            return "Commande client";
        }
        return "Réservation antérieure";
    }

    private boolean isUntracked(ArticleWarehouseReservation row) {
        WarehouseReservationType type = WarehouseReservationType.valueOf(row.getSourceType());
        return !engineKnows(type, row.getSourceId(), row.getArticleId());
    }

    private boolean engineKnows(WarehouseReservationType type, Long referenceId, Long articleId) {
        return engineRepository.existsByReservationTypeAndReferenceIdAndArticleId(type, referenceId, articleId);
    }

    private void setQuantity(ArticleWarehouseReservation row, int quantity) {
        if (row.getQuantity() != quantity) {
            row.setQuantity(quantity);
            repository.save(row);
        }
    }

    private static ArticleWarehouseReservation fromEngine(WarehouseStockReservation reservation, int quantity) {
        ArticleWarehouseReservation row = new ArticleWarehouseReservation();
        row.setArticleId(reservation.getArticleId());
        row.setQuantity(quantity);
        row.setSourceType(reservation.getReservationType().name());
        row.setSourceId(reservation.getReferenceId());
        row.setReference(truncate(reservation.getReferenceCode(), 80));
        switch (reservation.getReservationType()) {
            case CASH_SALE -> {
                row.setCommercial(truncate(reservation.getPerformedBy(), 80));
                row.setClientName(truncate(reservation.getBeneficiary(), 200));
            }
            case COMMERCIAL_STOCK_REQUEST -> row.setCommercial(truncate(reservation.getBeneficiary(), 80));
            case CUSTOMER_ORDER -> row.setClientName(truncate(reservation.getBeneficiary(), 200));
            case TRANSFER -> {
                // Le bénéficiaire d'un transfert est un code d'agence, pas un client.
            }
        }
        if (reservation.getCreatedAt() != null) {
            row.setReservedAt(reservation.getCreatedAt());
        }
        return row;
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record Key(String sourceType, Long sourceId) {
    }

    private final class PendingSync implements TransactionSynchronization {
        private final Set<Long> articleIds = new LinkedHashSet<>();

        private ArticleWarehouseReservationBook owner() {
            return ArticleWarehouseReservationBook.this;
        }

        @Override
        public void beforeCommit(boolean readOnly) {
            // Ordre fixe des articles : deux transactions ne se croisent pas sur les mêmes lignes.
            articleIds.stream().sorted().toList().forEach(ArticleWarehouseReservationBook.this::sync);
        }
    }
}
