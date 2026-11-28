package com.moonwalk.model;

public enum OrderStatus {
    QUEUED,
    PREPARING,
    READY,
    COMPLETED,
    CANCELLED;

    public boolean isActiveBacklog() {
        return this == QUEUED || this == PREPARING;
    }

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED;
    }
}
