package com.moonwalk.strategy;

import com.moonwalk.model.Order;
import com.moonwalk.model.OrderItem;
import com.moonwalk.model.StationType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * First-in-first-out estimate: splits remaining backlog across chefs and adds
 * sequential prep time for the new order, with a penalty if a station is crowded.
 */
public class FifoStrategy implements PrepTimeStrategy {

    public static final String NAME = "FIFO_QUEUE";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "FIFO queue estimate across chefs with a station congestion penalty.";
    }

    @Override
    public int estimateSeconds(KitchenSnapshot snapshot, List<OrderItem> newOrderItems) {
        int chefCount = Math.max(1, snapshot.restaurant().getChefCount());
        int backlogRemaining = 0;
        Map<StationType, Integer> stationDemand = new EnumMap<>(StationType.class);

        for (Order order : snapshot.activeBacklog()) {
            backlogRemaining += order.remainingWorkSeconds(snapshot.now());
            for (OrderItem item : order.getItems()) {
                stationDemand.merge(item.menuItem().stationType(), item.quantity(), Integer::sum);
            }
        }

        int newOrderWork = 0;
        double bottleneckMultiplier = 1.0;

        for (OrderItem item : newOrderItems) {
            newOrderWork += item.effectivePrepSeconds();
            StationType station = item.menuItem().stationType();
            int demand = stationDemand.getOrDefault(station, 0) + item.quantity();
            int capacity = Math.max(1, snapshot.restaurant().getStationCapacity(station));

            if (demand > capacity) {
                double ratio = 1.0 + 0.15 * (demand - capacity) / capacity;
                bottleneckMultiplier = Math.max(bottleneckMultiplier, ratio);
            }
        }

        double queueWait = (double) backlogRemaining / chefCount;
        double estimate = (queueWait + newOrderWork) * bottleneckMultiplier;
        return Math.max(1, (int) Math.ceil(estimate));
    }
}
