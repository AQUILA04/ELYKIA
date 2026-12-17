package com.optimize.elykia.reporting.application;

import com.optimize.elykia.client.storage.MinioStorageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/**
 * Reprend dans MinIO les fiches de sortie écrites sur disque par les versions antérieures.
 * Sans effet quand le dossier n'existe pas ; les fiches déjà déposées sont ignorées.
 */
@Component
@Slf4j
public class ItemReleaseLegacyImport {

    private final ItemReleaseStorage itemReleases;
    private final MinioStorageService storage;
    private final Path directory;

    public ItemReleaseLegacyImport(
            ItemReleaseStorage itemReleases,
            MinioStorageService storage,
            @Value("${app.item-release.legacy-path:${user.home}/.optimize-elykia-core/item-release}") String directory) {
        this.itemReleases = itemReleases;
        this.storage = storage;
        this.directory = Path.of(directory);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (Files.isDirectory(directory)) {
            Thread.ofVirtual().name("item-release-import").start(this::importAll);
        }
    }

    void importAll() {
        if (!storage.isAvailable()) {
            log.warn("MinIO indisponible : reprise des fiches de sortie reportée au prochain démarrage");
            return;
        }
        try (Stream<Path> files = Files.walk(directory, 2)) {
            long imported = files
                    .filter(file -> Files.isRegularFile(file) && file.getFileName().toString().endsWith(".pdf"))
                    .filter(file -> directory.equals(file.getParent().getParent()))
                    .filter(this::importFile)
                    .count();
            if (imported > 0) {
                log.info("{} fiche(s) de sortie reprise(s) du disque vers MinIO", imported);
            }
        } catch (IOException ex) {
            log.warn("Reprise des fiches de sortie interrompue : {}", ex.getMessage());
        }
    }

    private boolean importFile(Path file) {
        String day = file.getParent().getFileName().toString();
        String name = file.getFileName().toString();
        try {
            if (itemReleases.exists(day, name)) {
                return false;
            }
            itemReleases.save(day, name, Files.readAllBytes(file));
            return true;
        } catch (IOException | RuntimeException ex) {
            log.warn("Fiche {} non reprise : {}", file, ex.getMessage());
            return false;
        }
    }
}
