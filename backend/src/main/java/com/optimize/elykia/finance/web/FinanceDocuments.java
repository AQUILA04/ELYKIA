package com.optimize.elykia.finance.web;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.finance.application.FinanceDocument;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class FinanceDocuments {

    private FinanceDocuments() {
    }

    static FinanceDocument read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        try {
            return new FinanceDocument(file.getOriginalFilename(), file.getContentType(), file.getBytes());
        } catch (IOException ex) {
            throw new CustomValidationException("Le justificatif n'a pas pu être lu.");
        }
    }

    static ResponseEntity<byte[]> inline(FinanceDocument document) {
        String type = document.contentType() == null || document.contentType().isBlank()
                ? MediaType.APPLICATION_OCTET_STREAM_VALUE
                : document.contentType();
        String name = document.fileName() == null || document.fileName().isBlank() ? "justificatif" : document.fileName();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(type))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(name, StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(document.content());
    }
}
