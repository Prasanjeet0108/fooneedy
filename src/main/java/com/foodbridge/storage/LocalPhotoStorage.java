package com.foodbridge.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;

/**
 * Local stand-in for S3 so the app runs without an AWS account. Files are stored on disk and
 * served by {@link com.foodbridge.web.LocalPhotoController}.
 */
public class LocalPhotoStorage implements PhotoStorage {

    public static final String URL_PREFIX = "/api/local-photos/";

    private final Path root;
    private final Clock clock;
    private final Duration ttl;

    public LocalPhotoStorage(Path root, Clock clock, Duration ttl) {
        this.root = root.toAbsolutePath().normalize();
        this.clock = clock;
        this.ttl = ttl;
    }

    @Override
    public PresignedUpload createUpload(String key, String contentType) {
        return new PresignedUpload(key, URL_PREFIX + key, "PUT", contentType, clock.instant().plus(ttl));
    }

    @Override
    public String viewUrl(String key) {
        return URL_PREFIX + key;
    }

    public void save(String key, InputStream data) throws IOException {
        Path target = resolve(key);
        Files.createDirectories(target.getParent());
        Files.copy(data, target, StandardCopyOption.REPLACE_EXISTING);
    }

    public Path resolve(String key) {
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) {
            throw new IllegalArgumentException("Invalid photo key");      // blocks ../ path traversal
        }
        return target;
    }
}
