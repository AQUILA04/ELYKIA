package com.optimize.elykia.core.util;

import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class StockTontineRequestSignaturesTest {

    @Test
    void canonicalSortsByArticleIdAndAggregatesQuantities() {
        StockTontineRequestItem first = item(12L, 2);
        StockTontineRequestItem second = item(7L, 3);
        StockTontineRequestItem duplicate = item(12L, 4);

        String signature = StockTontineRequestSignatures.canonical(List.of(first, second, duplicate));

        assertEquals("7:3|12:6", signature);
    }

    @Test
    void differentQuantitiesProduceDifferentSignatures() {
        assertNotEquals(
                StockTontineRequestSignatures.canonical(List.of(item(7L, 3))),
                StockTontineRequestSignatures.canonical(List.of(item(7L, 4))));
    }

    @Test
    void emptyOrIncompleteItemsAreIgnored() {
        StockTontineRequestItem missingArticle = new StockTontineRequestItem();
        missingArticle.setQuantity(5);
        assertEquals("", StockTontineRequestSignatures.canonical(List.of(missingArticle)));
        assertEquals("", StockTontineRequestSignatures.canonical(null));
    }

    private static StockTontineRequestItem item(Long articleId, int quantity) {
        Articles article = new Articles();
        article.setId(articleId);
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(article);
        item.setQuantity(quantity);
        return item;
    }
}
