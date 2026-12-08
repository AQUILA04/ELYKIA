package com.optimize.elykia.core.util;

import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.SaleLinePricing;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.enumaration.SalePackMode;
import com.optimize.elykia.core.util.TontineStockRequestSlices.Draft;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TontineStockRequestSlicesTest {

    @Test
    void sameArticleKeepsOneLinePerMode() {
        Articles rice = article(7L);
        TontineDelivery first = delivery(packItem(rice, SalePackMode.WHOLESALE, "Gros", 1, 12, 10_000d, 10_000d));
        TontineDelivery second = delivery(
                packItem(rice, SalePackMode.WHOLESALE, "Gros", 2, 12, 10_000d, 20_000d),
                unitItem(rice, 5, 1_000d));

        List<Draft> slices = TontineStockRequestSlices.aggregate(List.of(first, second));

        assertEquals(2, slices.size());
        Draft wholesale = slices.stream()
                .filter(slice -> slice.mode() == SalePackMode.WHOLESALE)
                .findFirst()
                .orElseThrow();
        Draft units = slices.stream()
                .filter(slice -> slice.mode() == SalePackMode.UNIT)
                .findFirst()
                .orElseThrow();
        assertEquals(3, wholesale.packCount());
        assertEquals(36, wholesale.quantity());
        assertEquals(30_000d, wholesale.lineAmount());
        assertEquals(2, wholesale.sources().size());
        assertEquals(5, units.quantity());
        assertEquals(5_000d, units.lineAmount());
    }

    @Test
    void sameModeWithDifferentPricesStaysSplit() {
        Articles rice = article(7L);
        TontineDelivery delivery = delivery(
                packItem(rice, SalePackMode.WHOLESALE, "Gros", 1, 12, 10_000d, 10_000d),
                packItem(rice, SalePackMode.WHOLESALE, "Gros", 1, 12, 11_000d, 11_000d));

        List<Draft> slices = TontineStockRequestSlices.aggregate(List.of(delivery));

        assertEquals(2, slices.size());
        assertEquals(10_000d, slices.get(0).packPrice());
        assertEquals(11_000d, slices.get(1).packPrice());
    }

    @Test
    void warehouseReleasesWholePacksThenUnitsOfTheSameArticle() {
        StockTontineRequestItem cartons = TontineStockRequestSlices.toItem(TontineStockRequestSlices.aggregate(List.of(
                delivery(packItem(article(7L), SalePackMode.WHOLESALE, "Gros", 2, 12, 10_000d, 20_000d)))).get(0));
        StockTontineRequestItem units = TontineStockRequestSlices.toItem(TontineStockRequestSlices.aggregate(List.of(
                delivery(unitItem(article(7L), 8, 1_000d)))).get(0));

        int available = 20;
        int cartonUnits = TontineStockRequestSlices.deliverableUnits(cartons, available);
        available -= cartonUnits;
        int unitUnits = TontineStockRequestSlices.deliverableUnits(units, available);

        assertEquals(12, cartonUnits);
        assertEquals(8, unitUnits);
        TontineStockRequestSlices.AmountSplit split = TontineStockRequestSlices.splitAmount(
                20_000d, cartonUnits, 24, true, 10_000d, 1);
        assertEquals(10_000d, split.delivered());
        assertEquals(10_000d, split.pending());
    }

    private static Articles article(long id) {
        Articles article = new Articles();
        article.setId(id);
        article.setName("Riz");
        return article;
    }

    private static TontineDelivery delivery(TontineDeliveryItem... items) {
        TontineDelivery delivery = new TontineDelivery();
        for (TontineDeliveryItem item : items) {
            delivery.addItem(item);
        }
        return delivery;
    }

    private static TontineDeliveryItem packItem(
            Articles article,
            SalePackMode mode,
            String label,
            int packCount,
            int unitsPerPack,
            double packPrice,
            double lineAmount) {
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(article);
        item.setQuantity(packCount * unitsPerPack);
        item.setUnitPrice(packPrice);
        item.setTotalPrice(lineAmount);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(mode);
        pricing.setPackLabel(label);
        pricing.setPackCount(packCount);
        pricing.setUnitsPerPack(unitsPerPack);
        pricing.setPackPrice(packPrice);
        pricing.setLineAmount(lineAmount);
        item.setSaleLine(pricing);
        return item;
    }

    private static TontineDeliveryItem unitItem(Articles article, int quantity, double unitPrice) {
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticles(article);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        item.setTotalPrice(quantity * unitPrice);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.UNIT);
        pricing.setPackLabel("Unité");
        pricing.setPackPrice(unitPrice);
        pricing.setLineAmount(quantity * unitPrice);
        item.setSaleLine(pricing);
        return item;
    }
}
