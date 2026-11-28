package com.moonwalk.exception;

/**
 * Base runtime exception for all MoonWalk server domain and infrastructure errors.
 * Carries an HTTP status code so API layers can map failures consistently.
 */
public class MoonWalkException extends RuntimeException {

    private final int httpStatus;

    public MoonWalkException(String message, int httpStatus) {
        super(message);
        this.httpStatus = httpStatus;
    }

    public MoonWalkException(String message, int httpStatus, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus;
    }

    public int getHttpStatus() {
        return httpStatus;
    }
}
