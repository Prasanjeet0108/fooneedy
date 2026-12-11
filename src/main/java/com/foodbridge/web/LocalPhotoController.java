package com.foodbridge.web;

import com.foodbridge.storage.LocalPhotoStorage;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Mimics S3 presigned PUT/GET when running without AWS. Not registered when AWS is enabled. */
@RestController
@RequestMapping("/api/local-photos")
@ConditionalOnProperty(prefix = "foodbridge.aws", name = "enabled", havingValue = "false", matchIfMissing = true)
public class LocalPhotoController {

    private static final long MAX_BYTES = 5 * 1024 * 1024;

    private final LocalPhotoStorage storage;

    public LocalPhotoController(LocalPhotoStorage storage) {
        this.storage = storage;
    }

    @PutMapping("/{*key}")
    public ResponseEntity<Void> upload(@PathVariable String key, HttpServletRequest request) throws IOException {
        String contentType = request.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return ResponseEntity.status(415).build();
        }
        if (request.getContentLengthLong() > MAX_BYTES) {
            return ResponseEntity.status(413).build();
        }
        storage.save(stripSlash(key), request.getInputStream());
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{*key}")
    public ResponseEntity<Resource> download(@PathVariable String key) {
        Path file = storage.resolve(stripSlash(key));
        if (!Files.isRegularFile(file)) {
            return ResponseEntity.notFound().build();
        }
        MediaType type = MediaTypeFactory.getMediaType(file.getFileName().toString())
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok().contentType(type).body(new FileSystemResource(file));
    }

    private static String stripSlash(String key) {
        return key.startsWith("/") ? key.substring(1) : key;
    }
}
