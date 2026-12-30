package com.matchme.storage;

import com.matchme.common.config.AppProperties;
import org.springframework.core.io.PathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;

/**
 * Local-filesystem implementation of {@link StorageService} for demo v1.
 * Rejects path traversal attempts so keys can never escape the configured root directory.
 */
@Service
public class LocalStorageService implements StorageService {

    private final Path rootDir;

    public LocalStorageService(AppProperties properties) {
        this.rootDir = Paths.get(properties.storage().localRoot()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException ex) {
            throw new StorageException("Could not initialize storage directory: " + this.rootDir, ex);
        }
    }

    @Override
    public void save(String key, InputStream content) {
        Path target = resolveSafe(key);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new StorageException("Failed to store object for key: " + key, ex);
        }
    }

    @Override
    public void saveBytes(String key, byte[] content) {
        save(key, new ByteArrayInputStream(content));
    }

    @Override
    public Resource loadAsResource(String key) {
        Path target = resolveSafe(key);
        if (!Files.isRegularFile(target)) {
            throw new StorageException("Stored object not found for key: " + key);
        }
        return new PathResource(target);
    }

    @Override
    public boolean exists(String key) {
        return Files.isRegularFile(resolveSafe(key));
    }

    @Override
    public void delete(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        Path target = resolveSafe(key);
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            throw new StorageException("Failed to delete object for key: " + key, ex);
        }
    }

    private Path resolveSafe(String key) {
        if (key == null || key.isBlank()) {
            throw new StorageException("Storage key must not be blank");
        }
        Path resolved = rootDir.resolve(key).normalize();
        if (!resolved.startsWith(rootDir) || resolved.equals(rootDir)) {
            throw new StorageException("Invalid storage key (path traversal rejected)");
        }
        return resolved;
    }
}
