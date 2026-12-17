package com.optimize.elykia.shared.storage;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Tampon des outbox quand MinIO ne répond pas. Le contenu est en base : la reprise peut
 * tourner sur n'importe quelle instance.
 * <p>
 * Une référence sans le préfixe {@code spool:} est un chemin écrit sur disque par une version
 * antérieure ; elle reste lisible sur la machine qui porte le fichier.
 */
@Component
public class FileSpool {

    static final String PREFIX = "spool:";

    private final SpooledFileRepository repository;
    private final Clock clock;

    public FileSpool(SpooledFileRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public String put(byte[] content) {
        String ref = PREFIX + UUID.randomUUID();
        repository.save(new SpooledFile(ref, content, LocalDateTime.now(clock)));
        return ref;
    }

    public byte[] read(String ref) throws IOException {
        if (!ref.startsWith(PREFIX)) {
            return Files.readAllBytes(Path.of(ref));
        }
        return repository.findById(ref)
                .map(SpooledFile::getContent)
                .orElseThrow(() -> new NoSuchFileException(ref));
    }

    @Transactional
    public void delete(String ref) throws IOException {
        if (ref == null || ref.isBlank()) {
            return;
        }
        if (ref.startsWith(PREFIX)) {
            repository.findById(ref).ifPresent(repository::delete);
            return;
        }
        Files.deleteIfExists(Path.of(ref));
    }
}
