package com.moonwalk.exception;

/**
 * Thrown when incoming order, menu, or restaurant configuration input is invalid.
 */
public class OrderValidationException extends MoonWalkException {

    public OrderValidationException(String message) {
        super(message, 400);
    }
}
