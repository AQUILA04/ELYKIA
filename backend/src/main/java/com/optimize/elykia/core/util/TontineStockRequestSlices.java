package com.optimize.elykia.core.util;

import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.SaleLinePricing;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItemSource;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.enumaration.SalePackMode;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Regroupe les lignes de commande tontine en lignes de demande de stock.
 * La clé est l'article, le conditionnement et son prix : un même article
 * reste sur plusieurs lignes quand les modes ou les prix diffèrent.
 */
public final class TontineStockRequestSlices {

    private static final int MONEY_SCALE = 2;

    private TontineStockRequestSlices() {
    }

    public record SourceDraft(
            TontineDeliveryItem deliveryItem,
            int quantity,
            Integer packCount,
            double lineAmount) {
    }

    public record Draft(
            Articles article,
            SalePackMode mode,
            String label,
            Integer unitsPerPack,
            double packPrice,
            int quantity,
            Integer packCount,
            double lineAmount,
            List<SourceDraft> sources) {
    }

    public record AmountSplit(double delivered, double pending) {
    }

    public static List<Draft> aggregate(List<TontineDelivery> deliveries) {
        Map<Key, MutableDraft> grouped = new LinkedHashMap<>();
        if (deliveries == null) {
            return List.of();
        }
        for (TontineDelivery delivery : deliveries) {
            if (delivery.getItems() == null) {
                continue;
            }
            for (TontineDeliveryItem item : delivery.getItems()) {
                View view = viewOf(item);
                if (view == null) {
                    continue;
                }
                MutableDraft draft = grouped.computeIfAbsent(view.key, key -> MutableDraft.from(view));
                draft.add(view);
            }
        }
        return grouped.values().stream().map(MutableDraft::toDraft).toList();
    }

    public static StockTontineRequestItem toItem(Draft draft) {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(draft.article());
        item.setQuantity(draft.quantity());
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(draft.mode());
        pricing.setPackLabel(draft.label());
        pricing.setPackCount(draft.mode() == SalePackMode.UNIT ? null : draft.packCount());
        pricing.setUnitsPerPack(draft.mode() == SalePackMode.UNIT ? null : draft.unitsPerPack());
        pricing.setPackPrice(draft.packPrice());
        pricing.setLineAmount(draft.lineAmount());
        item.setSaleLine(pricing);
        if (draft.mode() == SalePackMode.UNIT) {
            item.setUnitPrice(draft.packPrice());
        } else if (draft.quantity() > 0) {
            item.setUnitPrice(draft.lineAmount() / draft.quantity());
        }
        for (SourceDraft source : draft.sources()) {
            item.addSource(toSource(source));
        }
        return item;
    }

    /**
     * Montant repris d'une commande : un colis, ou une ligne à l'unité
     * qui cite encore ses lignes de commande.
     * Une ligne à l'unité sans origine est la valeur par défaut
     * (demande saisie à la main, ou demande antérieure migrée).
     */
    public static boolean hasFrozenSale(StockTontineRequestItem item) {
        SaleLinePricing line = item == null ? null : item.getSaleLine();
        if (line == null
                || line.getSalePackMode() == null
                || line.getLineAmount() == null
                || line.getLineAmount() <= 0) {
            return false;
        }
        if (line.getSalePackMode() != SalePackMode.UNIT) {
            return true;
        }
        return item.getSources() != null && !item.getSources().isEmpty();
    }

    /**
     * Pose le conditionnement « Unité » à partir du prix unitaire
     * et du prix d'achat déjà portés par la ligne.
     */
    public static void refreshUnitValuation(StockTontineRequestItem item) {
        if (item == null) {
            return;
        }
        SaleLinePricing line = item.getSaleLine() != null ? item.getSaleLine() : new SaleLinePricing();
        if (line.getSalePackMode() != null && line.getSalePackMode() != SalePackMode.UNIT) {
            return;
        }
        int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
        double unit = item.getUnitPrice() == null ? 0d : item.getUnitPrice();
        double purchase = item.getPurchasePrice() == null ? 0d : item.getPurchasePrice();
        double lineAmount = unit * quantity;
        double purchaseAmount = purchase * quantity;
        line.setSalePackMode(SalePackMode.UNIT);
        line.setPackLabel("Unité");
        line.setUnitsPerPack(1);
        line.setPackCount(quantity);
        line.setPackPrice(unit);
        line.setLineAmount(lineAmount);
        line.setLinePurchaseAmount(purchaseAmount);
        line.setLineMargin(lineAmount - purchaseAmount);
        item.setSaleLine(line);
    }

    public static double saleAmount(StockTontineRequestItem item) {
        if (hasFrozenSale(item)) {
            return item.getSaleLine().getLineAmount();
        }
        double unit = item == null || item.getUnitPrice() == null ? 0d : item.getUnitPrice();
        int quantity = item == null || item.getQuantity() == null ? 0 : item.getQuantity();
        return unit * quantity;
    }

    public static boolean isPack(SaleLinePricing line) {
        return line != null
                && line.getSalePackMode() != null
                && line.getSalePackMode() != SalePackMode.UNIT
                && line.getUnitsPerPack() != null
                && line.getUnitsPerPack() > 0
                && line.getPackCount() != null
                && line.getPackCount() > 0;
    }

    /**
     * Unités que le magasin peut remettre. Un colis ne part que s'il est entier.
     */
    public static int deliverableUnits(StockTontineRequestItem item, int available) {
        int requested = item == null || item.getQuantity() == null ? 0 : item.getQuantity();
        if (requested <= 0 || available <= 0) {
            return 0;
        }
        SaleLinePricing line = item.getSaleLine();
        if (!isPack(line)) {
            return Math.min(requested, available);
        }
        int perPack = line.getUnitsPerPack();
        int requestedPacks = line.getPackCount();
        int packs = Math.min(requestedPacks, available / perPack);
        return packs * perPack;
    }

    public static Comparator<StockTontineRequestItem> deliveryOrder() {
        return Comparator
                .comparingInt((StockTontineRequestItem item) -> isPack(item.getSaleLine()) ? 0 : 1)
                .thenComparing(item -> isPack(item.getSaleLine()) ? -item.getSaleLine().getUnitsPerPack() : 0);
    }

    public static AmountSplit splitAmount(
            double original,
            int deliveredUnits,
            int requestedUnits,
            boolean pack,
            double packPrice,
            int deliveredPacks) {
        if (deliveredUnits <= 0 || requestedUnits <= 0) {
            return new AmountSplit(0d, original);
        }
        if (deliveredUnits >= requestedUnits) {
            return new AmountSplit(original, 0d);
        }
        double delivered = pack
                ? round(packPrice * deliveredPacks)
                : round(original * deliveredUnits / requestedUnits);
        if (delivered > original) {
            delivered = original;
        }
        double pending = round(original - delivered);
        return new AmountSplit(original - pending, pending);
    }

    public static void shrinkToDelivered(StockTontineRequestItem item, int deliveredUnits, double deliveredAmount) {
        int requested = item.getQuantity() == null ? 0 : item.getQuantity();
        SaleLinePricing line = item.getSaleLine();
        boolean pack = isPack(line);
        int deliveredPacks = pack ? deliveredUnits / line.getUnitsPerPack() : 0;
        item.setQuantity(deliveredUnits);
        if (hasFrozenSale(item)) {
            line.setLineAmount(deliveredAmount);
            if (pack) {
                line.setPackCount(deliveredPacks);
            }
            if (line.getSalePackMode() == SalePackMode.UNIT) {
                // le prix unitaire de la commande ne change pas
            } else if (deliveredUnits > 0) {
                item.setUnitPrice(deliveredAmount / deliveredUnits);
            }
        }
        replaceSources(item, allocateSources(readSources(item), pack,
                pack ? line.getUnitsPerPack() : 1,
                pack ? deliveredPacks : deliveredUnits,
                deliveredAmount).delivered());
        if (requested < 0) {
            item.setQuantity(deliveredUnits);
        }
    }

    public static StockTontineRequestItem pendingItem(
            StockTontineRequestItem origin, int pendingUnits, double pendingAmount) {
        StockTontineRequestItem pending = new StockTontineRequestItem();
        pending.setArticle(origin.getArticle());
        pending.setItemName(origin.getItemName());
        pending.setPurchasePrice(origin.getPurchasePrice());
        pending.setQuantity(pendingUnits);
        SaleLinePricing originLine = origin.getSaleLine();
        boolean pack = isPack(originLine);
        if (originLine != null && originLine.getSalePackMode() != null) {
            SaleLinePricing copy = copyLine(originLine);
            copy.setLineAmount(pendingAmount);
            if (pack) {
                copy.setPackCount(pendingUnits / originLine.getUnitsPerPack());
            }
            pending.setSaleLine(copy);
        }
        if (originLine != null && originLine.getSalePackMode() == SalePackMode.UNIT) {
            pending.setUnitPrice(origin.getUnitPrice());
        } else if (pendingUnits > 0 && pendingAmount > 0) {
            pending.setUnitPrice(pendingAmount / pendingUnits);
        } else {
            pending.setUnitPrice(origin.getUnitPrice());
        }
        int pendingCount = pack ? pendingUnits / originLine.getUnitsPerPack() : pendingUnits;
        List<SourceDraft> pendingSources = allocateSources(
                readSources(origin),
                pack,
                pack ? originLine.getUnitsPerPack() : 1,
                pack ? originLine.getPackCount() - pendingCount : (origin.getQuantity() == null ? 0 : origin.getQuantity()) - pendingUnits,
                saleAmount(origin) - pendingAmount).pending();
        for (SourceDraft source : pendingSources) {
            pending.addSource(toSource(source));
        }
        return pending;
    }

    public static SaleLinePricing copyLine(SaleLinePricing source) {
        SaleLinePricing copy = new SaleLinePricing();
        if (source == null) {
            return copy;
        }
        copy.setSalePackMode(source.getSalePackMode());
        copy.setPackLabel(source.getPackLabel());
        copy.setPackCount(source.getPackCount());
        copy.setUnitsPerPack(source.getUnitsPerPack());
        copy.setPackPrice(source.getPackPrice());
        copy.setLineAmount(source.getLineAmount());
        copy.setLinePurchaseAmount(source.getLinePurchaseAmount());
        copy.setLineMargin(source.getLineMargin());
        return copy;
    }

    static SourceAllocation allocateSources(
            List<SourceDraft> sources,
            boolean pack,
            int perPack,
            int deliveredCount,
            double deliveredAmount) {
        if (sources == null || sources.isEmpty() || deliveredCount < 0) {
            return new SourceAllocation(List.of(), List.of());
        }
        int left = deliveredCount;
        double moneyLeft = deliveredAmount;
        List<SourceDraft> delivered = new ArrayList<>();
        List<SourceDraft> pending = new ArrayList<>();
        for (SourceDraft source : sources) {
            int sourceCount = pack
                    ? (source.packCount() == null ? 0 : source.packCount())
                    : source.quantity();
            int take = Math.min(Math.max(sourceCount, 0), Math.max(left, 0));
            int leave = Math.max(sourceCount, 0) - take;
            double takeAmount = 0d;
            if (take > 0) {
                takeAmount = take == left ? moneyLeft : round(source.lineAmount() * take / sourceCount);
                if (takeAmount > moneyLeft) {
                    takeAmount = moneyLeft;
                }
            }
            double leaveAmount = round(source.lineAmount() - takeAmount);
            if (take > 0 && leave == 0) {
                leaveAmount = 0d;
                takeAmount = source.lineAmount();
                if (take == left) {
                    takeAmount = moneyLeft;
                    leaveAmount = round(source.lineAmount() - takeAmount);
                }
            }
            if (take > 0) {
                delivered.add(new SourceDraft(
                        source.deliveryItem(),
                        pack ? take * perPack : take,
                        pack ? take : null,
                        takeAmount));
            }
            if (leave > 0) {
                pending.add(new SourceDraft(
                        source.deliveryItem(),
                        pack ? leave * perPack : leave,
                        pack ? leave : null,
                        leaveAmount));
            }
            left -= take;
            moneyLeft = round(moneyLeft - takeAmount);
        }
        return new SourceAllocation(delivered, pending);
    }

    private static void replaceSources(StockTontineRequestItem item, List<SourceDraft> sources) {
        item.getSources().clear();
        for (SourceDraft source : sources) {
            item.addSource(toSource(source));
        }
    }

    private static List<SourceDraft> readSources(StockTontineRequestItem item) {
        if (item.getSources() == null || item.getSources().isEmpty()) {
            return List.of();
        }
        List<SourceDraft> drafts = new ArrayList<>();
        for (StockTontineRequestItemSource source : item.getSources()) {
            drafts.add(new SourceDraft(
                    source.getDeliveryItem(),
                    source.getQuantity() == null ? 0 : source.getQuantity(),
                    source.getPackCount(),
                    source.getLineAmount() == null ? 0d : source.getLineAmount()));
        }
        return drafts;
    }

    private static StockTontineRequestItemSource toSource(SourceDraft source) {
        StockTontineRequestItemSource row = new StockTontineRequestItemSource();
        row.setDeliveryItem(source.deliveryItem());
        row.setQuantity(source.quantity());
        row.setPackCount(source.packCount());
        row.setLineAmount(source.lineAmount());
        return row;
    }

    private static View viewOf(TontineDeliveryItem item) {
        if (item == null || item.getArticles() == null || item.getArticles().getId() == null) {
            return null;
        }
        int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
        if (quantity <= 0) {
            return null;
        }
        SaleLinePricing line = item.getSaleLine();
        double amount = amountOf(item, quantity);
        SalePackMode mode = line != null && line.getSalePackMode() != null
                ? line.getSalePackMode()
                : SalePackMode.UNIT;
        if (mode != SalePackMode.UNIT
                && line != null
                && line.getUnitsPerPack() != null
                && line.getUnitsPerPack() > 0
                && line.getPackCount() != null
                && line.getPackCount() > 0) {
            double packPrice = line.getPackPrice() != null && line.getPackPrice() > 0
                    ? line.getPackPrice()
                    : amount / line.getPackCount();
            String label = line.getPackLabel() != null && !line.getPackLabel().isBlank()
                    ? line.getPackLabel().trim()
                    : defaultLabel(mode, line.getUnitsPerPack());
            return new View(
                    new Key(item.getArticles().getId(), mode, line.getUnitsPerPack(), cents(packPrice)),
                    item.getArticles(),
                    mode,
                    label,
                    line.getUnitsPerPack(),
                    packPrice,
                    quantity,
                    line.getPackCount(),
                    amount,
                    item);
        }
        double unitPrice = item.getUnitPrice() != null && item.getUnitPrice() > 0
                ? item.getUnitPrice()
                : (quantity > 0 ? amount / quantity : 0d);
        if (mode != SalePackMode.UNIT && amount > 0 && quantity > 0) {
            unitPrice = amount / quantity;
        }
        return new View(
                new Key(item.getArticles().getId(), SalePackMode.UNIT, 0, cents(unitPrice)),
                item.getArticles(),
                SalePackMode.UNIT,
                "Unité",
                null,
                unitPrice,
                quantity,
                null,
                amount,
                item);
    }

    private static double amountOf(TontineDeliveryItem item, int quantity) {
        SaleLinePricing line = item.getSaleLine();
        if (line != null && line.getLineAmount() != null && line.getLineAmount() > 0) {
            return line.getLineAmount();
        }
        if (item.getTotalPrice() != null && item.getTotalPrice() > 0) {
            return item.getTotalPrice();
        }
        double unit = item.getUnitPrice() == null ? 0d : item.getUnitPrice();
        return unit * quantity;
    }

    private static String defaultLabel(SalePackMode mode, int perPack) {
        return switch (mode) {
            case WHOLESALE -> "Gros";
            case HALF_WHOLESALE -> "Demi-gros";
            case CUSTOM -> "Offre " + perPack;
            case UNIT -> "Unité";
        };
    }

    private static long cents(double price) {
        return Math.round(price * 100d);
    }

    static double round(double value) {
        return BigDecimal.valueOf(value).setScale(MONEY_SCALE, RoundingMode.HALF_UP).doubleValue();
    }

    record SourceAllocation(List<SourceDraft> delivered, List<SourceDraft> pending) {
    }

    private record Key(long articleId, SalePackMode mode, int unitsPerPack, long priceCents) {
    }

    private record View(
            Key key,
            Articles article,
            SalePackMode mode,
            String label,
            Integer unitsPerPack,
            double packPrice,
            int quantity,
            Integer packCount,
            double lineAmount,
            TontineDeliveryItem deliveryItem) {
    }

    private static final class MutableDraft {
        private final Articles article;
        private final SalePackMode mode;
        private final String label;
        private final Integer unitsPerPack;
        private final double packPrice;
        private int quantity;
        private int packCount;
        private double lineAmount;
        private final List<SourceDraft> sources = new ArrayList<>();

        private MutableDraft(View view) {
            this.article = view.article;
            this.mode = view.mode;
            this.label = view.label;
            this.unitsPerPack = view.unitsPerPack;
            this.packPrice = view.packPrice;
        }

        private static MutableDraft from(View view) {
            return new MutableDraft(view);
        }

        private void add(View view) {
            quantity += view.quantity;
            lineAmount = round(lineAmount + view.lineAmount);
            if (view.packCount != null) {
                packCount += view.packCount;
            }
            sources.add(new SourceDraft(view.deliveryItem, view.quantity, view.packCount, view.lineAmount));
        }

        private Draft toDraft() {
            return new Draft(
                    article,
                    mode,
                    label,
                    unitsPerPack,
                    packPrice,
                    quantity,
                    mode == SalePackMode.UNIT ? null : packCount,
                    lineAmount,
                    List.copyOf(sources));
        }
    }
}
