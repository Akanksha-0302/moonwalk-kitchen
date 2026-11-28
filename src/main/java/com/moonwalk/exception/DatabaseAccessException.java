package com.moonwalk.exception;

/**
 * Thrown when a database operation fails or times out.
 * Wraps low-level SQLExceptions so internal SQL details do not leak to callers.
 */
public class DatabaseAccessException extends MoonWalkException {

    public DatabaseAccessException(String message, Throwable cause) {
        super(message, 503, cause);
    }
}
