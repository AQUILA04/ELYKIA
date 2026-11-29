package com.optimize.elykia.inventory.web;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** Réponses de téléchargement des documents du stock (PDF, Excel). */
final class StockFileResponses {

    static final MediaType XLSX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private StockFileResponses() {
    }

    static ResponseEntity<byte[]> pdf(byte[] body, String baseName) {
        return file(body, baseName + ".pdf", MediaType.APPLICATION_PDF);
    }

    static ResponseEntity<byte[]> xlsx(byte[] body, String baseName) {
        return file(body, baseName + ".xlsx", XLSX);
    }

    static String attachment(String filename) {
        return ContentDisposition.attachment().filename(sanitize(filename), StandardCharsets.UTF_8).build().toString();
    }

    private static ResponseEntity<byte[]> file(byte[] body, String filename, MediaType type) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, attachment(filename))
                .header(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION)
                .contentType(type)
                .contentLength(body.length)
                .body(body);
    }

    static String sanitize(String filename) {
        return filename.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
