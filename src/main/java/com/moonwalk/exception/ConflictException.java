package com.moonwalk.exception;

/**
 * Thrown when a request conflicts with current state, such as registering a duplicate restaurant id.
 */
public class ConflictException extends MoonWalkException {

    public ConflictException(String message) {
        super(message, 409);
    }
}
