package com.moonwalk.strategy;

import com.moonwalk.model.Order;
import com.moonwalk.model.OrderItem;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.model.StationType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Simulates both equipment station slots and the chef pool at the same time.
 * Dishes on different stations (e.g. grill + drink bar) run in parallel, so total
 * time is the slowest item finish time rather than the sum of all items.
 */
public class ParallelStationStrategy implements PrepTimeStrategy {

    public static final String NAME = "PARALLEL_STATION_LOAD_BALANCED";
    private static final double RUSH_BUFFER = 1.05;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String description() {
        return "Models parallel cooking across stations and shared chefs with a rush-hour buffer.";
    }

    @Override
    public int estimateSeconds(KitchenSnapshot snapshot, List<OrderItem> newOrderItems) {
        RestaurantProfile restaurant = snapshot.restaurant();
        int chefCount = Math.max(1, restaurant.getChefCount());

        PriorityQueue<Integer> chefSlots = new PriorityQueue<>();
        for (int i = 0; i < chefCount; i++) {
            chefSlots.add(0);
        }

        Map<StationType, PriorityQueue<Integer>> stationSlots = new EnumMap<>(StationType.class);
        for (StationType type : StationType.values()) {
            PriorityQueue<Integer> pq = new PriorityQueue<>();
            int capacity = Math.max(1, restaurant.getStationCapacity(type));
            for (int i = 0; i < capacity; i++) {
                pq.add(0);
            }
            stationSlots.put(type, pq);
        }

        // Put active backlog work on the chef and station timelines first.
        for (Order order : snapshot.activeBacklog()) {
            int orderRemaining = order.remainingWorkSeconds(snapshot.now());
            int totalEffort = order.workSeconds();

            for (OrderItem item : order.getItems()) {
                int itemRemaining = totalEffort > 0
                        ? (int) Math.ceil(orderRemaining * ((double) item.effectivePrepSeconds() / totalEffort))
                        : orderRemaining;
                scheduleTask(chefSlots, stationSlots.get(item.menuItem().stationType()), Math.max(1, itemRemaining));
            }
        }

        // Schedule longest items first so shorter items fit into free parallel gaps.
        List<OrderItem> sortedItems = new ArrayList<>(newOrderItems);
        sortedItems.sort(Comparator.comparingInt(OrderItem::effectivePrepSeconds).reversed());

        int maxFinishTime = 0;
        for (OrderItem item : sortedItems) {
            int finishTime = scheduleTask(
                    chefSlots,
                    stationSlots.get(item.menuItem().stationType()),
                    item.effectivePrepSeconds()
            );
            maxFinishTime = Math.max(maxFinishTime, finishTime);
        }

        if (snapshot.activeBacklog().size() > chefCount * 2) {
            maxFinishTime = (int) Math.ceil(maxFinishTime * RUSH_BUFFER);
        }
        return Math.max(1, maxFinishTime);
    }

    private int scheduleTask(PriorityQueue<Integer> chefSlots, PriorityQueue<Integer> stationSlots, int duration) {
        int freeChef = chefSlots.poll();
        int freeStation = stationSlots.poll();
        int start = Math.max(freeChef, freeStation);
        int finish = start + duration;
        chefSlots.add(finish);
        stationSlots.add(finish);
        return finish;
    }
}
