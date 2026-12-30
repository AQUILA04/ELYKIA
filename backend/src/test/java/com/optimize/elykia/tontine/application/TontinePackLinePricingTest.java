package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackItem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TontinePackLinePricingTest {

    @Test
    void packUnitsAreBilledAtThePackAmount() {
        TontineDeliveryItem item = line(1L, 2, "25000");

        TontinePackLinePricing.apply(List.of(pack(1L, 2, "18000")), List.of(item));

        assertAmount("18000", item.getTotalPrice());
        assertAmount("9000", item.getUnitPrice());
        assertAmount("18000", item.getAllocatedLineAmount());
    }

    @Test
    void unitsBeyondThePackKeepTheGridPrice() {
        TontineDeliveryItem item = line(1L, 3, "30000");

        TontinePackLinePricing.apply(List.of(pack(1L, 2, "18000")), List.of(item));

        assertAmount("28000", item.getTotalPrice());
    }

    @Test
    void thePackAmountIsGivenOnlyOnceAcrossLines() {
        TontineDeliveryItem first = line(1L, 1, "12000");
        TontineDeliveryItem second = line(1L, 2, "24000");

        TontinePackLinePricing.apply(List.of(pack(1L, 2, "18000")), List.of(first, second));

        assertAmount("9000", first.getTotalPrice());
        assertAmount("21000", second.getTotalPrice());
    }

    @Test
    void anArticleOutsideThePackIsUntouched() {
        TontineDeliveryItem item = line(2L, 1, "5000");

        TontinePackLinePricing.apply(List.of(pack(1L, 2, "18000")), List.of(item));

        assertAmount("5000", item.getTotalPrice());
        assertNull(item.getTontinePackItemId());
    }

    private static void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), () -> "montant " + actual);
    }

    private static TontinePack pack(Long articleId, int quantity, String amount) {
        TontinePackItem item = new TontinePackItem();
        item.setId(10L);
        item.setArticleId(articleId);
        item.setQuantity(quantity);
        item.setAllocatedLineAmount(new BigDecimal(amount));
        TontinePack pack = new TontinePack();
        pack.getItems().add(item);
        return pack;
    }

    private static TontineDeliveryItem line(Long articleId, int quantity, String total) {
        TontineDeliveryItem item = new TontineDeliveryItem();
        item.setArticleId(articleId);
        item.setQuantity(quantity);
        item.setTotalPrice(new BigDecimal(total));
        return item;
    }
}
