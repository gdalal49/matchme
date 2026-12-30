package com.matchme.storage;

/**
 * Raised when reading, writing, or deleting a file through {@link StorageService} fails.
 */
public class StorageException extends RuntimeException {

    public StorageException(String message) {
        super(message);
    }

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
