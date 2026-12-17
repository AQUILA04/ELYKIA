package com.optimize.elykia.reporting.application;

import com.optimize.elykia.finance.application.MonthlyReportStorageService;
import com.optimize.elykia.client.storage.ReportObjectKeyBuilder;
import com.optimize.elykia.reporting.domain.MonthlyReportFile;
import com.optimize.elykia.reporting.domain.MonthlyReportRun;
import com.optimize.elykia.reporting.domain.MonthlyReportFileType;
import com.optimize.elykia.reporting.infrastructure.persistence.MonthlyReportFileRepository;
import com.optimize.elykia.reporting.infrastructure.persistence.MonthlyReportRunRepository;
import com.optimize.elykia.shared.storage.FileSpool;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MonthlyReportPdfPersistenceServiceTest {

    @Mock
    private MonthlyReportRunRepository runRepository;
    @Mock
    private MonthlyReportFileRepository fileRepository;
    @Mock
    private MonthlyReportStorageService storageService;
    @Mock
    private MonthlyReportOutboxService outboxService;
    @Mock
    private ReportObjectKeyBuilder objectKeyBuilder;
    @Mock
    private FileSpool fileSpool;
    @InjectMocks
    private MonthlyReportPdfPersistenceService service;
    @Captor
    private ArgumentCaptor<MonthlyReportFile> fileCaptor;
    @Captor
    private ArgumentCaptor<String> localFilePathCaptor;

    @Test
    void persistOrQueuePdf_uploadsAvailableStorageAndPersistsFileMetadata() {
        // Given
        MonthlyReportRun run = run(2026, 8);
        byte[] content = new byte[]{1, 2, 3};
        when(runRepository.findById(100L)).thenReturn(Optional.of(run));
        when(objectKeyBuilder.buildGeneralFileName(2026, 8)).thenReturn("rapport-general-aout.pdf");
        when(storageService.isAvailable()).thenReturn(true);
        when(storageService.getReportsBucket()).thenReturn("monthly-reports");

        // When
        service.persistOrQueuePdf(100L, MonthlyReportFileType.GENERAL, null, "2026/08/general.pdf", content);

        // Then
        verify(storageService).upload("2026/08/general.pdf", content);
        verify(fileRepository).save(fileCaptor.capture());
        MonthlyReportFile file = fileCaptor.getValue();
        assertEquals(run, file.getRun());
        assertEquals(MonthlyReportFileType.GENERAL, file.getReportType());
        assertEquals("monthly-reports", file.getStorageBucket());
        assertEquals("2026/08/general.pdf", file.getStorageKey());
        assertEquals("rapport-general-aout.pdf", file.getFileName());
    }

    @Test
    void persistOrQueuePdf_queuesSharedCopyWhenStorageIsUnavailable() {
        // Given
        MonthlyReportRun run = run(2026, 8);
        byte[] content = new byte[]{9, 8, 7};
        when(runRepository.findById(101L)).thenReturn(Optional.of(run));
        when(objectKeyBuilder.buildCommercialFileName(2026, 8, "collector.a"))
                .thenReturn("rapport-collector-a.pdf");
        when(storageService.isAvailable()).thenReturn(false);
        when(storageService.getReportsBucket()).thenReturn("monthly-reports");
        when(fileSpool.put(content)).thenReturn("spool:abc");

        // When
        service.persistOrQueuePdf(101L, MonthlyReportFileType.COMMERCIAL, "collector.a", "2026/08/collector-a.pdf", content);

        // Then
        verify(outboxService).enqueue(eq(run), eq(MonthlyReportFileType.COMMERCIAL), eq("collector.a"),
                eq("monthly-reports"), eq("2026/08/collector-a.pdf"), localFilePathCaptor.capture());
        assertEquals("spool:abc", localFilePathCaptor.getValue());
    }

    private MonthlyReportRun run(int year, int month) {
        MonthlyReportRun run = new MonthlyReportRun();
        run.setYear(year);
        run.setMonth(month);
        return run;
    }
}
