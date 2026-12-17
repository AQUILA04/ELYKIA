package com.optimize.elykia.client.outbox;

import com.optimize.elykia.client.enumeration.PhotoType;
import com.optimize.elykia.shared.storage.FileSpool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class PhotoOutboxService {

    private final PhotoOutboxRepository outboxRepository;

    private final FileSpool fileSpool;

    @Transactional
    public void saveFallback(Long clientId, PhotoType type, byte[] bytes) {
        PhotoOutboxEntry entry = new PhotoOutboxEntry();
        entry.setClientId(clientId);
        entry.setPhotoType(type);
        entry.setLocalFilePath(fileSpool.put(bytes));
        entry.setStatus(OutboxStatus.PENDING);
        outboxRepository.save(entry);

        log.info("Photo outbox entry saved: clientId={}, type={}", clientId, type);
    }
}
