package com.yongdrel.payment_proof_service.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

@Component
public class PrivateProofStorage {
    private static final Logger log = LoggerFactory.getLogger(PrivateProofStorage.class);
    private final Path root;

    public PrivateProofStorage(@Value("${app.storage.root}") String configured) {
        root = Path.of(configured).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            throw new IllegalStateException("Private proof storage unavailable", ex);
        }
    }

    public StoredFile save(MultipartFile file, String extension) {
        StoredFile saved = new StoredFile(UUID.randomUUID() + extension);
        Path target = path(saved.key());
        boolean created = false;
        try (var input = file.getInputStream();
                var output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            created = true;
            input.transferTo(output);
        } catch (IOException ex) {
            if (created) {
                discardNewUpload(saved);
            }
            throw new IllegalStateException("Proof storage failed", ex);
        }
        return saved;
    }

    public byte[] read(String key) {
        try {
            return Files.readAllBytes(path(key));
        } catch (IOException ex) {
            throw new IllegalStateException("Proof unavailable", ex);
        }
    }

    public void discardNewUpload(StoredFile uploaded) {
        try {
            Files.deleteIfExists(path(uploaded.key()));
        } catch (IOException ex) {
            log.warn("Could not remove an uncommitted proof upload");
        }
    }

    private Path path(String key) {
        Path path = root.resolve(key).normalize();
        if (!root.equals(path.getParent())) {
            throw new SecurityException("Invalid storage path");
        }
        return path;
    }

    public record StoredFile(String key) {}
}
