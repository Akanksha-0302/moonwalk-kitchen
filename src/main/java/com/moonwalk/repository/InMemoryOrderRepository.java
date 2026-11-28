package com.moonwalk.repository;

import com.moonwalk.model.Order;
import com.moonwalk.model.OrderExecutionLog;
import com.moonwalk.model.RestaurantProfile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

// In-memory store used for tests and running without MySQL.
public class InMemoryOrderRepository implements OrderRepository {

    private final Map<String, RestaurantProfile> restaurants = new ConcurrentHashMap<>();
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final List<OrderExecutionLog> executionLogs = new CopyOnWriteArrayList<>();

    @Override
    public void saveRestaurant(RestaurantProfile profile) {
        restaurants.put(profile.getRestaurantId(), profile);
    }

    @Override
    public Optional<RestaurantProfile> findRestaurantById(String restaurantId) {
        return Optional.ofNullable(restaurants.get(restaurantId));
    }

    @Override
    public List<RestaurantProfile> findAllRestaurants() {
        List<RestaurantProfile> list = new ArrayList<>(restaurants.values());
        list.sort(Comparator.comparing(RestaurantProfile::getName));
        return list;
    }

    @Override
    public void saveOrder(Order order) {
        orders.put(order.getOrderId(), order);
    }

    @Override
    public void updateOrder(Order order) {
        orders.put(order.getOrderId(), order);
    }

    @Override
    public Optional<Order> findOrderById(String orderId) {
        return Optional.ofNullable(orders.get(orderId));
    }

    @Override
    public List<Order> findOrdersByRestaurant(String restaurantId) {
        List<Order> result = new ArrayList<>();
        for (Order order : orders.values()) {
            if (order.getRestaurantId().equals(restaurantId)) {
                result.add(order);
            }
        }
        result.sort(Comparator.comparing(Order::getCreatedAt).reversed());
        return result;
    }

    @Override
    public void appendExecutionLog(OrderExecutionLog logEntry) {
        executionLogs.add(logEntry);
    }

    @Override
    public List<OrderExecutionLog> findExecutionLogsByOrder(String orderId) {
        List<OrderExecutionLog> result = new ArrayList<>();
        for (OrderExecutionLog entry : executionLogs) {
            if (entry.orderId().equals(orderId)) {
                result.add(entry);
            }
        }
        result.sort(Comparator.comparing(OrderExecutionLog::timestamp));
        return result;
    }

    @Override
    public List<OrderExecutionLog> findRecentExecutionLogs(String restaurantId, int limit) {
        List<OrderExecutionLog> matching = new ArrayList<>();
        for (OrderExecutionLog entry : executionLogs) {
            if (entry.restaurantId().equals(restaurantId)) {
                matching.add(entry);
            }
        }
        matching.sort(Comparator.comparing(OrderExecutionLog::timestamp).reversed());
        if (matching.size() > limit) {
            return matching.subList(0, limit);
        }
        return matching;
    }
}
