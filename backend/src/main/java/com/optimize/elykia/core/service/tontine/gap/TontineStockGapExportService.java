package com.optimize.elykia.core.service.tontine.gap;

import com.optimize.elykia.core.dto.tontine.gap.TontineStockGapDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineStockGapMembersDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineStockGapLineDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineWarehouseGapDto;
import com.optimize.elykia.core.dto.tontine.gap.TontineWarehouseGapLineDto;
import com.optimize.elykia.core.service.report.PdfHtmlRenderer;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TontineStockGapExportService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TontineStockGapService gapService;
    private final PdfHtmlRenderer pdfHtmlRenderer;

    public byte[] gapPdf(LocalDate date, boolean unplanned, String commercial, String statuses) {
        TontineStockGapDto gap = gapService.gap(date, unplanned, commercial, statuses);
        StringBuilder html = new StringBuilder();
        html.append("<html><head><meta charset=\"UTF-8\"/><style>")
                .append("body{font-family:Helvetica,Arial,sans-serif;color:#0a2472;font-size:11px;}")
                .append("h1{font-size:16px;margin:0 0 4px;} p{margin:0 0 10px;color:#64748b;}")
                .append("table{width:100%;border-collapse:collapse;} th,td{border:1px solid #e2e8f0;padding:4px 6px;}")
                .append("th{background:#f2f5fc;text-align:left;} td.n{text-align:right;font-variant-numeric:tabular-nums;}")
                .append("</style></head><body>");
        html.append("<h1>Préparer une date</h1><p>")
                .append(esc(dayLabel(gap.date(), gap.unplanned())))
                .append(" · ").append(esc(gap.commercial() == null ? "Tous les commerciaux" : gap.commercial()))
                .append(" · ").append(esc(String.join(", ", gap.statuses())))
                .append(" · stock ").append(gap.year());
        if (gap.truncated()) {
            html.append(" · liste limitée à ").append(TontineStockGapCalculator.MAX_ROWS).append(" lignes");
        }
        html.append("</p><table><thead><tr>")
                .append("<th>Commercial</th><th>Article</th><th>Besoin</th><th>Disponible</th>")
                .append("<th>Promis avant</th><th>En attente</th><th>Validées</th><th>Total manque</th><th>À demander</th>")
                .append("</tr></thead><tbody>");
        for (TontineStockGapLineDto line : gap.lines()) {
            html.append("<tr><td>").append(esc(line.commercial())).append("</td><td>")
                    .append(esc(line.articleName())).append("</td>")
                    .append(num(line.need())).append(num(line.available()))
                    .append(num(line.promisedBefore())).append(num(line.pending())).append(num(line.validated()))
                    .append(num(line.gap())).append(num(line.requestable()))
                    .append("</tr>");
        }
        html.append("</tbody></table><p>Total manque : ").append(gap.totalGap())
                .append(" unités. À demander : ").append(gap.totalRequestable()).append(" unités.</p></body></html>");
        return pdfHtmlRenderer.htmlToPdf(html.toString(), "Préparer une date", PdfHtmlRenderer.FooterStyle.MODERN);
    }

    public byte[] warehousePdf(LocalDate date, boolean unplanned, String statuses) {
        TontineWarehouseGapDto gap = gapService.warehouse(date, unplanned, statuses);
        StringBuilder html = new StringBuilder();
        html.append("<html><head><meta charset=\"UTF-8\"/><style>")
                .append("body{font-family:Helvetica,Arial,sans-serif;color:#0a2472;font-size:11px;}")
                .append("h1{font-size:16px;margin:0 0 4px;} h2{font-size:13px;margin:14px 0 6px;}")
                .append("p{margin:0 0 10px;color:#64748b;}")
                .append("table{width:100%;border-collapse:collapse;} th,td{border:1px solid #e2e8f0;padding:4px 6px;}")
                .append("th{background:#f2f5fc;text-align:left;} td.n{text-align:right;}")
                .append("</style></head><body>");
        html.append("<h1>Manques magasin</h1><p>").append(esc(dayLabel(gap.date(), gap.unplanned()))).append("</p>");
        section(html, "À sortir (demandes créées ou validées)", "À sortir", gap.requested());
        section(html, "Alerte préventive (pas encore demandé, et le magasin n'a pas la quantité)", "Manque commercial", gap.preventive());
        html.append("</body></html>");
        return pdfHtmlRenderer.htmlToPdf(html.toString(), "Manques magasin", PdfHtmlRenderer.FooterStyle.MODERN);
    }

    public void gapExcel(LocalDate date, boolean unplanned, String commercial, String statuses, OutputStream out)
            throws IOException {
        TontineStockGapDto gap = gapService.gap(date, unplanned, commercial, statuses);
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100)) {
            workbook.setCompressTempFiles(true);
            Sheet sheet = workbook.createSheet("Manque");
            header(sheet, "Commercial", "Article", "Besoin", "Disponible", "Promis avant",
                    "En attente", "Validées", "Total manque", "A demander");
            int rowIndex = 1;
            for (TontineStockGapLineDto line : gap.lines()) {
                Row row = sheet.createRow(rowIndex++);
                row.createCell(0).setCellValue(line.commercial());
                row.createCell(1).setCellValue(line.articleName());
                row.createCell(2).setCellValue(line.need());
                row.createCell(3).setCellValue(line.available());
                row.createCell(4).setCellValue(line.promisedBefore());
                row.createCell(5).setCellValue(line.pending());
                row.createCell(6).setCellValue(line.validated());
                row.createCell(7).setCellValue(line.gap());
                row.createCell(8).setCellValue(line.requestable());
            }
            workbook.write(out);
            workbook.dispose();
        }
    }

    public void warehouseExcel(LocalDate date, boolean unplanned, String statuses, OutputStream out) throws IOException {
        TontineWarehouseGapDto gap = gapService.warehouse(date, unplanned, statuses);
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100)) {
            workbook.setCompressTempFiles(true);
            writeWarehouse(workbook.createSheet("A sortir"), "A sortir", gap.requested());
            writeWarehouse(workbook.createSheet("Alerte preventive"), "Manque commercial", gap.preventive());
            workbook.write(out);
            workbook.dispose();
        }
    }

    public byte[] membersPdf(LocalDate date, boolean unplanned, String commercial, String statuses) {
        TontineStockGapMembersDto page = gapService.shortMembersAll(date, unplanned, commercial, statuses);
        StringBuilder html = new StringBuilder();
        html.append("<html><head><meta charset=\"UTF-8\"/><style>")
                .append("body{font-family:Helvetica,Arial,sans-serif;color:#0a2472;font-size:11px;}")
                .append("h1{font-size:16px;margin:0 0 4px;} p{margin:0 0 8px;color:#64748b;}")
                .append("table{width:100%;border-collapse:collapse;margin-bottom:10px;} th,td{border:1px solid #e2e8f0;padding:4px 6px;}")
                .append("th{background:#f2f5fc;text-align:left;} td.n{text-align:right;}")
                .append("</style></head><body><h1>Membres en manque magasin</h1><p>")
                .append(esc(dayLabel(page.date(), page.unplanned())))
                .append(" · ").append(page.total()).append(" commande(s)</p>");
        for (TontineStockGapMembersDto.Order order : page.orders()) {
            html.append("<h2>").append(esc(order.reference())).append(" · ").append(esc(order.memberName()))
                    .append("</h2><p>").append(esc(order.commercial())).append(" · ").append(esc(order.status()))
                    .append(" · ").append(order.missingArticleCount()).append(" article(s) manquant(s)</p>")
                    .append("<table><thead><tr><th>Article</th><th>Commandé</th><th>Manquant</th></tr></thead><tbody>");
            for (TontineStockGapMembersDto.Article article : order.articles()) {
                html.append("<tr><td>").append(esc(article.name())).append("</td>")
                        .append(num(article.orderedQuantity())).append(num(article.missingQuantity())).append("</tr>");
            }
            html.append("</tbody></table>");
        }
        if (page.orders().isEmpty()) {
            html.append("<p>Aucun membre en manque.</p>");
        }
        html.append("</body></html>");
        return pdfHtmlRenderer.htmlToPdf(html.toString(), "Membres en manque", PdfHtmlRenderer.FooterStyle.MODERN);
    }

    public void membersExcel(LocalDate date, boolean unplanned, String commercial, String statuses, OutputStream out)
            throws IOException {
        TontineStockGapMembersDto page = gapService.shortMembersAll(date, unplanned, commercial, statuses);
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(100)) {
            workbook.setCompressTempFiles(true);
            Sheet sheet = workbook.createSheet("Membres");
            header(sheet, "Référence", "Membre", "Commercial", "Date prévue", "Statut",
                    "Articles manquants", "Article", "Quantité commandée", "Quantité manquante");
            int rowIndex = 1;
            for (TontineStockGapMembersDto.Order order : page.orders()) {
                for (TontineStockGapMembersDto.Article article : order.articles()) {
                    Row row = sheet.createRow(rowIndex++);
                    row.createCell(0).setCellValue(order.reference());
                    row.createCell(1).setCellValue(order.memberName());
                    row.createCell(2).setCellValue(order.commercial() == null ? "" : order.commercial());
                    row.createCell(3).setCellValue(order.plannedDate() == null ? "Non planifié" : order.plannedDate().format(DAY));
                    row.createCell(4).setCellValue(order.status());
                    row.createCell(5).setCellValue(order.missingArticleCount());
                    row.createCell(6).setCellValue(article.name());
                    row.createCell(7).setCellValue(article.orderedQuantity());
                    row.createCell(8).setCellValue(article.missingQuantity());
                }
            }
            workbook.write(out);
            workbook.dispose();
        }
    }

    public String membersFileName(LocalDate date, boolean unplanned, String extension) {
        return "membres-manque-" + fileDay(date, unplanned) + "." + extension;
    }

    public String gapFileName(LocalDate date, boolean unplanned, String extension) {
        return "manque-tontine-" + fileDay(date, unplanned) + "." + extension;
    }

    public String warehouseFileName(LocalDate date, boolean unplanned, String extension) {
        return "manques-magasin-" + fileDay(date, unplanned) + "." + extension;
    }

    private static void writeWarehouse(Sheet sheet, String quantityHeader, List<TontineWarehouseGapLineDto> lines) {
        header(sheet, "Article", quantityHeader, "Stock magasin", "Manque");
        int rowIndex = 1;
        for (TontineWarehouseGapLineDto line : lines) {
            Row row = sheet.createRow(rowIndex++);
            row.createCell(0).setCellValue(line.articleName());
            row.createCell(1).setCellValue(line.quantity());
            row.createCell(2).setCellValue(line.warehouseAvailable());
            row.createCell(3).setCellValue(line.shortage());
        }
    }

    private static void header(Sheet sheet, String... titles) {
        Row row = sheet.createRow(0);
        for (int i = 0; i < titles.length; i++) {
            row.createCell(i).setCellValue(titles[i]);
        }
    }

    private static void section(StringBuilder html, String title, String quantityHeader, List<TontineWarehouseGapLineDto> lines) {
        html.append("<h2>").append(esc(title)).append("</h2><table><thead><tr><th>Article</th><th>")
                .append(esc(quantityHeader)).append("</th><th>Stock magasin</th><th>Manque</th></tr></thead><tbody>");
        for (TontineWarehouseGapLineDto line : lines) {
            html.append("<tr><td>").append(esc(line.articleName())).append("</td>")
                    .append(num(line.quantity())).append(num(line.warehouseAvailable())).append(num(line.shortage()))
                    .append("</tr>");
        }
        if (lines.isEmpty()) {
            html.append("<tr><td colspan=\"4\">Aucune ligne.</td></tr>");
        }
        html.append("</tbody></table>");
    }

    private static String num(int value) {
        return "<td class=\"n\">" + value + "</td>";
    }

    private static String dayLabel(LocalDate date, boolean unplanned) {
        return unplanned || date == null ? "Non planifié" : date.format(DAY);
    }

    private static String fileDay(LocalDate date, boolean unplanned) {
        return unplanned || date == null ? "non-planifie" : date.toString();
    }

    private static String esc(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
