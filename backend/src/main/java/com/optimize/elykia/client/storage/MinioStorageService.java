package com.optimize.elykia.client.storage;

import java.io.InputStream;
import java.util.List;

public interface MinioStorageService {

    String uploadPhoto(String objectKey, byte[] data, String contentType);

    String uploadObject(String bucket, String objectKey, byte[] data, String contentType);

    byte[] downloadObject(String bucket, String objectKey);

    InputStream openObjectStream(String bucket, String objectKey);

    long getObjectSize(String bucket, String objectKey);

    boolean objectExists(String bucket, String objectKey);

    void deleteObject(String bucket, String objectKey);

    void deletePhoto(String objectKey);

    boolean exists(String objectKey);

    boolean isAvailable();

    /** Clés des objets sous le préfixe, sous-dossiers compris. */
    List<String> listObjectKeys(String bucket, String prefix);
}
