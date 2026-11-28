package com.moonwalk.model;

import java.time.Instant;

// Audit record written to order_executions whenever an order changes state.
public record OrderExecutionLog(
        String executionId,
        String orderId,
        String restaurantId,
        Instant timestamp,
        int timeElapsedSeconds,
        int timeEstimatedSeconds,
        OrderStatus orderStatus,
        String algorithmChosen,
        int activeBacklogCount,
        int availableChefs,
        String notes
) {
}
