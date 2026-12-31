package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Prix des lignes d'une commande de pack saisie à la main. Les unités prévues par les packs sont
 * facturées au montant réparti du pack ; les unités en plus gardent le prix de la grille. Une ligne
 * déjà rattachée à un pack garde son montant et consomme sa part.
 */
final class TontinePackLinePricing {

    private TontinePackLinePricing() {
    }

    static void apply(Collection<TontinePack> packs, Collection<TontineDeliveryItem> items) {
        apply(packs, items, Map.of());
    }

    /** @param chosenByPackItem article retenu par le membre sur chaque poste ; absent : le défaut. */
    static void apply(Collection<TontinePack> packs, Collection<TontineDeliveryItem> items,
                      Map<Long, Long> chosenByPackItem) {
        Map<Long, Share> shares = new HashMap<>();
        for (TontinePack pack : packs) {
            for (TontinePackItem packItem : pack.getItems()) {
                Long articleId = chosenByPackItem.getOrDefault(packItem.getId(), packItem.getArticleId());
                Share share = shares.computeIfAbsent(articleId, id -> new Share(packItem.getId()));
                share.units += packItem.getQuantity() * Math.max(1, packItem.getUnitsPerPack());
                share.amount = TontineMoney.add(share.amount, packItem.getAllocatedLineAmount());
            }
        }
        for (TontineDeliveryItem item : items) {
            if (item.getTontinePackItemId() != null) {
                Share share = shares.get(articleOf(item));
                if (share != null) {
                    share.take(quantityOf(item));
                }
            }
        }
        for (TontineDeliveryItem item : items) {
            Share share = shares.get(articleOf(item));
            int quantity = quantityOf(item);
            if (item.getTontinePackItemId() != null || share == null || quantity <= 0) {
                continue;
            }
            int covered = Math.min(quantity, share.units - share.used);
            if (covered <= 0) {
                continue;
            }
            BigDecimal total = TontineMoney.add(share.take(covered), portion(item.getTotalPrice(), quantity - covered, quantity));
            item.setTontinePackItemId(share.packItemId);
            item.setAllocatedLineAmount(total);
            item.setTotalPrice(total);
            item.setUnitPrice(total.divide(BigDecimal.valueOf(quantity), 2, RoundingMode.HALF_UP));
            if (item.getSaleLine() != null) {
                item.getSaleLine().setLineAmount(total.doubleValue());
            }
        }
    }

    /** Une substitution garde la place de l'article d'origine dans le pack. */
    private static Long articleOf(TontineDeliveryItem item) {
        if (item.getSubstitutedFromArticleId() != null) {
            return item.getSubstitutedFromArticleId();
        }
        return item.getArticles() != null ? item.getArticles().getId() : item.getArticleId();
    }

    private static int quantityOf(TontineDeliveryItem item) {
        return item.getQuantity() != null ? item.getQuantity() : 0;
    }

    private static BigDecimal portion(BigDecimal amount, int part, int whole) {
        return TontineMoney.of(amount).multiply(BigDecimal.valueOf(part))
                .divide(BigDecimal.valueOf(whole), 2, RoundingMode.HALF_UP);
    }

    private static final class Share {
        private final Long packItemId;
        private int units;
        private int used;
        private BigDecimal amount = TontineMoney.ZERO;
        private BigDecimal billed = TontineMoney.ZERO;

        private Share(Long packItemId) {
            this.packItemId = packItemId;
        }

        /** Le cumul est arrondi, pas chaque tranche : la somme des tranches redonne le montant du pack. */
        private BigDecimal take(int quantity) {
            used = Math.min(units, used + quantity);
            BigDecimal upToNow = portion(amount, used, units);
            BigDecimal slice = TontineMoney.subtract(upToNow, billed);
            billed = upToNow;
            return slice;
        }
    }
}
