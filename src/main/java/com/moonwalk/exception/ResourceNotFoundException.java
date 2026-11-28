package com.moonwalk.exception;

/**
 * Thrown when a requested restaurant, menu item, or order cannot be found.
 */
public class ResourceNotFoundException extends MoonWalkException {

    public ResourceNotFoundException(String message) {
        super(message, 404);
    }
}
