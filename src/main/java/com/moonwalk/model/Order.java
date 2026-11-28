package com.moonwalk.model;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tracks a single customer order and its live countdown progress.
 */
public class Order {

    private final String orderId;
    private final String restaurantId;
    private final String customerName;
    private final List<OrderItem> items;
    private final String algorithmChosen;
    private final int estimatedSeconds;
    private final Instant createdAt;

    private OrderStatus status;
    private int elapsedSeconds;
    private Instant startedAt;
    private Instant completedAt;

    public Order(
            String orderId,
            String restaurantId,
            String customerName,
            List<OrderItem> items,
            OrderStatus status,
            String algorithmChosen,
            int estimatedSeconds,
            int elapsedSeconds,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt
    ) {
        this.orderId = orderId;
        this.restaurantId = restaurantId;
        this.customerName = customerName;
        this.items = Collections.unmodifiableList(new ArrayList<>(items));
        this.status = status;
        this.algorithmChosen = algorithmChosen;
        this.estimatedSeconds = Math.max(1, estimatedSeconds);
        this.elapsedSeconds = Math.max(0, elapsedSeconds);
        this.createdAt = createdAt;
        this.startedAt = startedAt;
        this.completedAt = completedAt;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getRestaurantId() {
        return restaurantId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public String getAlgorithmChosen() {
        return algorithmChosen;
    }

    public int getEstimatedSeconds() {
        return estimatedSeconds;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public synchronized OrderStatus getStatus() {
        return status;
    }

    public synchronized int getElapsedSeconds() {
        return elapsedSeconds;
    }

    public synchronized Instant getStartedAt() {
        return startedAt;
    }

    public synchronized Instant getCompletedAt() {
        return completedAt;
    }

    /** Total cooking effort of this order, independent of how long it has waited in the queue. */
    public int workSeconds() {
        int total = 0;
        for (OrderItem item : items) {
            total += item.effectivePrepSeconds();
        }
        return total;
    }

    /**
     * Work still outstanding. The countdown includes queue wait time, so it can exceed the real
     * cooking effort; capping at {@link #workSeconds()} stops waits from being counted twice
     * when estimating newer orders.
     */
    public synchronized int remainingWorkSeconds(Instant now) {
        return Math.min(workSeconds(), getRemainingSeconds(now));
    }

    public synchronized int getRemainingSeconds(Instant now) {
        if (status == OrderStatus.READY || status.isTerminal()) {
            return 0;
        }
        int liveElapsed = computeLiveElapsedSeconds(now);
        return Math.max(0, estimatedSeconds - liveElapsed);
    }

    public synchronized int computeLiveElapsedSeconds(Instant now) {
        if (status == OrderStatus.READY || status.isTerminal()) {
            return elapsedSeconds;
        }
        long wallElapsed = Math.max(0L, Duration.between(createdAt, now).getSeconds());
        return (int) Math.max(elapsedSeconds, wallElapsed);
    }

    public synchronized void markPreparing(Instant now) {
        if (status == OrderStatus.QUEUED) {
            status = OrderStatus.PREPARING;
            startedAt = now;
            elapsedSeconds = computeLiveElapsedSeconds(now);
        }
    }

    public synchronized void updateElapsed(int newElapsedSeconds) {
        if (!status.isTerminal() && status != OrderStatus.READY) {
            elapsedSeconds = Math.max(elapsedSeconds, newElapsedSeconds);
        }
    }

    public synchronized void markReady(Instant now) {
        elapsedSeconds = computeLiveElapsedSeconds(now);
        status = OrderStatus.READY;
        completedAt = now;
    }

    public synchronized void markCompleted(Instant now) {
        if (completedAt == null) {
            completedAt = now;
        }
        status = OrderStatus.COMPLETED;
    }

    public synchronized void markCancelled(Instant now) {
        elapsedSeconds = computeLiveElapsedSeconds(now);
        status = OrderStatus.CANCELLED;
        completedAt = now;
    }

    public String itemsSummary() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            OrderItem item = items.get(i);
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(item.quantity()).append("x ").append(item.menuItem().name());
        }
        return sb.toString();
    }

    public synchronized CountdownSnapshot toSnapshot(Instant now) {
        int liveElapsed = computeLiveElapsedSeconds(now);
        int remaining = getRemainingSeconds(now);
        return new CountdownSnapshot(
                orderId,
                restaurantId,
                customerName,
                status,
                algorithmChosen,
                estimatedSeconds,
                liveElapsed,
                remaining,
                formatMmSs(remaining),
                itemsSummary(),
                createdAt
        );
    }

    public static String formatMmSs(int totalSeconds) {
        int mins = totalSeconds / 60;
        int secs = totalSeconds % 60;
        return String.format("%02d:%02d", mins, secs);
    }
}
