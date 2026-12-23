package com.optimize.elykia.inventory.application;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StockV2QueryServiceSearchTest {

    @Test
    void displayedCommercialLabelMatchesSqlSearchTokens() {
        assertThat(StockV2QueryService.normalizeArticleSearch("TOMATE: MONDE 400G"))
                .isEqualTo("TOMATE MONDE 400G");
        assertThat(StockV2QueryService.normalizeArticleSearch("  SARDINE:  JOLY LONG "))
                .isEqualTo("SARDINE JOLY LONG");
        assertThat(StockV2QueryService.normalizeArticleSearch(null)).isNull();
        assertThat(StockV2QueryService.normalizeArticleSearch("   ")).isEqualTo("   ");
    }
}
