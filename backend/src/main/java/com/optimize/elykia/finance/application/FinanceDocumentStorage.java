package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.storage.MinioProperties;
import com.optimize.elykia.client.storage.MinioStorageService;
import com.optimize.elykia.finance.domain.FinanceDocumentOutboxEntry;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDocumentOutboxRepository;
import com.optimize.elykia.shared.domain.MonthlyReportOutboxStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class FinanceDocumentStorage {

    static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final int MAX_RETRIES = 5;
    private static final Logger log = LoggerFactory.getLogger(FinanceDocumentStorage.class);

    private final MinioStorageService storage;
    private final MinioProperties properties;
    private final FinanceDocumentOutboxRepository outbox;
    private final Path localRoot;

    public FinanceDocumentStorage(
            MinioStorageService storage,
            MinioProperties properties,
            FinanceDocumentOutboxRepository outbox,
            @Value("${finance.documents.local-path:./outbox/finance-documents}") String localRoot) {
        this.storage = storage;
        this.properties = properties;
        this.outbox = outbox;
        this.localRoot = Path.of(localRoot).toAbsolutePath().normalize();
    }

    public void requireSupported(FinanceDocument document) {
        if (document == null || document.content() == null || document.content().length == 0) {
            throw new CustomValidationException("Joignez le justificatif.");
        }
        if (document.content().length > MAX_BYTES) {
            throw new CustomValidationException("Le justificatif dépasse 5 Mo.");
        }
        if (!allowed(normalize(document.contentType()))) {
            throw new CustomValidationException("Le justificatif doit être une photo JPEG, PNG ou un PDF.");
        }
    }

    public void store(String objectKey, FinanceDocument document) {
        requireSupported(document);
        String contentType = normalize(document.contentType());
        if (upload(objectKey, document.content(), contentType)) {
            return;
        }
        keepLocal(objectKey, contentType, document.content());
    }

    public byte[] read(String objectKey) {
        try {
            byte[] data = storage.downloadObject(properties.getReportsBucket(), objectKey);
            if (data != null && data.length > 0) {
                return data;
            }
        } catch (RuntimeException ex) {
            log.warn("Lecture distante impossible pour {} : {}", objectKey, ex.getMessage());
        }
        return readLocal(objectKey);
    }

    public void dispatchPending() {
        if (!storage.isAvailable()) {
            return;
        }
        List<FinanceDocumentOutboxEntry> pending = outbox.findByStatusInAndRetryCountLessThan(
                List.of(MonthlyReportOutboxStatus.PENDING, MonthlyReportOutboxStatus.FAILED), MAX_RETRIES);
        for (FinanceDocumentOutboxEntry entry : pending) {
            dispatch(entry);
        }
    }

    private void dispatch(FinanceDocumentOutboxEntry entry) {
        try {
            byte[] data = Files.readAllBytes(Path.of(entry.getLocalFilePath()));
            if (!upload(entry.getObjectKey(), data, entry.getContentType())) {
                throw new IOException("dépôt refusé");
            }
            Files.deleteIfExists(Path.of(entry.getLocalFilePath()));
            entry.setStatus(MonthlyReportOutboxStatus.DONE);
            entry.setErrorMessage(null);
            entry.setLastAttemptAt(LocalDateTime.now());
            outbox.save(entry);
        } catch (Exception ex) {
            entry.setRetryCount(entry.getRetryCount() + 1);
            entry.setLastAttemptAt(LocalDateTime.now());
            entry.setErrorMessage(trim(ex.getMessage()));
            entry.setStatus(entry.getRetryCount() >= MAX_RETRIES
                    ? MonthlyReportOutboxStatus.FAILED
                    : MonthlyReportOutboxStatus.PENDING);
            outbox.save(entry);
            log.warn("Reprise du justificatif {} reportée ({}/{})", entry.getObjectKey(), entry.getRetryCount(), MAX_RETRIES);
        }
    }

    private boolean upload(String objectKey, byte[] content, String contentType) {
        if (!storage.isAvailable()) {
            return false;
        }
        try {
            storage.uploadObject(properties.getReportsBucket(), objectKey, content, contentType);
            return true;
        } catch (RuntimeException ex) {
            log.warn("Dépôt du justificatif {} reporté : {}", objectKey, ex.getMessage());
            return false;
        }
    }

    private void keepLocal(String objectKey, String contentType, byte[] content) {
        Path target = localPath(objectKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException ex) {
            throw new CustomValidationException("Le justificatif n'a pas pu être enregistré.");
        }
        FinanceDocumentOutboxEntry entry = outbox.findByObjectKey(objectKey).orElseGet(FinanceDocumentOutboxEntry::new);
        entry.setObjectKey(objectKey);
        entry.setContentType(contentType);
        entry.setLocalFilePath(target.toString());
        entry.setStatus(MonthlyReportOutboxStatus.PENDING);
        entry.setRetryCount(0);
        entry.setErrorMessage(null);
        outbox.save(entry);
    }

    private byte[] readLocal(String objectKey) {
        FinanceDocumentOutboxEntry entry = outbox.findByObjectKey(objectKey).orElse(null);
        if (entry == null || entry.getStatus() == MonthlyReportOutboxStatus.DONE) {
            throw new CustomValidationException("Le justificatif est introuvable.");
        }
        try {
            byte[] data = Files.readAllBytes(Path.of(entry.getLocalFilePath()));
            if (data.length == 0) {
                throw new IOException("fichier vide");
            }
            return data;
        } catch (IOException ex) {
            throw new CustomValidationException("Le justificatif est introuvable.");
        }
    }

    private Path localPath(String objectKey) {
        Path target = localRoot.resolve(objectKey).normalize();
        if (!target.startsWith(localRoot)) {
            throw new CustomValidationException("Le justificatif n'a pas pu être enregistré.");
        }
        return target;
    }

    static String normalize(String contentType) {
        if (contentType == null) {
            return "";
        }
        String value = contentType.trim().toLowerCase();
        int separator = value.indexOf(';');
        return separator < 0 ? value : value.substring(0, separator).trim();
    }

    private static boolean allowed(String contentType) {
        return "image/jpeg".equals(contentType) || "image/png".equals(contentType) || "application/pdf".equals(contentType);
    }

    private static String trim(String message) {
        if (message == null) {
            return null;
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
