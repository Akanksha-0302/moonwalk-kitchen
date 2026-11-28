package com.moonwalk.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;

@Table("order_executions")
public class OrderExecutionEntity {

    @Id
    @Column("execution_id")
    private String executionId;

    @Column("order_id")
    private String orderId;

    @Column("restaurant_id")
    private String restaurantId;

    @Column("event_timestamp")
    private Instant eventTimestamp;

    @Column("time_elapsed_seconds")
    private int timeElapsedSeconds;

    @Column("time_estimated_seconds")
    private int timeEstimatedSeconds;

    @Column("order_status")
    private String orderStatus;

    @Column("algorithm_chosen")
    private String algorithmChosen;

    @Column("active_backlog_count")
    private int activeBacklogCount;

    @Column("available_chefs")
    private int availableChefs;

    @Column("notes")
    private String notes;

    public OrderExecutionEntity() {
    }

    public String getExecutionId() {
        return executionId;
    }

    public void setExecutionId(String executionId) {
        this.executionId = executionId;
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

    public Instant getEventTimestamp() {
        return eventTimestamp;
    }

    public void setEventTimestamp(Instant eventTimestamp) {
        this.eventTimestamp = eventTimestamp;
    }

    public int getTimeElapsedSeconds() {
        return timeElapsedSeconds;
    }

    public void setTimeElapsedSeconds(int timeElapsedSeconds) {
        this.timeElapsedSeconds = timeElapsedSeconds;
    }

    public int getTimeEstimatedSeconds() {
        return timeEstimatedSeconds;
    }

    public void setTimeEstimatedSeconds(int timeEstimatedSeconds) {
        this.timeEstimatedSeconds = timeEstimatedSeconds;
    }

    public String getOrderStatus() {
        return orderStatus;
    }

    public void setOrderStatus(String orderStatus) {
        this.orderStatus = orderStatus;
    }

    public String getAlgorithmChosen() {
        return algorithmChosen;
    }

    public void setAlgorithmChosen(String algorithmChosen) {
        this.algorithmChosen = algorithmChosen;
    }

    public int getActiveBacklogCount() {
        return activeBacklogCount;
    }

    public void setActiveBacklogCount(int activeBacklogCount) {
        this.activeBacklogCount = activeBacklogCount;
    }

    public int getAvailableChefs() {
        return availableChefs;
    }

    public void setAvailableChefs(int availableChefs) {
        this.availableChefs = availableChefs;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
