package com.optimize.elykia.core.util;

import com.optimize.elykia.core.dto.StockRequestExportDTO;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.SaleLinePricing;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.enumaration.SalePackMode;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lignes de la fiche PDF des demandes de sortie tontine : une ligne par article et par
 * conditionnement (unité, gros, demi-gros…), avec la taille du colis et le prix du colis.
 * Les libellés suivent le détail affiché dans l'application web.
 */
public final class TontineStockRequestExportLines {

    private static final DecimalFormatSymbols SYMBOLS = symbols();

    private TontineStockRequestExportLines() {
    }

    private record Key(Object article, boolean pack, String label, int unitsPerPack, long priceCents) {
    }

    private static final class Acc {
        private final String articleName;
        private final Articles article;
        private final boolean pack;
        private final String label;
        private final Double price;
        private long units;
        private long packs;
        private double amount;

        private Acc(String articleName, Articles article, boolean pack, String label, Double price) {
            this.articleName = articleName;
            this.article = article;
            this.pack = pack;
            this.label = label;
            this.price = price;
        }
    }

    public static List<StockRequestExportDTO> aggregate(List<StockTontineRequestItem> items) {
        Map<Key, Acc> grouped = new LinkedHashMap<>();
        if (items != null) {
            for (StockTontineRequestItem item : items) {
                add(grouped, item);
            }
        }
        List<StockRequestExportDTO> lines = new ArrayList<>();
        for (Acc acc : grouped.values()) {
            lines.add(toDto(acc));
        }
        lines.sort(ArticleSortOrder.forExportDto());
        return lines;
    }

    /**
     * Fiche du magasinier : une ligne par article, quantité totale en unités, sans conditionnement
     * ni prix. Il n'a besoin que du total à sortir du magasin.
     */
    public static List<StockRequestExportDTO> aggregateUnits(List<StockTontineRequestItem> items) {
        Map<Object, StockRequestExportDTO> grouped = new LinkedHashMap<>();
        if (items != null) {
            for (StockTontineRequestItem item : items) {
                int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
                Articles article = item.getArticle();
                Object key = article != null && article.getId() != null ? article.getId() : articleName(item);
                StockRequestExportDTO line = grouped.get(key);
                if (line == null) {
                    line = new StockRequestExportDTO(
                            articleName(item),
                            (long) quantity,
                            0d,
                            0d,
                            article != null ? article.getType() : null,
                            article != null ? article.getMarque() : null,
                            article != null ? article.getModel() : null,
                            article != null ? article.getName() : null);
                    grouped.put(key, line);
                } else {
                    line.setTotalQuantity(line.getTotalQuantity() + quantity);
                }
            }
        }
        List<StockRequestExportDTO> lines = new ArrayList<>(grouped.values());
        for (StockRequestExportDTO line : lines) {
            line.setQuantityLabel(String.valueOf(line.getTotalQuantity()));
        }
        lines.sort(ArticleSortOrder.forExportDto());
        return lines;
    }

    private static void add(Map<Key, Acc> grouped, StockTontineRequestItem item) {
        SaleLinePricing line = item.getSaleLine();
        int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
        boolean pack = isPack(line);
        String label = pack ? packLabel(line) : "";
        int perPack = pack ? unitsPerPack(line, quantity) : 0;
        double amount = amountOf(item, quantity);
        Double price;
        if (pack) {
            price = line.getPackPrice() != null
                    ? line.getPackPrice()
                    : (line.getPackCount() > 0 ? amount / line.getPackCount() : null);
        } else {
            price = item.getUnitPrice();
        }
        Articles article = item.getArticle();
        Object articleKey = article != null && article.getId() != null ? article.getId() : articleName(item);
        Key key = new Key(articleKey, pack, label, perPack, Math.round((price == null ? 0d : price) * 100));
        Acc acc = grouped.computeIfAbsent(key, k -> new Acc(articleName(item), article, pack, label, price));
        acc.units += quantity;
        acc.packs += pack ? line.getPackCount() : 0;
        acc.amount += amount;
    }

    private static StockRequestExportDTO toDto(Acc acc) {
        double price = acc.price == null ? 0d : acc.price;
        StockRequestExportDTO dto = new StockRequestExportDTO(
                acc.articleName,
                acc.units,
                price,
                acc.amount,
                acc.article != null ? acc.article.getType() : null,
                acc.article != null ? acc.article.getMarque() : null,
                acc.article != null ? acc.article.getModel() : null,
                acc.article != null ? acc.article.getName() : null);
        if (acc.pack) {
            dto.setQuantityLabel(acc.packs + " " + acc.label + " (" + acc.units + " unités)");
            dto.setPriceLabel(acc.price == null ? "—" : money(acc.price) + " / " + acc.label);
        } else {
            dto.setQuantityLabel(String.valueOf(acc.units));
            dto.setPriceLabel(acc.price == null ? "—" : money(acc.price));
        }
        dto.setAmountLabel(money(acc.amount));
        return dto;
    }

    /** Comme le détail de l'application : un colis compté, hors vente à l'unité. */
    private static boolean isPack(SaleLinePricing line) {
        return line != null
                && line.getSalePackMode() != null
                && line.getSalePackMode() != SalePackMode.UNIT
                && line.getPackCount() != null
                && line.getPackCount() > 0;
    }

    private static String packLabel(SaleLinePricing line) {
        return line.getPackLabel() != null && !line.getPackLabel().isBlank() ? line.getPackLabel() : "colis";
    }

    private static int unitsPerPack(SaleLinePricing line, int quantity) {
        if (line.getUnitsPerPack() != null && line.getUnitsPerPack() > 0) {
            return line.getUnitsPerPack();
        }
        return line.getPackCount() > 0 ? quantity / line.getPackCount() : 0;
    }

    private static double amountOf(StockTontineRequestItem item, int quantity) {
        SaleLinePricing line = item.getSaleLine();
        if (line != null && line.getLineAmount() != null && line.getLineAmount() > 0) {
            return line.getLineAmount();
        }
        return (item.getUnitPrice() == null ? 0d : item.getUnitPrice()) * quantity;
    }

    private static String articleName(StockTontineRequestItem item) {
        if (item.getItemName() != null && !item.getItemName().isBlank()) {
            return item.getItemName();
        }
        Articles article = item.getArticle();
        if (article == null) {
            return "Article";
        }
        return part(article.getType()) + ": " + part(article.getMarque()) + " "
                + part(article.getModel()) + " " + part(article.getName());
    }

    private static String part(String value) {
        return value == null ? "" : value;
    }

    /** « 3 350 FCFA », espace insécable classique (le fin de fr-FR manque aux polices du PDF). */
    public static String money(double value) {
        return new DecimalFormat("#,##0", SYMBOLS).format(Math.round(value)) + " FCFA";
    }

    private static DecimalFormatSymbols symbols() {
        DecimalFormatSymbols symbols = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        symbols.setGroupingSeparator('\u00A0');
        return symbols;
    }
}
