package com.optimize.elykia.core.util;

import com.optimize.elykia.core.dto.StockRequestExportDTO;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.SaleLinePricing;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.enumaration.SalePackMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TontineStockRequestExportLinesTest {

    private static final String NBSP = "\u00A0";

    @Test
    void sameArticleAndPackagingAreMergedWithPackCountsAndPackPrice() {
        Articles bonita = article(1L, "BONITA");
        List<StockRequestExportDTO> lines = TontineStockRequestExportLines.aggregate(List.of(
                pack(bonita, 5, 50, 10, 3_350d),
                pack(bonita, 3, 30, 10, 3_350d)));

        assertEquals(1, lines.size());
        StockRequestExportDTO line = lines.get(0);
        assertEquals("8 Demi-gros (80 unités)", line.getQuantityLabel());
        assertEquals("3" + NBSP + "350 FCFA / Demi-gros", line.getPriceLabel());
        assertEquals("26" + NBSP + "800 FCFA", line.getAmountLabel());
        assertEquals(80L, line.getTotalQuantity());
        assertEquals(26_800d, line.getTotalAmount());
    }

    @Test
    void sameArticleWithAnotherPackSizeStaysOnItsOwnLine() {
        Articles bonita = article(1L, "BONITA");
        List<StockRequestExportDTO> lines = TontineStockRequestExportLines.aggregate(List.of(
                pack(bonita, 5, 5, 1, 3_350d),
                pack(bonita, 8, 80, 10, 3_350d)));

        assertEquals(2, lines.size());
        assertEquals("5 Demi-gros (5 unités)", lines.get(0).getQuantityLabel());
        assertEquals("8 Demi-gros (80 unités)", lines.get(1).getQuantityLabel());
        assertEquals("3" + NBSP + "350 FCFA / Demi-gros", lines.get(0).getPriceLabel());
        assertEquals("3" + NBSP + "350 FCFA / Demi-gros", lines.get(1).getPriceLabel());
    }

    @Test
    void unitLinesKeepTheUnitPriceAndAreSeparateFromPacks() {
        Articles bonita = article(1L, "BONITA");
        StockTontineRequestItem unit = new StockTontineRequestItem();
        unit.setArticle(bonita);
        unit.setQuantity(45);
        unit.setUnitPrice(335d);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.UNIT);
        pricing.setLineAmount(15_075d);
        unit.setSaleLine(pricing);

        List<StockRequestExportDTO> lines = TontineStockRequestExportLines.aggregate(List.of(
                pack(bonita, 2, 20, 10, 3_350d), unit));

        assertEquals(2, lines.size());
        StockRequestExportDTO unitLine = lines.stream()
                .filter(line -> line.getQuantityLabel().equals("45")).findFirst().orElseThrow();
        assertEquals("335 FCFA", unitLine.getPriceLabel());
        assertEquals("15" + NBSP + "075 FCFA", unitLine.getAmountLabel());
    }

    @Test
    void differentArticlesAreNeverMerged() {
        List<StockRequestExportDTO> lines = TontineStockRequestExportLines.aggregate(List.of(
                pack(article(1L, "BONITA"), 1, 10, 10, 3_350d),
                pack(article(2L, "SARDINE"), 1, 10, 10, 3_350d)));

        assertEquals(2, lines.size());
    }

    @Test
    void storekeeperLinesGroupEveryPackagingOfAnArticleIntoTotalUnits() {
        Articles bonita = article(1L, "BONITA");
        StockTontineRequestItem unit = new StockTontineRequestItem();
        unit.setArticle(bonita);
        unit.setQuantity(45);
        unit.setUnitPrice(335d);

        List<StockRequestExportDTO> lines = TontineStockRequestExportLines.aggregateUnits(List.of(
                pack(bonita, 5, 50, 10, 3_350d),
                pack(bonita, 8, 8, 1, 3_350d),
                unit,
                pack(article(2L, "SARDINE"), 1, 10, 10, 3_350d)));

        assertEquals(2, lines.size());
        StockRequestExportDTO total = lines.stream()
                .filter(line -> line.getName().equals("BONITA")).findFirst().orElseThrow();
        assertEquals(103L, total.getTotalQuantity());
        assertEquals("103", total.getQuantityLabel());
        assertEquals(10L, lines.stream()
                .filter(line -> line.getName().equals("SARDINE")).findFirst().orElseThrow().getTotalQuantity());
    }

    private static Articles article(long id, String name) {
        Articles article = new Articles();
        article.setId(id);
        article.setType("Conserve");
        article.setMarque("Marque");
        article.setModel("Modele");
        article.setName(name);
        return article;
    }

    private static StockTontineRequestItem pack(Articles article, int packs, int units, int perPack, double packPrice) {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(article);
        item.setQuantity(units);
        item.setUnitPrice(packPrice / perPack);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.HALF_WHOLESALE);
        pricing.setPackLabel("Demi-gros");
        pricing.setPackCount(packs);
        pricing.setUnitsPerPack(perPack);
        pricing.setPackPrice(packPrice);
        pricing.setLineAmount(packs * packPrice);
        item.setSaleLine(pricing);
        return item;
    }
}
