package com.optimize.elykia.reporting.web;

import com.lowagie.text.DocumentException;
import com.optimize.common.entities.util.DateUtils;
import com.optimize.elykia.finance.application.AccountingDayService;
import com.optimize.elykia.reporting.application.ItemReleaseStorage;
import com.optimize.elykia.reporting.application.PdfService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/pdf")
@Slf4j
@CrossOrigin
public class PdfController {
    private final AccountingDayService accountingDayService;
    private final PdfService pdfService;
    private final ItemReleaseStorage itemReleases;

    @GetMapping("/list-today-files")
    public List<String> listTodayFiles() {
        return itemReleases.list(todayFolder());
    }

    @GetMapping("/download/{filename}")
    public ResponseEntity<Resource> downloadFile(@PathVariable String filename) {
        byte[] content = itemReleases.read(todayFolder(), filename);
        if (content == null) return ResponseEntity.notFound().build();
        return attachment(filename, MediaType.APPLICATION_PDF, content);
    }

    @GetMapping("/list-old-files")
    public List<String> listOldFolders() {
        String today = todayFolder();
        return itemReleases.days().stream().filter(day -> !day.equals(today)).toList();
    }

    @GetMapping("/download-all-today")
    public ResponseEntity<Resource> downloadAllToday() throws IOException {
        String today = todayFolder();
        return zip(today, itemReleases.list(today), "all-today-pdfs.zip");
    }

    @PostMapping("/download-selected")
    public ResponseEntity<Resource> downloadSelected(@RequestBody List<String> filenames) throws IOException {
        return zip(todayFolder(), filenames, "selected-pdfs.zip");
    }


    @GetMapping("/download-by-release-date/{releaseDate}")
    public ResponseEntity<Resource> downloadAllByReleaseDate(@PathVariable String releaseDate) throws IOException {
        return zip(releaseDate, itemReleases.list(releaseDate), "SORTIE_ARTICLES_" + releaseDate + ".zip");
    }

    private String todayFolder() {
        return DateUtils.simpleDateFormat(accountingDayService.getOpenAccountingDate()).replaceAll(" ", "-");
    }

    private ResponseEntity<Resource> zip(String day, List<String> filenames, String zipName) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        int entries = 0;
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            for (String filename : filenames) {
                byte[] content = itemReleases.read(day, filename);
                if (content == null) continue;
                zos.putNextEntry(new ZipEntry(filename));
                zos.write(content);
                zos.closeEntry();
                entries++;
            }
        }
        if (entries == 0) return ResponseEntity.notFound().build();
        return attachment(zipName, MediaType.APPLICATION_OCTET_STREAM, baos.toByteArray());
    }

    private static ResponseEntity<Resource> attachment(String filename, MediaType type, byte[] content) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(type)
                .body(new InputStreamResource(new ByteArrayInputStream(content)));
    }

    @GetMapping("/download-reception/{id}")
    public ResponseEntity<Resource> downloadStockReceptionPdf(@PathVariable Long id) throws DocumentException {
        InputStream resource = pdfService.generateStockReceptionPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=RECEPTION_" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(new InputStreamResource(resource));
    }

    @GetMapping("/download-receptions-by-date")
    public ResponseEntity<Resource> downloadStockReceptionsByDate(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) throws DocumentException {
        InputStream resource = pdfService.generateStockReceptionsDailyPdf(date);
        String filename = "RECEPTIONS_" + date + ".pdf";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(MediaType.APPLICATION_PDF)
                .body(new InputStreamResource(resource));
    }
}
