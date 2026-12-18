package com.optimize.elykia.client.storage;

import com.optimize.common.entities.exception.ApplicationException;
import io.minio.*;
import io.minio.messages.Item;
import io.minio.messages.ListAllMyBucketsResult.Bucket;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
public class MinioStorageServiceImpl implements MinioStorageService {

    private final MinioProperties minioProperties;
    private final MinioClient minioClient;

    public MinioStorageServiceImpl(MinioProperties minioProperties) {
        this.minioProperties = minioProperties;
        this.minioClient = MinioClient.builder()
                .endpoint(minioProperties.getEndpoint())
                .credentials(minioProperties.getAccessKey(), minioProperties.getSecretKey())
                .build();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void scheduleBucketInitialization() {
        Thread.ofVirtual()
                .name("minio-bucket-init")
                .start(this::initBucket);
    }

    public void initBucket() {
        initBucketIfMissing(minioProperties.getBucket());
        initBucketIfMissing(minioProperties.getReportsBucket());
        initBucketIfMissing(minioProperties.getMobileReleasesBucket());
        initBucketIfMissing(minioProperties.getCustomerSpaceReleasesBucket());
        initBucketIfMissing(minioProperties.getRecruitmentBucket());
        initBucketIfMissing(minioProperties.getArticlesBucket());
    }

    @Override
    public String uploadPhoto(String objectKey, byte[] data, String contentType) {
        return uploadObject(minioProperties.getBucket(), objectKey, data, contentType);
    }

    @Override
    public String uploadObject(String bucket, String objectKey, byte[] data, String contentType) {
        try {
            minioClient.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .stream(new ByteArrayInputStream(data), (long) data.length, null)
                            .contentType(contentType)
                            .build());
            return buildUrl(bucket, objectKey);
        } catch (Exception e) {
            log.error("Erreur lors de l'upload vers MinIO: bucket={}, key={}", bucket, objectKey, e);
            throw new ApplicationException("Service de stockage MinIO indisponible");
        }
    }

    @Override
    public void deletePhoto(String objectKey) {
        deleteObject(minioProperties.getBucket(), objectKey);
    }

    @Override
    public byte[] downloadObject(String bucket, String objectKey) {
        try {
            try (GetObjectResponse response = minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .build());
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                response.transferTo(output);
                return output.toByteArray();
            }
        } catch (Exception e) {
            log.error("Erreur lors du téléchargement MinIO: bucket={}, key={}", bucket, objectKey, e);
            throw new ApplicationException("Service de stockage MinIO indisponible");
        }
    }

    @Override
    public InputStream openObjectStream(String bucket, String objectKey) {
        try {
            return minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .build());
        } catch (Exception e) {
            log.error("Erreur lors de l'ouverture du flux MinIO: bucket={}, key={}", bucket, objectKey, e);
            throw new ApplicationException("Service de stockage MinIO indisponible");
        }
    }

    @Override
    public long getObjectSize(String bucket, String objectKey) {
        try {
            return minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .build()).size();
        } catch (Exception e) {
            log.error("Erreur lors de la lecture des métadonnées MinIO: bucket={}, key={}", bucket, objectKey, e);
            throw new ApplicationException("Service de stockage MinIO indisponible");
        }
    }

    @Override
    public boolean objectExists(String bucket, String objectKey) {
        try {
            minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void deleteObject(String bucket, String objectKey) {
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectKey)
                            .build());
        } catch (Exception e) {
            log.error("Erreur lors de la suppression de l'objet MinIO: bucket={}, key={}", bucket, objectKey, e);
            throw new ApplicationException("Service de stockage MinIO indisponible");
        }
    }

    @Override
    public boolean exists(String objectKey) {
        try {
            minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(minioProperties.getBucket())
                            .object(objectKey)
                            .build());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean isAvailable() {
        try {
            minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(minioProperties.getBucket())
                            .object("dummy-health-check")
                            .build());
            return true;
        } catch (Exception e) {
            try {
                List<Bucket> buckets = minioClient.listBuckets();
                return buckets.stream().anyMatch(b -> b.name().equals(minioProperties.getBucket()));
            } catch (Exception e2) {
                return false;
            }
        }
    }

    @Override
    public List<String> listObjectKeys(String bucket, String prefix) {
        try {
            List<String> keys = new ArrayList<>();
            for (Result<Item> result : minioClient.listObjects(
                    ListObjectsArgs.builder().bucket(bucket).prefix(prefix).recursive(true).build())) {
                keys.add(result.get().objectName());
            }
            return keys;
        } catch (Exception e) {
            log.error("Erreur lors du listage MinIO: bucket={}, prefix={}", bucket, prefix, e);
            throw new ApplicationException("Service de stockage MinIO indisponible");
        }
    }

    private void initBucketIfMissing(String bucketName) {
        try {
            boolean found = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucketName).build());
            if (!found) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
                log.info("Bucket '{}' created", bucketName);
            }
        } catch (Exception e) {
            log.warn("Impossible de vérifier/créer le bucket MinIO '{}': {}", bucketName, e.getMessage());
        }
    }

    private String buildUrl(String bucket, String objectKey) {
        String publicUrl = minioProperties.getPublicUrl();
        if (publicUrl == null) {
            publicUrl = minioProperties.getEndpoint();
        }
        return publicUrl + "/" + bucket + "/" + objectKey;
    }
}
