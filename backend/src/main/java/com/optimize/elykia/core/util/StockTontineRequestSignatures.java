package com.optimize.elykia.core.util;

import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Signature canonique d'une demande de sortie tontine : articles triés, quantités agrégées.
 */
public final class StockTontineRequestSignatures {

    private StockTontineRequestSignatures() {
    }

    public static String canonical(Collection<StockTontineRequestItem> items) {
        Map<Long, Integer> quantities = new TreeMap<>();
        if (items != null) {
            for (StockTontineRequestItem item : items) {
                if (item == null || item.getArticle() == null || item.getArticle().getId() == null) {
                    continue;
                }
                int quantity = item.getQuantity() == null ? 0 : item.getQuantity();
                quantities.merge(item.getArticle().getId(), quantity, Integer::sum);
            }
        }
        return quantities.entrySet().stream()
                .map(entry -> entry.getKey() + ":" + entry.getValue())
                .collect(Collectors.joining("|"));
    }
}
