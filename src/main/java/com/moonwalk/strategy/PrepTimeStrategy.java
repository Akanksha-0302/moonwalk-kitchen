package com.moonwalk.strategy;

import com.moonwalk.model.OrderItem;

import java.util.List;

// Estimates how many seconds a new order will take given the current kitchen backlog and resources.
public interface PrepTimeStrategy {

    String name();

    String description();

    int estimateSeconds(KitchenSnapshot snapshot, List<OrderItem> newOrderItems);
}
