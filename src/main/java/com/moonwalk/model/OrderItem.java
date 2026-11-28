package com.moonwalk.model;

public record OrderItem(MenuItem menuItem, int quantity) {

    // Extra portions of the same dish cook partially in parallel, adding 70% time per extra unit.
    private static final double EXTRA_PORTION_FACTOR = 0.70;

    public OrderItem {
        if (menuItem == null) {
            throw new IllegalArgumentException("menuItem is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be > 0");
        }
    }

    public int effectivePrepSeconds() {
        double onePortion = menuItem.basePrepSeconds() * menuItem.complexityFactor();
        double total = onePortion * (1.0 + EXTRA_PORTION_FACTOR * (quantity - 1));
        return (int) Math.ceil(total);
    }
}
