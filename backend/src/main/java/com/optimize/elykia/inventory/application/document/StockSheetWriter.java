package com.optimize.elykia.inventory.application.document;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Export Excel en flux (SXSSF, 200 lignes en mémoire) des listes volumineuses du stock : positions et
 * journal. Les nombres restent des nombres, les dates des dates ; aucune formule n'est interprétée.
 */
public final class StockSheetWriter implements AutoCloseable {

    private static final byte[] NAVY = {(byte) 0x0a, (byte) 0x24, (byte) 0x72};
    private static final byte[] PALE = {(byte) 0xf2, (byte) 0xf5, (byte) 0xfc};

    private final SXSSFWorkbook workbook = new SXSSFWorkbook(200);
    private final SXSSFSheet sheet;
    private final CellStyle integer;
    private final CellStyle decimal;
    private final CellStyle date;
    private final CellStyle dateTime;
    private final int columns;
    private int next;

    public StockSheetWriter(String sheetName, List<String> headers) {
        this.sheet = workbook.createSheet(StockDocumentRenderer.safeSheetName(sheetName));
        this.columns = headers.size();
        XSSFFont font = (XSSFFont) workbook.createFont();
        font.setBold(true);
        font.setColor(new XSSFColor(NAVY, null));
        XSSFCellStyle head = (XSSFCellStyle) workbook.createCellStyle();
        head.setFont(font);
        head.setFillForegroundColor(new XSSFColor(PALE, null));
        head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        integer = workbook.createCellStyle();
        integer.setDataFormat(workbook.createDataFormat().getFormat("#,##0"));
        decimal = workbook.createCellStyle();
        decimal.setDataFormat(workbook.createDataFormat().getFormat("#,##0.00"));
        date = workbook.createCellStyle();
        date.setDataFormat(workbook.createDataFormat().getFormat("dd/mm/yyyy"));
        dateTime = workbook.createCellStyle();
        dateTime.setDataFormat(workbook.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));
        Row row = sheet.createRow(next++);
        for (int c = 0; c < headers.size(); c++) {
            Cell cell = row.createCell(c);
            cell.setCellValue(headers.get(c));
            cell.setCellStyle(head);
            sheet.setColumnWidth(c, 18 * 256);
        }
        sheet.createFreezePane(0, 1);
    }

    public void row(Object... values) {
        Row row = sheet.createRow(next++);
        for (int c = 0; c < values.length && c < columns; c++) {
            Object v = values[c];
            if (v == null) {
                continue;
            }
            Cell cell = row.createCell(c);
            switch (v) {
                case Integer i -> { cell.setCellValue(i); cell.setCellStyle(integer); }
                case Long l -> { cell.setCellValue(l); cell.setCellStyle(integer); }
                case Number n -> { cell.setCellValue(n.doubleValue()); cell.setCellStyle(decimal); }
                case LocalDateTime d -> { cell.setCellValue(d); cell.setCellStyle(dateTime); }
                case LocalDate d -> { cell.setCellValue(d); cell.setCellStyle(date); }
                case Boolean b -> cell.setCellValue(b ? "Oui" : "Non");
                default -> cell.setCellValue(v.toString());
            }
        }
    }

    public void columnWidth(int column, int chars) {
        sheet.setColumnWidth(column, chars * 256);
    }

    public void write(OutputStream out) throws IOException {
        workbook.write(out);
    }

    @Override
    public void close() {
        try {
            workbook.close();
        } catch (IOException ignored) {
            // fichiers temporaires SXSSF déjà libérés
        }
    }
}
