package com.moonwalk.repository;

import com.moonwalk.model.Order;
import com.moonwalk.model.OrderExecutionLog;
import com.moonwalk.model.RestaurantProfile;

import java.util.List;
import java.util.Optional;

/**
 * Persistence contract decoupling kitchen business logic from storage implementation
 * (MySQL in production, in-memory store for isolated unit tests or offline demo).
 */
public interface OrderRepository {

    void saveRestaurant(RestaurantProfile profile);

    Optional<RestaurantProfile> findRestaurantById(String restaurantId);

    List<RestaurantProfile> findAllRestaurants();

    void saveOrder(Order order);

    void updateOrder(Order order);

    Optional<Order> findOrderById(String orderId);

    List<Order> findOrdersByRestaurant(String restaurantId);

    /** Orders still QUEUED or PREPARING, used to rebuild kitchen state after a restart. */
    default List<Order> findActiveOrdersByRestaurant(String restaurantId) {
        List<Order> active = new java.util.ArrayList<>();
        for (Order order : findOrdersByRestaurant(restaurantId)) {
            if (order.getStatus().isActiveBacklog()) {
                active.add(order);
            }
        }
        return active;
    }

    /** Newest orders first, capped at {@code limit}. */
    default List<Order> findRecentOrdersByRestaurant(String restaurantId, int limit) {
        List<Order> all = findOrdersByRestaurant(restaurantId);
        return all.size() > limit ? new java.util.ArrayList<>(all.subList(0, limit)) : all;
    }

    void appendExecutionLog(OrderExecutionLog logEntry);

    List<OrderExecutionLog> findExecutionLogsByOrder(String orderId);

    List<OrderExecutionLog> findRecentExecutionLogs(String restaurantId, int limit);
}
