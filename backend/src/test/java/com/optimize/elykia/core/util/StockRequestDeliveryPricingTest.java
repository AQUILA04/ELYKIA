package com.optimize.elykia.core.util;

import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.SaleLinePricing;
import com.optimize.elykia.core.entity.stock.StockRequestItem;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItemSource;
import com.optimize.elykia.core.enumaration.SalePackMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StockRequestDeliveryPricingTest {

    @Test
    void applyAtDelivery_commercial_legacy_usesCreditSalePriceAndCatalogPurchase() {
        Articles article = article(80.0, 120.0, 150.0);
        StockRequestItem item = itemWithPrices(100.0, 50.0);

        StockRequestDeliveryPricing.applyAtDelivery(item, article, false, 0.0);

        assertEquals(150.0, item.getUnitPrice());
        assertEquals(80.0, item.getPurchasePrice());
    }

    @Test
    void applyAtDelivery_tontine_fifo_usesSellingPriceAndFifoCost() {
        Articles article = article(80.0, 120.0, 150.0);
        StockTontineRequestItem item = tontineItemWithPrices(100.0, 50.0);

        StockRequestDeliveryPricing.applyAtDelivery(item, article, true, 92.5);

        assertEquals(120.0, item.getUnitPrice());
        assertEquals(92.5, item.getPurchasePrice());
    }

    @Test
    void applyAtDelivery_tontine_legacy_usesSellingPriceNotCreditSalePrice() {
        Articles article = article(80.0, 120.0, 150.0);
        StockTontineRequestItem item = tontineItemWithPrices(100.0, 50.0);

        StockRequestDeliveryPricing.applyAtDelivery(item, article, false, 0.0);

        assertEquals(120.0, item.getUnitPrice());
        assertEquals(80.0, item.getPurchasePrice());
    }

    @Test
    void applyAtDelivery_tontine_keepsOrderPackAmount() {
        Articles article = article(80.0, 1_000.0, 1_200.0);
        StockTontineRequestItem item = tontineItemWithPrices(10_000d / 12d, 80.0);
        item.setQuantity(12);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.WHOLESALE);
        pricing.setPackLabel("Gros");
        pricing.setPackCount(1);
        pricing.setUnitsPerPack(12);
        pricing.setPackPrice(10_000d);
        pricing.setLineAmount(10_000d);
        item.setSaleLine(pricing);

        StockRequestDeliveryPricing.applyAtDelivery(item, article, true, 70.0);

        assertEquals(10_000d, item.getSaleLine().getLineAmount());
        assertEquals(10_000d / 12d, item.getUnitPrice());
        assertEquals(70.0, item.getPurchasePrice());
    }

    @Test
    void applyAtDelivery_tontine_unitDefaultFollowsCurrentSellingPrice() {
        Articles article = article(80.0, 120.0, 150.0);
        StockTontineRequestItem item = tontineItemWithPrices(100.0, 50.0);
        item.setQuantity(4);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.UNIT);
        pricing.setPackLabel("Unité");
        pricing.setPackCount(4);
        pricing.setUnitsPerPack(1);
        pricing.setPackPrice(100.0);
        pricing.setLineAmount(400.0);
        item.setSaleLine(pricing);

        StockRequestDeliveryPricing.applyAtDelivery(item, article, false, 0.0);

        assertEquals(120.0, item.getUnitPrice());
        assertEquals(480.0, item.getSaleLine().getLineAmount());
        assertEquals(320.0, item.getSaleLine().getLinePurchaseAmount());
        assertEquals(SalePackMode.UNIT, item.getSaleLine().getSalePackMode());
    }

    @Test
    void applyAtDelivery_tontine_unitLineFromOrderKeepsAmount() {
        Articles article = article(80.0, 120.0, 150.0);
        StockTontineRequestItem item = tontineItemWithPrices(100.0, 50.0);
        item.setQuantity(4);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.UNIT);
        pricing.setPackLabel("Unité");
        pricing.setLineAmount(400.0);
        item.setSaleLine(pricing);
        item.addSource(new StockTontineRequestItemSource());

        StockRequestDeliveryPricing.applyAtDelivery(item, article, false, 0.0);

        assertEquals(100.0, item.getUnitPrice());
        assertEquals(400.0, item.getSaleLine().getLineAmount());
        assertEquals(320.0, item.getSaleLine().getLinePurchaseAmount());
    }

    private static Articles article(double purchasePrice, double sellingPrice, double creditSalePrice) {
        Articles article = new Articles();
        article.setPurchasePrice(purchasePrice);
        article.setSellingPrice(sellingPrice);
        article.setCreditSalePrice(creditSalePrice);
        return article;
    }

    private static StockRequestItem itemWithPrices(double unitPrice, double purchasePrice) {
        StockRequestItem item = new StockRequestItem();
        item.setUnitPrice(unitPrice);
        item.setPurchasePrice(purchasePrice);
        return item;
    }

    private static StockTontineRequestItem tontineItemWithPrices(double unitPrice, double purchasePrice) {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setUnitPrice(unitPrice);
        item.setPurchasePrice(purchasePrice);
        return item;
    }
}
