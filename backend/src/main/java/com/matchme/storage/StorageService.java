package com.matchme.storage;

import org.springframework.core.io.Resource;

import java.io.InputStream;

/**
 * Storage abstraction so domain services never touch raw disk paths.
 * Demo v1 uses {@link LocalStorageService}; production swaps in MinIO / S3 / R2.
 */
public interface StorageService {

    void save(String key, InputStream content);

    void saveBytes(String key, byte[] content);

    Resource loadAsResource(String key);

    boolean exists(String key);

    void delete(String key);
}
