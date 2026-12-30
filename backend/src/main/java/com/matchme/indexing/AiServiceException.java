package com.matchme.indexing;

/**
 * Raised when the internal Docker AI service fails, times out, or returns an unexpected payload.
 */
public class AiServiceException extends RuntimeException {

    public AiServiceException(String message) {
        super(message);
    }

    public AiServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
