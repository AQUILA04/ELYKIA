package com.optimize.elykia.reporting.application;

import com.optimize.elykia.client.storage.MinioProperties;
import com.optimize.elykia.client.storage.MinioStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * Fiches de sortie d'articles, rangées par jour dans le bucket des rapports :
 * {@code item-release/<jour>/<fichier>.pdf}.
 */
@Service
@RequiredArgsConstructor
public class ItemReleaseStorage {

    static final String ROOT = "item-release/";
    private static final String PDF = "application/pdf";

    private final MinioStorageService storage;
    private final MinioProperties properties;

    public String save(String day, String filename, byte[] content) {
        String key = key(day, filename);
        storage.uploadObject(properties.getReportsBucket(), key, content, PDF);
        return key;
    }

    /** Noms des PDF du jour. */
    public List<String> list(String day) {
        if (!safe(day)) {
            return List.of();
        }
        String prefix = ROOT + day + "/";
        return storage.listObjectKeys(properties.getReportsBucket(), prefix).stream()
                .map(key -> key.substring(prefix.length()))
                .filter(name -> name.endsWith(".pdf") && safe(name))
                .sorted()
                .toList();
    }

    /** Jours pour lesquels au moins une fiche existe. */
    public List<String> days() {
        return storage.listObjectKeys(properties.getReportsBucket(), ROOT).stream()
                .map(key -> key.substring(ROOT.length()))
                .filter(path -> path.indexOf('/') > 0)
                .map(path -> path.substring(0, path.indexOf('/')))
                .distinct()
                .sorted()
                .toList();
    }

    /** Contenu de la fiche, ou {@code null} si elle n'existe pas. */
    public byte[] read(String day, String filename) {
        if (!safe(day) || !safe(filename)
                || !storage.objectExists(properties.getReportsBucket(), ROOT + day + "/" + filename)) {
            return null;
        }
        return storage.downloadObject(properties.getReportsBucket(), ROOT + day + "/" + filename);
    }

    boolean exists(String day, String filename) {
        return storage.objectExists(properties.getReportsBucket(), key(day, filename));
    }

    private static String key(String day, String filename) {
        if (!safe(day) || !safe(filename)) {
            throw new IllegalArgumentException("Nom de fiche invalide : " + day + "/" + filename);
        }
        return ROOT + day + "/" + filename;
    }

    private static boolean safe(String segment) {
        return Objects.nonNull(segment) && !segment.isBlank()
                && !segment.contains("/") && !segment.contains("\\") && !segment.contains("..");
    }
}
