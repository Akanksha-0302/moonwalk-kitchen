package com.moonwalk.strategy;

import com.moonwalk.model.Order;
import com.moonwalk.model.RestaurantProfile;

import java.time.Instant;
import java.util.List;

public record KitchenSnapshot(
        RestaurantProfile restaurant,
        List<Order> activeBacklog,
        Instant now
) {
    public KitchenSnapshot {
        activeBacklog = activeBacklog == null ? List.of() : List.copyOf(activeBacklog);
    }
}
