package com.optimize.elykia.core.service.tontine.gap;

import com.optimize.elykia.core.dto.tontine.gap.TontineStockGapDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineStockGapLineDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineWarehouseGapDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineWarehouseGapLineDto;
import com.optimize.elykia.core.service.report.PdfHtmlRenderer;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineStockGapExportServiceTest {

    @Mock
    private TontineStockGapService gapService;
    @Mock
    private PdfHtmlRenderer pdfHtmlRenderer;

    @Test
    void pdfAndExcelIncludeTheGapAndTheWarehouseAlert() throws Exception {
        TontineStockGapExportService export = new TontineStockGapExportService(gapService, pdfHtmlRenderer);
        LocalDate day = LocalDate.of(2026, 12, 14);
        when(gapService.gap(eq(day), eq(false), eq("COM1"), eq("PENDING"))).thenReturn(new TontineStockGapDto(
                day, false, "COM1", List.of("PENDING"), 2026, true, 9, 7, List.of(
                new TontineStockGapLineDto("COM1", 1, "YADAH <b>", 10, 4, 3, 2, 0, 9, 7, 0)),
                List.of(), ""));
        when(gapService.warehouse(eq(null), eq(true), eq(null))).thenReturn(new TontineWarehouseGapDto(
                null, true, List.of("PENDING", "VALIDATED"), false, List.of(), List.of(
                new TontineWarehouseGapLineDto(2, "Sel", 4, 1, 3))));
        when(pdfHtmlRenderer.htmlToPdf(any(), any(), any())).thenReturn(new byte[]{1, 2});

        assertEquals(2, export.gapPdf(day, false, "COM1", "PENDING").length);
        assertEquals(2, export.warehousePdf(null, true, null).length);
        verify(pdfHtmlRenderer).htmlToPdf(contains("YADAH &lt;b&gt;"), eq("Préparer une date"), any());
        verify(pdfHtmlRenderer).htmlToPdf(contains("Aucune ligne"), eq("Manques magasin"), any());
        assertEquals("manque-tontine-2026-12-14.xlsx", export.gapFileName(day, false, "xlsx"));
        assertEquals("manques-magasin-non-planifie.pdf", export.warehouseFileName(null, true, "pdf"));

        ByteArrayOutputStream gapOut = new ByteArrayOutputStream();
        export.gapExcel(day, false, "COM1", "PENDING", gapOut);
        ByteArrayOutputStream warehouseOut = new ByteArrayOutputStream();
        export.warehouseExcel(null, true, null, warehouseOut);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(gapOut.toByteArray()))) {
            assertEquals("YADAH <b>", workbook.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
            assertEquals(9, (int) workbook.getSheetAt(0).getRow(1).getCell(7).getNumericCellValue());
            assertEquals(7, (int) workbook.getSheetAt(0).getRow(1).getCell(8).getNumericCellValue());
        }
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(warehouseOut.toByteArray()))) {
            assertEquals(2, workbook.getNumberOfSheets());
            assertEquals("Sel", workbook.getSheetAt(1).getRow(1).getCell(0).getStringCellValue());
        }
        assertTrue(gapOut.size() > 0);
    }
}
