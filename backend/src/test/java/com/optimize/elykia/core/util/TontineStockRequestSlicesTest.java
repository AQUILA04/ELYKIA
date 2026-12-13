package com.optimize.elykia.core.util;

import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.SaleLinePricing;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItemSource;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.enumaration.ArticlePackagingType;
import com.optimize.elykia.core.enumaration.SalePackMode;
import com.optimize.elykia.core.util.TontineStockRequestSlices.Draft;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void misrecordedHalfPackShipsTheWholeQuantityWhenItMatchesTheCarton() {
        Articles cesar = article(161L);
        cesar.setPackagingType(ArticlePackagingType.CARTON);
        cesar.setUnitsPerPackage(50);
        cesar.setUnitsPerHalfPackage(null);

        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(cesar);
        item.setQuantity(25);
        item.setUnitPrice(360d);
        SaleLinePricing line = new SaleLinePricing();
        line.setSalePackMode(SalePackMode.HALF_WHOLESALE);
        line.setPackLabel("Demi-gros");
        line.setPackCount(1);
        line.setUnitsPerPack(1);
        line.setPackPrice(9_000d);
        line.setLineAmount(9_000d);
        item.setSaleLine(line);

        TontineStockRequestSlices.alignPackSize(item, cesar);

        assertEquals(25, item.getSaleLine().getUnitsPerPack());
        assertEquals(1, item.getSaleLine().getPackCount());
        assertEquals(25, TontineStockRequestSlices.deliverableUnits(item, 100));
        assertEquals(9_000d, TontineStockRequestSlices.saleAmount(item));
    }

    @Test
    void remainderWithAnExplicitZeroAmountIsNotBilledAgain() {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setQuantity(24);
        item.setUnitPrice(360d);
        SaleLinePricing line = new SaleLinePricing();
        line.setSalePackMode(SalePackMode.HALF_WHOLESALE);
        line.setPackLabel("Demi-gros");
        line.setPackCount(24);
        line.setUnitsPerPack(1);
        line.setPackPrice(9_000d);
        line.setLineAmount(0d);
        item.setSaleLine(line);

        assertEquals(0d, TontineStockRequestSlices.saleAmount(item));
    }

    @Test
    void unitRemainderPricedAtZeroStaysFree() {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setQuantity(24);
        item.setUnitPrice(0d);
        SaleLinePricing line = new SaleLinePricing();
        line.setSalePackMode(SalePackMode.UNIT);
        line.setPackLabel("Unité");
        line.setPackCount(24);
        line.setUnitsPerPack(1);
        line.setLineAmount(0d);
        item.setSaleLine(line);

        assertTrue(TontineStockRequestSlices.hasFrozenSale(item));
        assertEquals(0d, TontineStockRequestSlices.saleAmount(item));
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

    @Test
    void partialShrinkKeepsTheSourceRowOfAnOrderLineThatStays() {
        int[] quantities = {6, 7, 1, 11, 5, 5, 2, 3};
        TontineDeliveryItem[] lines = new TontineDeliveryItem[quantities.length];
        for (int i = 0; i < quantities.length; i++) {
            lines[i] = unitItem(article(7L), quantities[i], 1_000d);
            lines[i].setId((long) i + 1);
        }
        StockTontineRequestItem item = TontineStockRequestSlices.toItem(
                TontineStockRequestSlices.aggregate(List.of(delivery(lines))).get(0));
        List<StockTontineRequestItemSource> before = List.copyOf(item.getSources());
        TontineStockRequestSlices.AmountSplit split = TontineStockRequestSlices.split(item, 23);

        StockTontineRequestItem pending = TontineStockRequestSlices.pendingItem(item, 17, split.pending());
        TontineStockRequestSlices.shrinkToDelivered(item, 23, split.delivered());

        assertEquals(23, item.getQuantity());
        assertEquals(17, pending.getQuantity());
        assertEquals(23, item.getSources().stream().mapToInt(StockTontineRequestItemSource::getQuantity).sum());
        assertEquals(17, pending.getSources().stream().mapToInt(StockTontineRequestItemSource::getQuantity).sum());
        // Les 6 premières unités partent entières : la ligne de commande reste la même ligne en base.
        assertSame(before.get(0), sourceOf(item, 1L));
        assertEquals(6, sourceOf(item, 1L).getQuantity());
        // La ligne de 11 est coupée : 9 livrés sur la même ligne, 2 sur la demande restante.
        assertSame(before.get(3), sourceOf(item, 4L));
        assertEquals(9, sourceOf(item, 4L).getQuantity());
        assertEquals(2, sourceOf(pending, 4L).getQuantity());
        assertEquals(5, sourceOf(pending, 5L).getQuantity());
    }

    private static StockTontineRequestItemSource sourceOf(StockTontineRequestItem item, long deliveryItemId) {
        return item.getSources().stream()
                .filter(source -> source.getDeliveryItem() != null
                        && Long.valueOf(deliveryItemId).equals(source.getDeliveryItem().getId()))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void partialPackDeliverySplitFollowsEachOrderShare() {
        Articles rice = article(7L);
        TontineDelivery first = delivery(packItem(rice, SalePackMode.WHOLESALE, "Gros", 1, 12, 10_000d, 9_000d));
        TontineDelivery second = delivery(packItem(rice, SalePackMode.WHOLESALE, "Gros", 1, 12, 10_000d, 10_000d));
        StockTontineRequestItem item = TontineStockRequestSlices.toItem(
                TontineStockRequestSlices.aggregate(List.of(first, second)).get(0));

        TontineStockRequestSlices.AmountSplit split = TontineStockRequestSlices.split(item, 12);

        // La première commande part : 9 000, pas packPrice × colis.
        assertEquals(9_000d, split.delivered());
        assertEquals(10_000d, split.pending());
        StockTontineRequestItem pending = TontineStockRequestSlices.pendingItem(item, 12, split.pending());
        TontineStockRequestSlices.shrinkToDelivered(item, 12, split.delivered());
        assertEquals(9_000d, item.getSaleLine().getLineAmount());
        assertEquals(1, item.getSources().size());
        assertEquals(10_000d, pending.getSaleLine().getLineAmount());
        assertEquals(1, pending.getSources().size());
    }

    @Test
    void equalPackLinesGetTheSameRoundedUnitPrice() {
        assertEquals(833.33, TontineStockRequestSlices.effectiveUnitPrice(10_000d, 12));
        assertEquals(0d, TontineStockRequestSlices.effectiveUnitPrice(10_000d, 0));
    }

    @Test
    void removingOneOrderKeepsTheOthersOnTheLine() {
        Articles rice = article(7L);
        TontineDelivery first = delivery(7L, packItem(rice, SalePackMode.WHOLESALE, "Gros", 1, 12, 10_000d, 10_000d));
        TontineDelivery second = delivery(8L, packItem(rice, SalePackMode.WHOLESALE, "Gros", 2, 12, 10_000d, 20_000d));
        StockTontineRequestItem item = TontineStockRequestSlices.toItem(
                TontineStockRequestSlices.aggregate(List.of(first, second)).get(0));
        item.setPurchasePrice(500d);

        boolean emptied = TontineStockRequestSlices.removeDeliveryContribution(item, 7L);

        assertFalse(emptied);
        assertEquals(24, item.getQuantity());
        assertEquals(2, item.getSaleLine().getPackCount());
        assertEquals(20_000d, item.getSaleLine().getLineAmount());
        assertEquals(1, item.getSources().size());
        assertEquals(20_000d / 24d, item.getUnitPrice(), 0.01);
        assertEquals(12_000d, item.getSaleLine().getLinePurchaseAmount());
        assertTrue(TontineStockRequestSlices.removeDeliveryContribution(item, 8L));
        assertEquals(0, item.getQuantity());
    }

    @Test
    void removingTheOnlyUnitOrderEmptiesTheLine() {
        TontineDelivery only = delivery(7L, unitItem(article(7L), 5, 1_000d));
        StockTontineRequestItem item = TontineStockRequestSlices.toItem(
                TontineStockRequestSlices.aggregate(List.of(only)).get(0));

        assertTrue(TontineStockRequestSlices.removeDeliveryContribution(item, 7L));
    }

    @Test
    void legacyLineLosesUnitsAtItsUnitPrice() {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(article(7L));
        item.setQuantity(10);
        item.setUnitPrice(1_000d);
        item.setPurchasePrice(600d);
        TontineStockRequestSlices.refreshUnitValuation(item);

        assertFalse(TontineStockRequestSlices.removeUnits(item, 4));

        assertEquals(6, item.getQuantity());
        assertEquals(6_000d, TontineStockRequestSlices.saleAmount(item));
        assertEquals(6, item.getSaleLine().getPackCount());
        assertTrue(TontineStockRequestSlices.removeUnits(item, 50));
    }

    @Test
    void manualLineCannotImposeAPackAmount() {
        StockTontineRequestItem item = new StockTontineRequestItem();
        SaleLinePricing forged = new SaleLinePricing();
        forged.setSalePackMode(SalePackMode.WHOLESALE);
        forged.setPackCount(1);
        forged.setUnitsPerPack(12);
        forged.setLineAmount(1d);
        item.setSaleLine(forged);

        TontineStockRequestSlices.clearManualSale(item);

        assertFalse(TontineStockRequestSlices.hasFrozenSale(item));
        assertEquals(null, item.getSaleLine().getSalePackMode());
    }

    @Test
    void orderLineKeepsItsAmountWhenCleared() {
        TontineDelivery only = delivery(7L, packItem(article(7L), SalePackMode.WHOLESALE, "Gros", 1, 12, 10_000d, 10_000d));
        StockTontineRequestItem item = TontineStockRequestSlices.toItem(
                TontineStockRequestSlices.aggregate(List.of(only)).get(0));

        TontineStockRequestSlices.clearManualSale(item);

        assertTrue(TontineStockRequestSlices.hasFrozenSale(item));
    }

    private static TontineDelivery delivery(long id, TontineDeliveryItem... items) {
        TontineDelivery delivery = delivery(items);
        delivery.setId(id);
        return delivery;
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
