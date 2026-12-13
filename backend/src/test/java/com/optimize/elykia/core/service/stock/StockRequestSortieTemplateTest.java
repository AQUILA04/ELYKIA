package com.optimize.elykia.core.service.stock;

import com.optimize.elykia.core.dto.StockExportPdfContextDto;
import com.optimize.elykia.core.dto.StockRequestExportDTO;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.sale.SaleLinePricing;
import com.optimize.elykia.core.entity.stock.StockTontineRequestItem;
import com.optimize.elykia.core.enumaration.SalePackMode;
import com.optimize.elykia.core.util.TontineStockRequestExportLines;
import org.junit.jupiter.api.Test;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StockRequestSortieTemplateTest {

    private final TemplateEngine engine = engine();

    @Test
    void tontineSheetPrintsOneLinePerPackagingWithPackPrice() {
        Articles bonita = new Articles();
        bonita.setId(1L);
        bonita.setType("Conserve");
        bonita.setMarque("Marque");
        bonita.setModel("Modele");
        bonita.setName("BONITA");
        List<StockRequestExportDTO> lines = TontineStockRequestExportLines.aggregate(List.of(
                halfPack(bonita, 5, 5, 1), halfPack(bonita, 8, 80, 10)));

        String html = render(StockExportPdfContextDto.builder()
                .title("Fiche de demande(s) de sortie stock tontine")
                .collector("COM001")
                .generationDate("13/12/2026 16:00")
                .selectionMode(true)
                .references("TRQ-1")
                .items(lines)
                .totalQuantity(85L)
                .totalAmount(53_600d)
                .totalAmountLabel(TontineStockRequestExportLines.money(53_600d))
                .build());

        assertTrue(html.contains("5 Demi-gros (5 unités)"), html);
        assertTrue(html.contains("8 Demi-gros (80 unités)"), html);
        assertTrue(html.contains("3\u00A0350 FCFA / Demi-gros"), html);
        assertTrue(html.contains("53\u00A0600 FCFA"), html);
        assertTrue(html.contains("Total unités"), html);
    }

    @Test
    void storekeeperSheetShowsOnlyTotalUnitsPerArticle() {
        Articles bonita = new Articles();
        bonita.setId(1L);
        bonita.setType("Conserve");
        bonita.setMarque("Marque");
        bonita.setModel("Modele");
        bonita.setName("BONITA");
        List<StockRequestExportDTO> lines = TontineStockRequestExportLines.aggregateUnits(List.of(
                halfPack(bonita, 5, 5, 1), halfPack(bonita, 8, 80, 10)));

        String html = render(StockExportPdfContextDto.builder()
                .title("Fiche de demande(s) de sortie stock tontine")
                .collector("COM001")
                .generationDate("13/12/2026 16:00")
                .items(lines)
                .quantitiesOnly(true)
                .totalQuantity(85L)
                .totalAmount(0d)
                .totalAmountLabel(TontineStockRequestExportLines.money(0d))
                .build());

        assertTrue(html.contains("Quantité totale (unités)"), html);
        assertTrue(html.contains(">85<"), html);
        assertFalse(html.contains("Demi-gros"), html);
        assertFalse(html.contains("FCFA"), html);
        assertFalse(html.contains("Prix"), html);
        assertFalse(html.contains("Valeur"), html);
    }

    @Test
    void creditSheetKeepsNumericValues() {
        String html = render(StockExportPdfContextDto.builder()
                .title("Fiche de demande(s) de sortie stock")
                .collector("COM001")
                .generationDate("13/12/2026 16:00")
                .items(List.of(new StockRequestExportDTO("Riz", 12L, 1_000d, 12_000d)))
                .totalQuantity(12L)
                .totalAmount(12_000d)
                .build());

        assertTrue(html.contains("Prix Unitaire"), html);
        assertTrue(html.contains("Total Quantité"), html);
        assertTrue(html.contains("12000.0"), html);
    }

    private String render(StockExportPdfContextDto dto) {
        Context context = new Context();
        context.setVariable("context", dto);
        return engine.process("stock-request-sortie-export", context);
    }

    private static StockTontineRequestItem halfPack(Articles article, int packs, int units, int perPack) {
        StockTontineRequestItem item = new StockTontineRequestItem();
        item.setArticle(article);
        item.setQuantity(units);
        item.setUnitPrice(3_350d / perPack);
        SaleLinePricing pricing = new SaleLinePricing();
        pricing.setSalePackMode(SalePackMode.HALF_WHOLESALE);
        pricing.setPackLabel("Demi-gros");
        pricing.setPackCount(packs);
        pricing.setUnitsPerPack(perPack);
        pricing.setPackPrice(3_350d);
        pricing.setLineAmount(packs * 3_350d);
        item.setSaleLine(pricing);
        return item;
    }

    private static TemplateEngine engine() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        TemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }
}
