package com.foodbridge.storage;

import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;

/**
 * Amazon S3 photo storage. The browser/mobile app uploads straight to S3 using a presigned
 * PUT URL, so large images never go through the application servers.
 */
public class S3PhotoStorage implements PhotoStorage {

    private final S3Presigner presigner;
    private final String bucket;
    private final Duration ttl;

    public S3PhotoStorage(S3Presigner presigner, String bucket, Duration ttl) {
        this.presigner = presigner;
        this.bucket = bucket;
        this.ttl = ttl;
    }

    @Override
    public PresignedUpload createUpload(String key, String contentType) {
        PutObjectPresignRequest request = PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(put -> put.bucket(bucket).key(key).contentType(contentType))
                .build();
        PresignedPutObjectRequest presigned = presigner.presignPutObject(request);
        return new PresignedUpload(key, presigned.url().toString(), "PUT", contentType, presigned.expiration());
    }

    @Override
    public String viewUrl(String key) {
        GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(get -> get.bucket(bucket).key(key))
                .build();
        return presigner.presignGetObject(request).url().toString();
    }
}
