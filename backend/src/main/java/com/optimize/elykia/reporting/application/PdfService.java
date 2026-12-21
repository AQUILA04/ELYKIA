package com.optimize.elykia.reporting.application;

import com.optimize.elykia.shared.pdf.PdfDocumentIdentity;
import com.optimize.elykia.shared.pdf.UnitPriceVisibility;
import com.lowagie.text.DocumentException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.entities.util.DateUtils;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.reporting.web.dto.InventoryControlPdfDto;
import com.optimize.elykia.reporting.web.dto.ItemReleaseSheetDto;
import com.optimize.elykia.reporting.web.dto.PrintOperationDto;
import com.optimize.elykia.sale.web.dto.DailyUnrecoveredCreditDto;
import com.optimize.elykia.inventory.web.dto.StockReceptionDto;
import com.optimize.elykia.inventory.web.dto.StockReceptionsDailyPdfDto;
import com.optimize.elykia.inventory.domain.Inventory;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.application.CreditService;
import com.optimize.elykia.inventory.application.InventoryService;
import com.optimize.elykia.inventory.application.StockReceptionService;
import com.optimize.elykia.sale.application.OrderService;
import com.optimize.elykia.finance.application.AccountingDayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.xhtmlrenderer.pdf.ITextRenderer;

import java.io.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

import com.optimize.elykia.sale.web.dto.RestockNeededDto;

@Service
@RequiredArgsConstructor
@Slf4j
public class PdfService implements com.optimize.elykia.tontine.api.TontineHtmlPdfPort {
    private final TemplateEngine templateEngine;
    private final CreditService creditService;
    private final UserService userService;
    private final ReportService reportService;
    private final AccountingDayService accountingDayService;
    private final OrderService orderService;
    private final InventoryService inventoryService;
    private final StockReceptionService stockReceptionService;
    private final ItemReleaseStorage itemReleaseStorage;

    public InputStream generateRestockNeededPdf() throws DocumentException {
        List<RestockNeededDto> data = orderService.getRestockNeededReportData();
        if (data.isEmpty()) {
            throw new ResourceNotFoundException("Aucun article ne nécessite de réapprovisionnement pour le moment.");
        }

        Context context = new Context();
        UnitPriceVisibility.apply(context);
        context.setVariable("restockItems", data);

        String html = templateEngine.process("restock-needed-report", context);
        return generatePdfFromHtml(html, "RAPPORT_REAPPROVISIONNEMENT");
    }



    public InputStream generatePdfFromHtml(String html, String username) throws DocumentException {
        return new ByteArrayInputStream(renderPdf(html));
    }

    private byte[] renderPdf(String html) throws DocumentException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ITextRenderer renderer = new ITextRenderer();
        renderer.setDocumentFromString(html);
        renderer.layout();
        renderer.createPDF(outputStream);
        return outputStream.toByteArray();
    }

    public String generateHtmlFromTemplate(PrintOperationDto operationDto) {
        if (Objects.isNull(operationDto.getTotalElements()) || operationDto.getTotalElements() <= 0) {
            throw new ResourceNotFoundException("Aucune donnée disponible pour télécharger !");
        }
        Context context = new Context();
        UnitPriceVisibility.apply(context);
        PdfDocumentIdentity.applyTo(context, "Opération journalière");
        context.setVariable("operation", operationDto);
        context.setVariable("companyName", PdfDocumentIdentity.current().companyName());
        return templateEngine.process("daily-operation-print", context);
    }

    public String generateItemReleaseHtmlFromTemplate(ItemReleaseSheetDto dto) {
        if (Objects.isNull(dto) || Objects.isNull(dto.getArticles()) || dto.getArticles().isEmpty()) {
            throw new ResourceNotFoundException("Aucune donnée disponible pour télécharger !");
        }
        Context context = new Context();
        UnitPriceVisibility.apply(context);
        PdfDocumentIdentity.applyTo(context, "Fiche de sortie d'articles");
        context.setVariable("item", dto);
        context.setVariable("companyName", PdfDocumentIdentity.current().companyName());
        return templateEngine.process("item-release-sheet", context);
    }
    
    public String generateStockReceptionHtmlFromTemplate(StockReceptionDto dto) {
        Context context = new Context();
        UnitPriceVisibility.apply(context);
        context.setVariable("reception", dto);
        PdfDocumentIdentity.applyTo(context, "Fiche de réception de stock");
        context.setVariable("companyName", PdfDocumentIdentity.current().companyName());
        context.setVariable("generationDate",
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
        return templateEngine.process("stock-reception-sheet", context);
    }

    public String generateStockReceptionsDailyHtmlFromTemplate(StockReceptionsDailyPdfDto dto) {
        if (Objects.isNull(dto) || Objects.isNull(dto.getReceptionDate())) {
            throw new ResourceNotFoundException("Aucune donnée disponible pour télécharger !");
        }
        Context context = new Context();
        UnitPriceVisibility.apply(context);
        context.setVariable("daily", dto);
        PdfDocumentIdentity.applyTo(context, "Entrées de stock du jour");
        context.setVariable("companyName", PdfDocumentIdentity.current().companyName());
        context.setVariable("generationDate",
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
        return templateEngine.process("stock-receptions-daily-sheet", context);
    }

    public InputStream printDailyOperationPdf() throws DocumentException {
        List<DailyUnrecoveredCreditDto> credits = creditService.getCreditByCollector();
        PrintOperationDto dto = PrintOperationDto.from(credits, userService.getCurrentUser().getUsername());
        String html = generateHtmlFromTemplate(dto);
        return generatePdfFromHtml(html, dto.getCollector());
    }

    public InputStream printItemReleaseSheetPdf(String collector, LocalDate releaseDate)  throws DocumentException  {
        ItemReleaseSheetDto dto = reportService.getItemReleaseSheetByCollector(collector, releaseDate);
        String html = generateItemReleaseHtmlFromTemplate(dto);
        return generatePdfFromHtml(html, "FICHE_SORTIE_ARTICLES_" + collector);
    }
    
    public InputStream generateStockReceptionPdf(Long receptionId) throws DocumentException {
        StockReceptionDto dto = stockReceptionService.getReceptionByIdWithItems(receptionId);
        String html = generateStockReceptionHtmlFromTemplate(dto);
        return generatePdfFromHtml(html, "RECEPTION_" + dto.getReference());
    }

    public InputStream generateStockReceptionsDailyPdf(LocalDate date) throws DocumentException {
        StockReceptionsDailyPdfDto dto = stockReceptionService.buildDailyReceptionsPdf(date);
        String html = generateStockReceptionsDailyHtmlFromTemplate(dto);
        String filename = "RECEPTIONS_" + date.format(DateTimeFormatter.ISO_LOCAL_DATE);
        return generatePdfFromHtml(html, filename);
    }

    /**
     * Génère un PDF de fiche de sortie d'articles et le dépose dans le stockage partagé
     * @param collector le nom du collecteur
     * @return la clé de l'objet déposé
     * @throws DocumentException en cas d'erreur lors de la génération du PDF
     */
    @Transactional
    public String saveItemReleaseSheetPdf(String collector, LocalDate releaseDate) throws DocumentException {
        ItemReleaseSheetDto dto = reportService.getItemReleaseSheetByCollector(collector, releaseDate);
        String html = generateItemReleaseHtmlFromTemplate(dto);
        releaseDate = Objects.nonNull(releaseDate) ? releaseDate : LocalDate.now();
        String dateFormat = DateUtils.simpleDateFormat(releaseDate).replaceAll(" ","-");

        // Création du nom de fichier avec date et heure
        String filename;
        if ("TOUT".equals(collector)) {
            filename = "FICHE_TOTAL_SORTIE_ARTICLES_" + dateFormat + ".pdf";
        } else {
            filename = "FICHE_SORTIE_ARTICLES_" + collector + "_" + dateFormat + ".pdf";
        }

        String key = itemReleaseStorage.save(dateFormat, filename, renderPdf(html));
        log.info("PDF sauvegardé avec succès: {}", key);
        return key;
    }

    @Transactional
    public String generateItemReleasePDfForCurrentDate() {
        LocalDate now = accountingDayService.getOpenAccountingDate();
        this.reportService.getSaleSearchQueryRepository()
                .getCollectorWhoReleaseItemCurrentDate(now, ClientType.PROMOTER)
                .forEach(collector -> {
                    try {
                        saveItemReleaseSheetPdf(collector, now);
                    } catch (DocumentException e) {
                        throw new RuntimeException(e);
                    }
                });
        try {
            saveItemReleaseSheetPdf("TOUT", now);
        } catch (DocumentException e) {
            throw new RuntimeException(e);
        }

        this.reportService.getCreditRepository().updateReleasePrinted(now);
        return "success:true";
    }

    public String generateItemReleasePDfForReleaseDate(LocalDate releaseDate) {
        this.reportService.getSaleSearchQueryRepository()
                .getCollectorWhoReleaseItemByReleaseDate(releaseDate, ClientType.PROMOTER)
                .forEach(collector -> {
                    try {
                        saveItemReleaseSheetPdf(collector, null);
                    } catch (DocumentException e) {
                        throw new RuntimeException(e);
                    }
                });
        try {
            saveItemReleaseSheetPdf("TOUT", null);
        } catch (DocumentException e) {
            throw new RuntimeException(e);
        }

        this.reportService.getCreditRepository().updateReleasePrinted(releaseDate);
        return "success:true";
    }

    public void generateReleasePrintedByDate() {
        List<LocalDate> releaseDates = reportService.getSaleSearchQueryRepository().getAllNotPrintedReleaseDate();
        releaseDates.stream()
                .filter(date -> LocalDate.now().isEqual(date))
                .forEach(this::generateItemReleasePDfForReleaseDate);
    }

    public String generateInventoryControlHtmlFromTemplate(InventoryControlPdfDto dto) {
        if (Objects.isNull(dto) || Objects.isNull(dto.getItems()) || dto.getItems().isEmpty()) {
            throw new ResourceNotFoundException("Aucune donnée disponible pour télécharger !");
        }
        Context context = new Context();
        UnitPriceVisibility.apply(context);
        PdfDocumentIdentity.applyTo(context, "Fiche de contrôle d'inventaire");
        context.setVariable("inventory", dto);
        return templateEngine.process("inventory-control-sheet", context);
    }

    public InputStream generateInventoryControlPdf(Long inventoryId) throws DocumentException {
        Inventory inventory = inventoryService.getInventoryById(inventoryId);
        List<com.optimize.elykia.inventory.web.dto.InventoryItemDto> items = inventoryService.getInventoryItems(inventoryId);

        InventoryControlPdfDto dto = new InventoryControlPdfDto();
        dto.setInventoryId(inventory.getId());
        dto.setInventoryDate(inventory.getInventoryDate());
        dto.setCreatedBy(inventory.getCreatedByUser());

        List<InventoryControlPdfDto.InventoryItemPdfDto> pdfItems = new java.util.ArrayList<>();
        int index = 1;
        for (com.optimize.elykia.inventory.web.dto.InventoryItemDto item : items) {
            InventoryControlPdfDto.InventoryItemPdfDto pdfItem = new InventoryControlPdfDto.InventoryItemPdfDto();
            pdfItem.setIndex(index++);
            pdfItem.setArticleName(item.getArticleName());
            pdfItem.setMarque(item.getArticleMarque());
            pdfItem.setModel(item.getArticleModel());
            pdfItem.setType(item.getArticleType());
            pdfItem.setSystemQuantity(item.getSystemQuantity());
            pdfItem.setPhysicalQuantity(item.getPhysicalQuantity());
            pdfItem.setDifference(item.getDifference());
            pdfItem.setStatus(item.getStatus() != null ? item.getStatus().toString() : "");
            pdfItems.add(pdfItem);
        }
        dto.setItems(pdfItems);

        String html = generateInventoryControlHtmlFromTemplate(dto);
        return generatePdfFromHtml(html, "FICHE_CONTROLE_INVENTAIRE_" + inventoryId);
    }
}
