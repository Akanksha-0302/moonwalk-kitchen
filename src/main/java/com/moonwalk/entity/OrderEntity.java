package com.moonwalk.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;

@Table("orders")
public class OrderEntity {

    @Id
    @Column("order_id")
    private String orderId;

    @Column("restaurant_id")
    private String restaurantId;

    @Column("customer_name")
    private String customerName;

    @Column("items_json")
    private String itemsJson;

    @Column("status")
    private String status;

    @Column("algorithm_chosen")
    private String algorithmChosen;

    @Column("estimated_seconds")
    private int estimatedSeconds;

    @Column("elapsed_seconds")
    private int elapsedSeconds;

    @Column("created_at")
    private Instant createdAt;

    @Column("started_at")
    private Instant startedAt;

    @Column("completed_at")
    private Instant completedAt;

    public OrderEntity() {
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getRestaurantId() {
        return restaurantId;
    }

    public void setRestaurantId(String restaurantId) {
        this.restaurantId = restaurantId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getItemsJson() {
        return itemsJson;
    }

    public void setItemsJson(String itemsJson) {
        this.itemsJson = itemsJson;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getAlgorithmChosen() {
        return algorithmChosen;
    }

    public void setAlgorithmChosen(String algorithmChosen) {
        this.algorithmChosen = algorithmChosen;
    }

    public int getEstimatedSeconds() {
        return estimatedSeconds;
    }

    public void setEstimatedSeconds(int estimatedSeconds) {
        this.estimatedSeconds = estimatedSeconds;
    }

    public int getElapsedSeconds() {
        return elapsedSeconds;
    }

    public void setElapsedSeconds(int elapsedSeconds) {
        this.elapsedSeconds = elapsedSeconds;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }
}
