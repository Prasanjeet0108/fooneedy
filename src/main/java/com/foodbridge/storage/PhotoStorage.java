package com.foodbridge.storage;

import java.time.Instant;

/** Where food photos live. Production: Amazon S3 with presigned URLs. Local: a folder on disk. */
public interface PhotoStorage {

    /** A URL the client can PUT the image bytes to directly, without passing through our server. */
    PresignedUpload createUpload(String key, String contentType);

    /** A short-lived URL to view the photo. */
    String viewUrl(String key);

    record PresignedUpload(String key, String url, String method, String contentType, Instant expiresAt) {
    }
}
