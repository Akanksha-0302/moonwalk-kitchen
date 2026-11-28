package com.moonwalk.model;

import java.time.Instant;

public record CountdownSnapshot(
        String orderId,
        String restaurantId,
        String customerName,
        OrderStatus status,
        String algorithmChosen,
        int estimatedSeconds,
        int elapsedSeconds,
        int remainingSeconds,
        String formattedCountdown,
        String itemsSummary,
        Instant createdAt
) {
}
