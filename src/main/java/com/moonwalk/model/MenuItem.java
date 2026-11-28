package com.moonwalk.model;

public record MenuItem(
        String itemId,
        String name,
        StationType stationType,
        int basePrepSeconds,
        double complexityFactor
) {
    public MenuItem {
        if (itemId == null || itemId.isBlank()) {
            throw new IllegalArgumentException("itemId cannot be empty");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name cannot be empty");
        }
        if (stationType == null) {
            throw new IllegalArgumentException("stationType is required");
        }
        if (basePrepSeconds <= 0) {
            throw new IllegalArgumentException("basePrepSeconds must be > 0");
        }
        if (complexityFactor < 1.0) {
            throw new IllegalArgumentException("complexityFactor must be >= 1.0");
        }
    }
}
