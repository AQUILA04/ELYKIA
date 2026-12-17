package com.optimize.elykia.sale.application;

import com.optimize.elykia.sale.domain.SaleCancellationOutboxEntry;
import com.optimize.elykia.shared.domain.MonthlyReportOutboxStatus;
import com.optimize.elykia.sale.infrastructure.persistence.SaleCancellationOutboxEntryRepository;
import com.optimize.elykia.finance.application.MonthlyReportStorageService;
import com.optimize.elykia.shared.storage.FileSpool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class SaleCancellationOutboxRetryScheduler {

    private static final int MAX_RETRIES = 5;

    private final MonthlyReportStorageService minioStorageService;
    private final SaleCancellationOutboxEntryRepository outboxRepository;
    private final FileSpool fileSpool;

    @Scheduled(fixedDelay = 300_000) // toutes les 5 minutes
    @SchedulerLock(name = "retrySaleCancellationUploads", lockAtLeastFor = "PT4M", lockAtMostFor = "PT30M")
    public void retryPendingUploads() {
        if (!minioStorageService.isAvailable()) {
            return;
        }

        List<SaleCancellationOutboxEntry> entries = outboxRepository.findByStatusInAndRetryCountLessThan(
                List.of(MonthlyReportOutboxStatus.PENDING, MonthlyReportOutboxStatus.FAILED,
                        MonthlyReportOutboxStatus.UPLOADING),
                MAX_RETRIES);

        if (entries.isEmpty()) {
            return;
        }

        log.info("Traitement de {} entrée(s) outbox d'annulation de vente en attente", entries.size());

        for (SaleCancellationOutboxEntry entry : entries) {
            try {
                entry.setStatus(MonthlyReportOutboxStatus.UPLOADING);
                entry.setLastAttemptAt(LocalDateTime.now());
                outboxRepository.save(entry);

                byte[] content = fileSpool.read(entry.getLocalFilePath());
                minioStorageService.upload(entry.getStorageKey(), content);

                entry.setStatus(MonthlyReportOutboxStatus.DONE);
                outboxRepository.save(entry);

                // Libération du tampon après upload réussi
                fileSpool.delete(entry.getLocalFilePath());
                log.info("Upload outbox réussi pour le fichier {}", entry.getStorageKey());
            } catch (Exception e) {
                log.error("Échec du retry outbox pour {}: {}", entry.getStorageKey(), e.getMessage());
                entry.setRetryCount(entry.getRetryCount() + 1);
                entry.setStatus(entry.getRetryCount() >= MAX_RETRIES ? MonthlyReportOutboxStatus.FAILED : MonthlyReportOutboxStatus.PENDING);
                entry.setErrorMessage(e.getMessage());
                outboxRepository.save(entry);
            }
        }
    }
}
