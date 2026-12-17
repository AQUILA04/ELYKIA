package com.optimize.elykia.sale.application;

import com.optimize.elykia.sale.domain.SaleCancellationFile;
import com.optimize.elykia.sale.domain.SaleCancellationOutboxEntry;
import com.optimize.elykia.sale.domain.SaleCancellationRun;
import com.optimize.elykia.shared.domain.MonthlyReportOutboxStatus;
import com.optimize.elykia.sale.domain.SaleCancellationFileType;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCancellationFileRepository;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCancellationOutboxEntryRepository;
import com.optimize.elykia.finance.application.MonthlyReportStorageService;
import com.optimize.elykia.shared.storage.FileSpool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class SaleCancellationStorageService {

    private final MonthlyReportStorageService minioStorageService;
    private final SaleCancellationFileRepository fileRepository;
    private final SaleCancellationOutboxEntryRepository outboxRepository;
    private final FileSpool fileSpool;

    public boolean isMinioAvailable() {
        return minioStorageService.isAvailable();
    }

    public SaleCancellationFile storeFile(
            SaleCancellationRun run,
            String fileName,
            SaleCancellationFileType fileType,
            byte[] content,
            Long creditId,
            String creditReference,
            String clientName,
            Double amount) {

        String storageBucket = minioStorageService.getReportsBucket();
        int year = run.getStartDate().getYear();
        int month = run.getStartDate().getMonthValue();
        String storageKey = String.format("cancellations/%d/%02d/run_%d/%s", year, month, run.getId(), fileName);

        boolean uploadedToMinio = false;
        if (minioStorageService.isAvailable()) {
            try {
                minioStorageService.upload(storageKey, content);
                uploadedToMinio = true;
                log.info("Fichier d'audit téléversé sur MinIO avec succès: {}", storageKey);
            } catch (Exception e) {
                log.warn("Échec upload MinIO pour {}, bascule en fallback local: {}", storageKey, e.getMessage());
            }
        } else {
            log.warn("MinIO indisponible, stockage local et mise en outbox pour {}", storageKey);
        }

        if (!uploadedToMinio) {
            spoolAndRecordOutbox(run, fileType, storageKey, fileName, content);
        }

        SaleCancellationFile fileRecord = new SaleCancellationFile();
        fileRecord.setRun(run);
        fileRecord.setFileName(fileName);
        fileRecord.setFileType(fileType);
        fileRecord.setStorageBucket(storageBucket);
        fileRecord.setStorageKey(storageKey);
        fileRecord.setCreditId(creditId);
        fileRecord.setCreditReference(creditReference);
        fileRecord.setClientName(clientName);
        fileRecord.setAmount(amount);

        return fileRepository.save(fileRecord);
    }

    private void spoolAndRecordOutbox(
            SaleCancellationRun run,
            SaleCancellationFileType fileType,
            String storageKey,
            String fileName,
            byte[] content) {
        try {
            SaleCancellationOutboxEntry outbox = new SaleCancellationOutboxEntry();
            outbox.setRun(run);
            outbox.setFileType(fileType);
            outbox.setStorageKey(storageKey);
            outbox.setLocalFilePath(fileSpool.put(content));
            outbox.setStatus(MonthlyReportOutboxStatus.PENDING);
            outbox.setRetryCount(0);
            outboxRepository.save(outbox);
            log.info("Fichier d'audit mis en attente de dépôt: {}", storageKey);
        } catch (Exception e) {
            log.error("Erreur critique lors de la mise en attente du fichier {}: {}", fileName, e.getMessage(), e);
            throw new RuntimeException("Impossible d'archiver le PDF d'audit : " + fileName, e);
        }
    }

    public byte[] downloadFile(SaleCancellationFile file) {
        // Tente de télécharger depuis MinIO en priorité
        if (minioStorageService.isAvailable()) {
            try {
                return minioStorageService.download(file.getStorageKey());
            } catch (Exception e) {
                log.warn("MinIO download échoué pour {}: {}", file.getStorageKey(), e.getMessage());
            }
        }

        // Pas encore déposé : lecture du tampon, puis d'un ancien fichier local
        try {
            var pending = outboxRepository.findFirstByStorageKeyOrderByIdDesc(file.getStorageKey());
            if (pending.isPresent() && pending.get().getStatus() != MonthlyReportOutboxStatus.DONE) {
                return fileSpool.read(pending.get().getLocalFilePath());
            }
        } catch (Exception e) {
            log.error("Erreur lors de la lecture du fichier en attente {}: {}", file.getFileName(), e.getMessage());
        }

        throw new RuntimeException("Fichier d'audit indisponible pour le moment (" + file.getFileName() + ")");
    }
}
