package com.optimize.elykia.inventory.domain;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StockV2JsonSerializationTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void purchaseOrderSerializesLinesWithoutParentRecursion() {
        PurchaseOrder po = new PurchaseOrder();
        po.setId(1L);
        po.setReference("BC-2026-TEST");
        PurchaseOrderLine line = new PurchaseOrderLine();
        line.setId(10L);
        line.setArticleId(127L);
        line.setQuantityOrdered(5);
        po.addLine(line);

        String json = mapper.writeValueAsString(po);
        assertTrue(json.contains("\"lines\""));
        assertTrue(json.contains("\"articleId\":127"));
        assertFalse(json.contains("\"purchaseOrder\""));
    }

    @Test
    void stockCountSerializesLinesWithoutParentRecursion() {
        StockCount count = new StockCount();
        count.setId(2L);
        count.setReference("INV-2026-TEST");
        StockCountLine line = new StockCountLine();
        line.setId(20L);
        line.setStockCount(count);
        line.setArticleId(128L);
        count.getLines().add(line);

        String json = mapper.writeValueAsString(count);
        assertTrue(json.contains("\"lines\""));
        assertTrue(json.contains("\"articleId\":128"));
        assertFalse(json.contains("\"stockCount\""));
    }

    @Test
    void stockAdjustmentSerializesLinesWithoutParentRecursion() {
        StockAdjustment adj = new StockAdjustment();
        adj.setId(3L);
        adj.setReference("ADJ-2026-TEST");
        StockAdjustmentLine line = new StockAdjustmentLine();
        line.setId(30L);
        line.setArticleId(129L);
        line.setQuantityDelta(-2);
        adj.addLine(line);

        String json = mapper.writeValueAsString(adj);
        assertTrue(json.contains("\"lines\""));
        assertTrue(json.contains("\"articleId\":129"));
        assertFalse(json.contains("\"adjustment\""));
    }
}
