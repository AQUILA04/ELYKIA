package com.optimize.elykia.inventory.application.document;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.application.DailyReportPdfServiceTest;
import com.optimize.elykia.inventory.application.StockPeriodService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.PurchaseOrder;
import com.optimize.elykia.inventory.domain.PurchaseOrderLine;
import com.optimize.elykia.inventory.domain.PurchaseOrderStatus;
import com.optimize.elykia.inventory.domain.StockAdjustment;
import com.optimize.elykia.inventory.domain.StockAdjustmentLine;
import com.optimize.elykia.inventory.domain.StockAdjustmentStatus;
import com.optimize.elykia.inventory.domain.StockCount;
import com.optimize.elykia.inventory.domain.StockCountDecision;
import com.optimize.elykia.inventory.domain.StockCountLine;
import com.optimize.elykia.inventory.domain.StockCountStatus;
import com.optimize.elykia.inventory.domain.StockPeriod;
import com.optimize.elykia.inventory.domain.StockPeriodStatus;
import com.optimize.elykia.inventory.domain.StockReasonCode;
import com.optimize.elykia.inventory.domain.StockValuationSnapshot;
import com.optimize.elykia.inventory.domain.Supplier;
import com.optimize.elykia.inventory.domain.WarehouseStockTransfer;
import com.optimize.elykia.inventory.domain.WarehouseStockTransferItem;
import com.optimize.elykia.inventory.domain.WarehouseTransferStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.PurchaseOrderRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountLineRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockPeriodRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReasonCodeRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockValuationSnapshotRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockTransferRepository;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

/** Documents du stock v2 : rendu réel Thymeleaf + iText, texte extrait du PDF. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockDocumentServiceTest {

    @Mock private PurchaseOrderRepository purchaseOrderRepository;
    @Mock private StockAdjustmentRepository adjustmentRepository;
    @Mock private StockReasonCodeRepository reasonCodeRepository;
    @Mock private StockCountRepository countRepository;
    @Mock private StockCountLineRepository countLineRepository;
    @Mock private StockPeriodRepository periodRepository;
    @Mock private StockValuationSnapshotRepository snapshotRepository;
    @Mock private StockPeriodService periodService;
    @Mock private WarehouseStockTransferRepository transferRepository;
    @Mock private ArticlesRepository articlesRepository;
    @Mock private AgencyRepository agencyRepository;
    @Mock private com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionRepository receptionRepository;
    @Mock private com.optimize.elykia.inventory.infrastructure.persistence.SupplierRepository supplierRepository;

    private StockDocumentService service;
    private StockDocumentRenderer renderer;

    @BeforeEach
    void setUp() {
        service = new StockDocumentService(purchaseOrderRepository, adjustmentRepository, reasonCodeRepository,
                countRepository, countLineRepository, periodRepository, snapshotRepository, periodService,
                transferRepository, articlesRepository, agencyRepository, receptionRepository, supplierRepository);
        renderer = new StockDocumentRenderer(DailyReportPdfServiceTest.realTemplateEngine(), new PdfHtmlRenderer());
        Articles article = new Articles();
        article.setId(7L);
        article.setType("TV");
        article.setMarque("Elykia");
        article.setModel("X55");
        when(articlesRepository.findAllById(any())).thenReturn(List.of(article));
        when(agencyRepository.findById(anyLong())).thenAnswer(inv -> {
            Agency a = new Agency();
            a.setName(((Long) inv.getArgument(0)) == 1L ? "Lomé Centre" : "Kara");
            return Optional.of(a);
        });
    }

    @Test
    void purchaseOrder_printsSupplierLinesAndTotal() throws Exception {
        Supplier supplier = new Supplier();
        supplier.setName("Fournisseur Atlas");
        PurchaseOrder po = new PurchaseOrder();
        po.setReference("BC-2026-0042");
        po.setAgencyId(1L);
        po.setSupplier(supplier);
        po.setStatus(PurchaseOrderStatus.SENT);
        po.setTotalAmount(125_000.0);
        PurchaseOrderLine line = new PurchaseOrderLine();
        line.setArticleId(7L);
        line.setQuantityOrdered(5);
        line.setQuantityReceived(2);
        line.setUnitPrice(25_000.0);
        line.setTotalPrice(125_000.0);
        po.getLines().add(line);
        when(purchaseOrderRepository.findByIdWithLines(1L)).thenReturn(Optional.of(po));

        byte[] pdf = renderer.toPdf(service.purchaseOrder(1L));
        DailyReportPdfServiceTest.keep("stock-bon-commande.pdf", pdf);
        String text = DailyReportPdfServiceTest.text(pdf);

        assertTrue(text.contains("Bon de commande fournisseur"), text);
        assertTrue(text.contains("BC-2026-0042"));
        assertTrue(text.contains("Fournisseur Atlas"));
        assertTrue(text.contains("Envoyé au fournisseur"));
        assertTrue(text.contains("TV: Elykia X55"));
        assertTrue(text.contains("125 000 FCFA"), text);
        assertTrue(text.contains("1/1"), "pagination n/N");
    }

    @Test
    void receptionSlip_printsRefusalsAndHidesPricesWithoutPermission() throws Exception {
        Supplier supplier = new Supplier();
        supplier.setName("Fournisseur Atlas");
        when(supplierRepository.findById(3L)).thenReturn(Optional.of(supplier));
        com.optimize.elykia.inventory.domain.StockReception r = new com.optimize.elykia.inventory.domain.StockReception();
        r.setId(5L);
        r.setReference("RCP-77");
        r.setAgencyId(1L);
        r.setSupplierId(3L);
        r.setDeliveryNoteNumber("BL-123");
        r.setStatus(com.optimize.elykia.inventory.domain.ReceptionStatus.PENDING);
        r.setSubmittedAt(java.time.LocalDateTime.now());
        Articles article = new Articles();
        article.setId(7L);
        com.optimize.elykia.inventory.domain.StockReceptionItem item = new com.optimize.elykia.inventory.domain.StockReceptionItem();
        item.setId(1L);
        item.setArticle(article);
        item.setQuantityOrdered(10);
        item.setQuantityReceived(10);
        item.setQuantityRejected(2);
        item.setRejectionReason("Écran fissuré");
        item.setUnitPrice(25_000.0);
        r.addItem(item);
        when(receptionRepository.findByIdWithItems(5L)).thenReturn(Optional.of(r));

        String withPrices = DailyReportPdfServiceTest.text(renderer.toPdf(service.reception(5L, true)));
        assertTrue(withPrices.contains("Bon de réception fournisseur"), withPrices);
        assertTrue(withPrices.contains("RCP-77"));
        assertTrue(withPrices.contains("Fournisseur Atlas"));
        assertTrue(withPrices.contains("BL BL-123"), withPrices);
        assertTrue(withPrices.contains("À valider"));
        assertTrue(withPrices.contains("Écran fissuré"));
        assertTrue(withPrices.contains("200 000 FCFA"), withPrices);

        String without = DailyReportPdfServiceTest.text(renderer.toPdf(service.reception(5L, false)));
        assertTrue(!without.contains("25 000") && !without.contains("FCFA"), without);
    }

    @Test
    void transferSlip_neverPrintsPrices_andListsGaps() throws Exception {
        WarehouseStockTransfer t = new WarehouseStockTransfer();
        t.setReference("TRF-9");
        t.setSourceAgencyId(1L);
        t.setTargetAgencyId(2L);
        t.setStatus(WarehouseTransferStatus.RECEIVED_WITH_DISCREPANCY);
        t.setCreatedAt(LocalDateTime.of(2026, 11, 2, 9, 0));
        t.setReceivedAt(LocalDateTime.of(2026, 11, 3, 9, 0));
        WarehouseStockTransferItem item = new WarehouseStockTransferItem();
        item.setArticleId(7L);
        item.setQuantityRequested(10);
        item.setQuantityShipped(10);
        item.setQuantityReceived(8);
        item.setDiscrepancyQuantity(2);
        item.setDiscrepancyReason("Carton abîmé");
        item.setAverageUnitCost(43_219.0);
        t.getItems().add(item);
        when(transferRepository.findByIdWithItems(9L)).thenReturn(Optional.of(t));

        String text = DailyReportPdfServiceTest.text(renderer.toPdf(service.transfer(9L)));

        assertTrue(text.contains("Bon de transfert"));
        assertTrue(text.contains("Lomé Centre"));
        assertTrue(text.contains("Kara"));
        assertTrue(text.contains("Reçu avec écart"));
        assertTrue(text.contains("Carton abîmé"));
        assertFalse(text.contains("43 219") || text.contains("43219"), "aucun prix sur un bon de transfert");
    }

    @Test
    void adjustment_printsReasonLabelValueAndApprover() throws Exception {
        StockAdjustment adj = new StockAdjustment();
        adj.setReference("AJ-12");
        adj.setAgencyId(1L);
        adj.setReasonCode("CASSE");
        adj.setStatus(StockAdjustmentStatus.POSTED);
        adj.setTotalValue(-50_000.0);
        adj.setApprovedBy("chef.magasin");
        adj.setApprovedAt(LocalDateTime.of(2026, 11, 4, 10, 0));
        StockAdjustmentLine line = new StockAdjustmentLine();
        line.setArticleId(7L);
        line.setQuantityDelta(-2);
        line.setUnitCost(25_000.0);
        line.setTotalCost(-50_000.0);
        adj.getLines().add(line);
        StockReasonCode reason = new StockReasonCode();
        reason.setCode("CASSE");
        reason.setLabel("Casse en magasin");
        when(adjustmentRepository.findByIdWithLines(12L)).thenReturn(Optional.of(adj));
        when(reasonCodeRepository.findByCode("CASSE")).thenReturn(Optional.of(reason));

        String text = DailyReportPdfServiceTest.text(renderer.toPdf(service.adjustment(12L)));

        assertTrue(text.contains("Casse en magasin"));
        assertTrue(text.contains("Passé en stock"));
        assertTrue(text.contains("chef.magasin"));
        assertTrue(text.contains("-50 000 FCFA"), text);
    }

    @Test
    void countSheet_isBlind_noSystemQuantityPrinted() throws Exception {
        StockCount count = count(StockCountStatus.COUNTING);
        StockCountLine line = new StockCountLine();
        line.setArticleId(7L);
        line.setBinLocation("A-01");
        line.setSystemQuantity(98_765);
        when(countLineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(3L)).thenReturn(List.of(line));

        StockDocument doc = service.countSheet(3L);
        byte[] pdf = renderer.toPdf(doc);
        DailyReportPdfServiceTest.keep("stock-feuille-comptage.pdf", pdf);
        String text = DailyReportPdfServiceTest.text(pdf);

        assertTrue(text.contains("Feuille de comptage"));
        assertTrue(text.contains("A-01"));
        assertFalse(text.contains("98 765") || text.contains("98765"), "comptage à l'aveugle");
        assertEquals(count.getReference(), doc.reference());
    }

    @Test
    void countReport_refusedWhileCounting_thenListsDecisions() throws Exception {
        StockCount count = count(StockCountStatus.COUNTING);
        assertThrows(CustomValidationException.class, () -> service.countReport(3L));

        count.setStatus(StockCountStatus.REVIEW);
        StockCountLine line = new StockCountLine();
        line.setArticleId(7L);
        line.setSystemQuantity(10);
        line.setFirstCountQuantity(8);
        line.setFinalQuantity(8);
        line.setDiscrepancyQuantity(-2);
        line.setDiscrepancyValue(-50_000.0);
        line.setDecision(StockCountDecision.IMPUTE_STOREKEEPER);
        line.setImputeUsername("mag.lome");
        line.setDecisionReason("Sortie non tracée");
        when(countLineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(3L)).thenReturn(List.of(line));

        StockDocument doc = service.countReport(3L);
        // colonnes étroites : l'extraction entrelace les cellules coupées sur plusieurs lignes
        byte[] pdf = renderer.toPdf(doc);
        DailyReportPdfServiceTest.keep("stock-rapport-inventaire.pdf", pdf);
        String text = DailyReportPdfServiceTest.text(pdf);

        assertTrue(text.contains("Imputé au magasinier") && text.contains("(mag.lome)"), text);
        assertTrue(text.contains("Sortie non") && text.contains("tracée"));

        // Excel : l'écart valorisé est un vrai nombre
        Sheet sheet = workbook(renderer.toXlsx(doc)).getSheetAt(0);
        boolean found = false;
        for (Row row : sheet) {
            if (row.getCell(8) != null && row.getCell(8).getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                    && row.getCell(8).getNumericCellValue() == -50_000.0) {
                found = true;
            }
        }
        assertTrue(found, "valeur d'écart numérique dans Excel");
    }

    @Test
    void periodReport_onlyWhenClosed_withFrozenValuation() throws Exception {
        StockPeriod period = new StockPeriod();
        period.setAgencyId(1L);
        period.setPeriodYear(2026);
        period.setPeriodMonth(10);
        period.setStatus(StockPeriodStatus.CLOSING);
        when(periodRepository.findById(5L)).thenReturn(Optional.of(period));
        assertThrows(CustomValidationException.class, () -> service.periodReport(5L));

        period.setStatus(StockPeriodStatus.CLOSED);
        period.setClosedBy("gestionnaire");
        period.setClosedAt(LocalDateTime.of(2026, 11, 1, 8, 0));
        period.setTotalValuation(750_000.0);
        StockValuationSnapshot snap = new StockValuationSnapshot();
        snap.setArticleId(7L);
        snap.setOnHandQuantity(30);
        snap.setFifoValuation(750_000.0);
        when(snapshotRepository.findByPeriodIdOrderByArticleIdAsc(5L)).thenReturn(List.of(snap));
        when(periodService.getClosingChecklist(5L)).thenReturn(List.of(
                Map.of("label", "Ajustements en attente d'approbation", "ok", true, "blockingCount", 0L)));

        StockDocument doc = service.periodReport(5L);
        String text = DailyReportPdfServiceTest.text(renderer.toPdf(doc));

        assertTrue(text.contains("Octobre 2026"), text);
        assertTrue(text.contains("750 000 FCFA"));
        assertTrue(text.contains("Conforme"));
        assertEquals("CLOTURE-2026-10-1", doc.fileBaseName());
        assertTrue(workbook(renderer.toXlsx(doc)).getNumberOfSheets() == 1);
    }

    @Test
    void sheetWriter_streamsTypedCells() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (StockSheetWriter w = new StockSheetWriter("Journal du stock", List.of("Date", "Article", "Quantité", "Coût"))) {
            w.row(LocalDate.of(2026, 11, 3), "=CMD()", 4, 12.5);
            w.write(out);
        }
        Sheet sheet = workbook(out.toByteArray()).getSheetAt(0);
        assertEquals("Quantité", sheet.getRow(0).getCell(2).getStringCellValue());
        assertEquals("=CMD()", sheet.getRow(1).getCell(1).getStringCellValue(), "jamais interprété comme formule");
        assertEquals(4.0, sheet.getRow(1).getCell(2).getNumericCellValue());
        assertEquals(12.5, sheet.getRow(1).getCell(3).getNumericCellValue());
    }

    private StockCount count(StockCountStatus status) {
        StockCount count = new StockCount();
        count.setReference("INV-2026-003");
        count.setAgencyId(1L);
        count.setStatus(status);
        count.setPlannedDate(LocalDate.of(2026, 11, 20));
        when(countRepository.findById(3L)).thenReturn(Optional.of(count));
        return count;
    }

    private static XSSFWorkbook workbook(byte[] bytes) throws Exception {
        return new XSSFWorkbook(new ByteArrayInputStream(bytes));
    }
}
