package com.moonwalk.service;

import com.moonwalk.exception.ConflictException;
import com.moonwalk.exception.OrderValidationException;
import com.moonwalk.exception.ResourceNotFoundException;
import com.moonwalk.model.CountdownSnapshot;
import com.moonwalk.model.MenuItem;
import com.moonwalk.model.Order;
import com.moonwalk.model.OrderExecutionLog;
import com.moonwalk.model.OrderItem;
import com.moonwalk.model.OrderStatus;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.repository.OrderRepository;
import com.moonwalk.strategy.KitchenSnapshot;
import com.moonwalk.strategy.PrepTimeStrategy;
import com.moonwalk.strategy.StrategyRegistry;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Handles restaurant registration, order validation, countdown lookups, and execution history.
 */
public class OrderService {

    private final OrderRepository repository;
    private final StrategyRegistry strategyRegistry;
    private static final int MAX_ORDER_LIST = 500;

    private final KitchenEngine kitchenEngine;
    private final Clock clock;
    private final Object registrationLock = new Object();

    public OrderService(
            OrderRepository repository,
            StrategyRegistry strategyRegistry,
            KitchenEngine kitchenEngine
    ) {
        this(repository, strategyRegistry, kitchenEngine, Clock.systemUTC());
    }

    public OrderService(
            OrderRepository repository,
            StrategyRegistry strategyRegistry,
            KitchenEngine kitchenEngine,
            Clock clock
    ) {
        this.repository = repository;
        this.strategyRegistry = strategyRegistry;
        this.kitchenEngine = kitchenEngine;
        this.clock = clock;
    }

    public RestaurantProfile registerRestaurant(RestaurantProfile profile) {
        strategyRegistry.getOrThrow(profile.getDefaultStrategy());
        synchronized (registrationLock) {
            if (repository.findRestaurantById(profile.getRestaurantId()).isPresent()) {
                throw new ConflictException("Restaurant already exists: " + profile.getRestaurantId());
            }
            repository.saveRestaurant(profile);
        }
        kitchenEngine.invalidateRestaurant(profile.getRestaurantId());
        return profile;
    }

    public RestaurantProfile getRestaurant(String restaurantId) {
        return repository.findRestaurantById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant not found: " + restaurantId));
    }

    public List<RestaurantProfile> listRestaurants() {
        return repository.findAllRestaurants();
    }

    public CountdownSnapshot placeOrder(
            String restaurantId,
            String customerName,
            Map<String, Integer> itemQuantities,
            String strategyOverride
    ) {
        if (customerName == null || customerName.isBlank()) {
            throw new OrderValidationException("customerName cannot be empty");
        }
        if (itemQuantities == null || itemQuantities.isEmpty()) {
            throw new OrderValidationException("Order must contain at least one item");
        }

        RestaurantProfile restaurant = getRestaurant(restaurantId);
        List<OrderItem> resolvedItems = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : itemQuantities.entrySet()) {
            MenuItem menuItem = restaurant.getMenuItem(entry.getKey());
            if (menuItem == null) {
                throw new OrderValidationException(
                        "Unknown menu item '" + entry.getKey() + "' for restaurant '" + restaurantId + "'");
            }
            Integer qty = entry.getValue();
            if (qty == null || qty <= 0) {
                throw new OrderValidationException("Quantity must be > 0 for item: " + entry.getKey());
            }
            resolvedItems.add(new OrderItem(menuItem, qty));
        }

        String chosenAlgorithm = (strategyOverride == null || strategyOverride.isBlank())
                ? restaurant.getDefaultStrategy()
                : strategyOverride;
        PrepTimeStrategy strategy = strategyRegistry.getOrThrow(chosenAlgorithm);

        Instant now = clock.instant();
        Order order;
        synchronized (kitchenEngine.lockFor(restaurantId)) {
            List<Order> backlog = kitchenEngine.getActiveBacklog(restaurantId);
            KitchenSnapshot snapshot = new KitchenSnapshot(restaurant, backlog, now);
            int estimatedSeconds = strategy.estimateSeconds(snapshot, resolvedItems);

            order = new Order(
                    "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                    restaurantId,
                    customerName.trim(),
                    resolvedItems,
                    OrderStatus.QUEUED,
                    strategy.name(),
                    estimatedSeconds,
                    0,
                    now,
                    null,
                    null
            );
            kitchenEngine.submitOrder(restaurant, order, now);
        }

        return order.toSnapshot(now);
    }

    public CountdownSnapshot getOrderCountdown(String orderId) {
        Order order = getOrderOrThrow(orderId);
        return order.toSnapshot(clock.instant());
    }

    public List<CountdownSnapshot> getRestaurantCountdowns(String restaurantId) {
        return getRestaurantCountdowns(restaurantId, MAX_ORDER_LIST);
    }

    /** Newest orders first; the limit keeps dashboard polling cheap as order history grows. */
    public List<CountdownSnapshot> getRestaurantCountdowns(String restaurantId, int limit) {
        getRestaurant(restaurantId);
        int boundedLimit = Math.min(MAX_ORDER_LIST, Math.max(1, limit));
        Instant now = clock.instant();
        List<CountdownSnapshot> snapshots = new ArrayList<>();
        for (Order order : repository.findRecentOrdersByRestaurant(restaurantId, boundedLimit)) {
            snapshots.add(order.toSnapshot(now));
        }
        return snapshots;
    }

    // Status checks live in the engine, under the restaurant lock, so two requests cannot race past them.
    public CountdownSnapshot completeOrder(String orderId) {
        Order stored = getOrderOrThrow(orderId);
        RestaurantProfile restaurant = getRestaurant(stored.getRestaurantId());
        Instant now = clock.instant();
        Order updated = kitchenEngine.markCompleted(restaurant, orderId, now);
        return updated.toSnapshot(now);
    }

    public CountdownSnapshot cancelOrder(String orderId) {
        Order stored = getOrderOrThrow(orderId);
        RestaurantProfile restaurant = getRestaurant(stored.getRestaurantId());
        Instant now = clock.instant();
        Order updated = kitchenEngine.markCancelled(restaurant, orderId, now);
        return updated.toSnapshot(now);
    }

    public List<OrderExecutionLog> getOrderExecutions(String orderId) {
        getOrderOrThrow(orderId);
        return repository.findExecutionLogsByOrder(orderId);
    }

    public List<OrderExecutionLog> getRecentExecutions(String restaurantId, int limit) {
        getRestaurant(restaurantId);
        int boundedLimit = Math.min(200, Math.max(1, limit));
        return repository.findRecentExecutionLogs(restaurantId, boundedLimit);
    }

    private Order getOrderOrThrow(String orderId) {
        return repository.findOrderById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
    }
}
