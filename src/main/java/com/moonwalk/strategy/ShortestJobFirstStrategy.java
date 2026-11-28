package com.moonwalk.strategy;

import com.moonwalk.model.Order;
import com.moonwalk.model.OrderItem;
import com.moonwalk.model.OrderStatus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Shortest-Job-First estimate: lets smaller queued orders go ahead of large ones
 * to reduce average wait time, while currently cooking orders finish first.
 */
public class ShortestJobFirstStrategy implements PrepTimeStrategy {

    public static final String NAME = "SHORTEST_JOB_FIRST";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "Prioritizes shorter queued orders ahead of heavier ones to lower average wait time.";
    }

    @Override
    public int estimateSeconds(KitchenSnapshot snapshot, List<OrderItem> newOrderItems) {
        int chefCount = Math.max(1, snapshot.restaurant().getChefCount());

        int newOrderWork = 0;
        for (OrderItem item : newOrderItems) {
            newOrderWork += item.effectivePrepSeconds();
        }

        PriorityQueue<Integer> chefFreeAt = new PriorityQueue<>();
        for (int i = 0; i < chefCount; i++) {
            chefFreeAt.add(0);
        }

        List<Order> shorterQueued = new ArrayList<>();
        for (Order order : snapshot.activeBacklog()) {
            int remaining = order.getRemainingSeconds(snapshot.now());
            if (order.getStatus() == OrderStatus.PREPARING) {
                int earliest = chefFreeAt.poll();
                chefFreeAt.add(earliest + remaining);
            } else if (order.getStatus() == OrderStatus.QUEUED && order.workSeconds() <= newOrderWork) {
                shorterQueued.add(order);
            }
        }

        // Job length is real cooking effort, not the countdown (which already contains queue wait).
        shorterQueued.sort(Comparator.comparingInt(Order::workSeconds));
        for (Order queued : shorterQueued) {
            int earliest = chefFreeAt.poll();
            chefFreeAt.add(earliest + queued.workSeconds());
        }

        int startWait = chefFreeAt.peek() != null ? chefFreeAt.peek() : 0;
        return Math.max(1, startWait + newOrderWork);
    }
}
