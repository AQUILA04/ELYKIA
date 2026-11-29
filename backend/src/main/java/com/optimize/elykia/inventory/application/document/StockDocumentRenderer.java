package com.optimize.elykia.inventory.application.document;

import com.optimize.elykia.shared.pdf.PdfDocumentIdentity;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Rend un {@link StockDocument} en PDF (gabarit unique {@code stock-document.html}, charte marine
 * {@code #0a2472}, pagination n/N) ou en classeur Excel (une feuille, mêmes sections).
 */
@Component
@RequiredArgsConstructor
public class StockDocumentRenderer {

    static final String TEMPLATE = "stock-document";
    /** Au-delà de 8 colonnes, le document passe en paysage pour rester lisible. */
    private static final int WIDE_COLUMNS = 8;
    private static final byte[] NAVY = {(byte) 0x0a, (byte) 0x24, (byte) 0x72};
    private static final byte[] PALE = {(byte) 0xf2, (byte) 0xf5, (byte) 0xfc};

    private final TemplateEngine templateEngine;
    private final PdfHtmlRenderer pdfHtmlRenderer;

    public byte[] toPdf(StockDocument doc) {
        Context context = new Context();
        PdfDocumentIdentity.applyTo(context, doc.title());
        context.setVariable("doc", doc);
        boolean wide = doc.sections().stream().anyMatch(sec -> sec.columns().size() > WIDE_COLUMNS);
        context.setVariable("pageSize", wide ? "A4 landscape" : "A4");
        String html = templateEngine.process(TEMPLATE, context);
        return pdfHtmlRenderer.htmlToPdf(html, PdfDocumentIdentity.footerLabel(doc.title() + " " + doc.reference()));
    }

    public byte[] toXlsx(StockDocument doc) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles st = new Styles(wb);
            Sheet sheet = wb.createSheet(safeSheetName(doc.reference()));
            int r = 0;
            r = writeCell(sheet, r, doc.title() + " — " + doc.reference(), st.title);
            r = writeCell(sheet, r, "Statut : " + doc.statusLabel() + " · Édité le " + doc.generatedAt(), null);
            for (StockDocument.Card card : doc.cards()) {
                StringBuilder sb = new StringBuilder(card.label()).append(" : ").append(card.strong());
                card.lines().forEach(l -> sb.append(" · ").append(l));
                r = writeCell(sheet, r, sb.toString(), null);
            }
            int maxCols = 1;
            for (StockDocument.Section section : doc.sections()) {
                r++;
                r = writeCell(sheet, r, section.title(), st.section);
                Row head = sheet.createRow(r++);
                List<StockDocument.Column> cols = section.columns();
                maxCols = Math.max(maxCols, cols.size());
                for (int c = 0; c < cols.size(); c++) {
                    Cell cell = head.createCell(c);
                    cell.setCellValue(cols.get(c).label());
                    cell.setCellStyle(st.header);
                }
                if (section.rows().isEmpty() && section.emptyMessage() != null) {
                    r = writeCell(sheet, r, section.emptyMessage(), null);
                }
                for (List<String> values : section.rows()) {
                    Row row = sheet.createRow(r++);
                    for (int c = 0; c < values.size() && c < cols.size(); c++) {
                        writeValue(row.createCell(c), values.get(c), cols.get(c).numeric(), st);
                    }
                }
            }
            if (!doc.totals().isEmpty() || doc.grandTotal() != null) {
                r++;
                for (StockDocument.Total t : doc.totals()) {
                    r = writeTotal(sheet, r, t, null, st);
                }
                if (doc.grandTotal() != null) {
                    r = writeTotal(sheet, r, doc.grandTotal(), st.header, st);
                }
            }
            if (doc.notes() != null && !doc.notes().isBlank()) {
                r++;
                writeCell(sheet, r, "Observations : " + doc.notes(), null);
            }
            for (int c = 0; c < maxCols; c++) {
                sheet.setColumnWidth(c, c == 1 ? 40 * 256 : 16 * 256);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Échec de la génération Excel du document " + doc.reference(), e);
        }
    }

    private static int writeCell(Sheet sheet, int r, String text, CellStyle style) {
        Cell cell = sheet.createRow(r).createCell(0);
        cell.setCellValue(text);
        if (style != null) {
            cell.setCellStyle(style);
        }
        return r + 1;
    }

    private static int writeTotal(Sheet sheet, int r, StockDocument.Total t, CellStyle style, Styles st) {
        Row row = sheet.createRow(r);
        Cell label = row.createCell(0);
        label.setCellValue(t.label());
        Cell value = row.createCell(1);
        writeValue(value, t.value(), true, st);
        if (style != null) {
            label.setCellStyle(style);
            value.setCellStyle(style);
        }
        return r + 1;
    }

    /** Les montants sont formatés pour le PDF (« 12 500 ») ; Excel reçoit un vrai nombre quand c'est possible. */
    private static void writeValue(Cell cell, String value, boolean numeric, Styles st) {
        if (numeric && value != null) {
            String compact = value.replace(' ', ' ').replace(" ", "").replace("FCFA", "").replace(',', '.');
            try {
                double d = Double.parseDouble(compact);
                cell.setCellValue(d);
                cell.setCellStyle(d == Math.rint(d) ? st.integer : st.decimal);
                return;
            } catch (NumberFormatException ignored) {
                // valeur non numérique (« — », « 12 / 15 ») : texte
            }
        }
        cell.setCellValue(value != null ? value : "");
    }

    static String safeSheetName(String name) {
        String cleaned = name == null ? "Document" : name.replaceAll("[\\\\/?*\\[\\]:]", "-");
        return cleaned.length() > 31 ? cleaned.substring(0, 31) : cleaned;
    }

    private static final class Styles {
        final CellStyle title;
        final CellStyle section;
        final CellStyle header;
        final CellStyle integer;
        final CellStyle decimal;

        Styles(Workbook wb) {
            XSSFFont titleFont = (XSSFFont) wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleFont.setColor(new XSSFColor(NAVY, null));
            title = wb.createCellStyle();
            title.setFont(titleFont);

            XSSFFont sectionFont = (XSSFFont) wb.createFont();
            sectionFont.setBold(true);
            sectionFont.setColor(new XSSFColor(NAVY, null));
            section = wb.createCellStyle();
            section.setFont(sectionFont);

            XSSFCellStyle h = (XSSFCellStyle) wb.createCellStyle();
            h.setFont(sectionFont);
            h.setFillForegroundColor(new XSSFColor(PALE, null));
            h.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            h.setBorderBottom(BorderStyle.THIN);
            h.setAlignment(HorizontalAlignment.CENTER);
            header = h;

            integer = wb.createCellStyle();
            integer.setDataFormat(wb.createDataFormat().getFormat("#,##0"));
            decimal = wb.createCellStyle();
            decimal.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
        }
    }
}
