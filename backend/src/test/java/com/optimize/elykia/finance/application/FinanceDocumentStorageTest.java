package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.client.storage.MinioProperties;
import com.optimize.elykia.client.storage.MinioStorageService;
import com.optimize.elykia.finance.domain.FinanceDocumentOutboxEntry;
import com.optimize.elykia.finance.infrastructure.persistence.FinanceDocumentOutboxRepository;
import com.optimize.elykia.shared.domain.MonthlyReportOutboxStatus;
import com.optimize.elykia.shared.storage.FileSpool;
import com.optimize.elykia.shared.storage.TestFileSpools;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FinanceDocumentStorageTest {

    @TempDir
    Path root;

    private final FileSpool spool = TestFileSpools.inMemory();

    @Test
    void aTextFileIsRejected() {
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> storage(mock(MinioStorageService.class), mock(FinanceDocumentOutboxRepository.class))
                        .requireSupported(new FinanceDocument("note.txt", "text/plain", new byte[] {1})));
        assertTrue(error.getMessage().contains("JPEG"));
    }

    @Test
    void aFileOverFiveMegabytesIsRejected() {
        byte[] heavy = new byte[FinanceDocumentStorage.MAX_BYTES + 1];
        CustomValidationException error = assertThrows(CustomValidationException.class,
                () -> storage(mock(MinioStorageService.class), mock(FinanceDocumentOutboxRepository.class))
                        .requireSupported(new FinanceDocument("recu.jpg", "image/jpeg", heavy)));
        assertTrue(error.getMessage().contains("5 Mo"));
    }

    @Test
    void aMinioOutageKeepsTheExpenseAndASharedCopy() throws Exception {
        MinioStorageService minio = mock(MinioStorageService.class);
        when(minio.isAvailable()).thenReturn(false);
        FinanceDocumentOutboxRepository outbox = mock(FinanceDocumentOutboxRepository.class);
        when(outbox.findByObjectKey(any())).thenReturn(Optional.empty());
        when(outbox.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        byte[] content = new byte[] {1, 2, 3};
        storage(minio, outbox).store("finance/expenses/4/9/receipt", new FinanceDocument("recu.jpg", "image/jpeg", content));

        ArgumentCaptor<FinanceDocumentOutboxEntry> saved = ArgumentCaptor.forClass(FinanceDocumentOutboxEntry.class);
        verify(outbox).save(saved.capture());
        assertArrayEquals(content, spool.read(saved.getValue().getLocalFilePath()));
    }

    @Test
    void aReceiptLeftOnDiskByAnOlderVersionStillOpens() throws Exception {
        Path file = root.resolve("finance/bank-deposits/4/3/slip");
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[] {9, 8});
        FinanceDocumentOutboxEntry entry = new FinanceDocumentOutboxEntry();
        entry.setObjectKey("finance/bank-deposits/4/3/slip");
        entry.setLocalFilePath(file.toString());
        entry.setStatus(MonthlyReportOutboxStatus.PENDING);
        MinioStorageService minio = mock(MinioStorageService.class);
        when(minio.downloadObject(any(), any())).thenThrow(new IllegalStateException("indisponible"));
        FinanceDocumentOutboxRepository outbox = mock(FinanceDocumentOutboxRepository.class);
        when(outbox.findByObjectKey("finance/bank-deposits/4/3/slip")).thenReturn(Optional.of(entry));

        byte[] opened = storage(minio, outbox).read("finance/bank-deposits/4/3/slip");

        assertArrayEquals(new byte[] {9, 8}, opened);
        assertEquals(MonthlyReportOutboxStatus.PENDING, entry.getStatus());
    }

    private FinanceDocumentStorage storage(MinioStorageService minio, FinanceDocumentOutboxRepository outbox) {
        return new FinanceDocumentStorage(minio, mock(MinioProperties.class), outbox, spool);
    }
}
