package com.moonwalk.service;

import com.moonwalk.exception.OrderValidationException;
import com.moonwalk.exception.ResourceNotFoundException;
import com.moonwalk.model.Order;
import com.moonwalk.model.OrderExecutionLog;
import com.moonwalk.model.OrderStatus;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.repository.OrderRepository;
import com.moonwalk.strategy.ShortestJobFirstStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Runs the background kitchen loop, advances active orders every tick,
 * and records every state transition to the database.
 *
 * <p>All state changes for a restaurant happen under that restaurant's lock, and the in-memory
 * active list is the source of truth for orders that are still QUEUED or PREPARING.
 */
public class KitchenEngine implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(KitchenEngine.class);

    private final OrderRepository repository;
    private final Clock clock;
    private final Map<String, Object> restaurantLocks = new ConcurrentHashMap<>();
    private final Map<String, List<Order>> activeOrdersByRestaurant = new ConcurrentHashMap<>();
    private final Map<String, RestaurantProfile> profileCache = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler;

    public KitchenEngine(OrderRepository repository, long tickIntervalMs) {
        this(repository, Clock.systemUTC(), tickIntervalMs, true);
    }

    public KitchenEngine(OrderRepository repository, Clock clock, long tickIntervalMs, boolean startScheduler) {
        this.repository = repository;
        this.clock = clock;

        loadPendingOrders();

        if (startScheduler) {
            this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "moonwalk-kitchen-tick");
                t.setDaemon(true);
                t.setUncaughtExceptionHandler((thread, ex) ->
                        log.error("Unexpected error in {}", thread.getName(), ex));
                return t;
            });
            long interval = Math.max(200L, tickIntervalMs);
            this.scheduler.scheduleAtFixedRate(this::safeTickAll, interval, interval, TimeUnit.MILLISECONDS);
        } else {
            this.scheduler = null;
        }
    }

    // Reload any unfinished orders when the server restarts against a persistent database.
    private void loadPendingOrders() {
        for (RestaurantProfile profile : repository.findAllRestaurants()) {
            List<Order> pending = new ArrayList<>(repository.findActiveOrdersByRestaurant(profile.getRestaurantId()));
            pending.sort(Comparator.comparing(Order::getCreatedAt));
            activeOrdersByRestaurant.put(profile.getRestaurantId(), pending);
            profileCache.put(profile.getRestaurantId(), profile);
        }
    }

    public Object lockFor(String restaurantId) {
        return restaurantLocks.computeIfAbsent(restaurantId, id -> new Object());
    }

    /** Drops the cached profile so the next tick reloads it after a restaurant is (re)registered. */
    public void invalidateRestaurant(String restaurantId) {
        profileCache.remove(restaurantId);
    }

    public void submitOrder(RestaurantProfile restaurant, Order order, Instant now) {
        synchronized (lockFor(restaurant.getRestaurantId())) {
            List<Order> active = activeOrdersByRestaurant.computeIfAbsent(
                    restaurant.getRestaurantId(), id -> new ArrayList<>());

            int freeChefs = Math.max(0, restaurant.getChefCount() - countPreparing(active));
            String note = "Waiting in queue";
            if (freeChefs > 0) {
                order.markPreparing(now);
                freeChefs--;
                note = "Started cooking";
            }

            // Persist first: if the database rejects the order it must not linger in memory.
            repository.saveOrder(order);
            active.add(order);
            recordExecution(order, now, active.size(), freeChefs, note);
        }
    }

    public List<Order> getActiveBacklog(String restaurantId) {
        synchronized (lockFor(restaurantId)) {
            List<Order> list = activeOrdersByRestaurant.get(restaurantId);
            if (list == null) {
                return List.of();
            }
            List<Order> backlog = new ArrayList<>();
            for (Order order : list) {
                if (order.getStatus().isActiveBacklog()) {
                    backlog.add(order);
                }
            }
            return backlog;
        }
    }

    public void tickAll(Instant now) {
        // Only restaurants with work in flight are touched, so an idle kitchen costs no database calls.
        for (String restaurantId : List.copyOf(activeOrdersByRestaurant.keySet())) {
            try {
                tickRestaurant(restaurantId, now);
            } catch (RuntimeException e) {
                // One failing restaurant must not stall the others.
                log.error("Tick failed for restaurant {}; will retry on next interval", restaurantId, e);
            }
        }
    }

    private void safeTickAll() {
        try {
            tickAll(clock.instant());
        } catch (Throwable t) {
            // Keep the background thread alive even if one tick fails.
            log.error("Kitchen tick failed; will retry on next interval", t);
        }
    }

    private RestaurantProfile profileFor(String restaurantId) {
        RestaurantProfile cached = profileCache.get(restaurantId);
        if (cached != null) {
            return cached;
        }
        RestaurantProfile loaded = repository.findRestaurantById(restaurantId)
                .orElseThrow(() -> new ResourceNotFoundException("Restaurant not found: " + restaurantId));
        profileCache.put(restaurantId, loaded);
        return loaded;
    }

    private void tickRestaurant(String restaurantId, Instant now) {
        synchronized (lockFor(restaurantId)) {
            List<Order> active = activeOrdersByRestaurant.get(restaurantId);
            if (active == null || active.isEmpty()) {
                return;
            }
            RestaurantProfile restaurant = profileFor(restaurantId);

            // An order that is READY but still listed here has not been persisted yet, so it is
            // retried on the next tick instead of silently losing its transition.
            Iterator<Order> it = active.iterator();
            while (it.hasNext()) {
                Order order = it.next();
                if (order.getStatus() == OrderStatus.PREPARING) {
                    int liveElapsed = order.computeLiveElapsedSeconds(now);
                    order.updateElapsed(liveElapsed);
                    if (liveElapsed >= order.getEstimatedSeconds()) {
                        order.markReady(now);
                    }
                }
                if (order.getStatus() == OrderStatus.READY) {
                    try {
                        repository.updateOrder(order);
                    } catch (RuntimeException e) {
                        log.error("Could not persist READY for order {}; retrying next tick", order.getOrderId(), e);
                        continue;
                    }
                    it.remove();
                    recordExecution(order, now, countBacklog(active),
                            Math.max(0, restaurant.getChefCount() - countPreparing(active)), "Ready for pickup");
                }
            }

            int freeChefs = Math.max(0, restaurant.getChefCount() - countPreparing(active));
            if (freeChefs > 0) {
                for (Order next : sortQueuedOrders(restaurant, active)) {
                    if (freeChefs <= 0) {
                        break;
                    }
                    next.markPreparing(now);
                    freeChefs--;
                    try {
                        repository.updateOrder(next);
                    } catch (RuntimeException e) {
                        // In-memory state is already PREPARING; the full row is rewritten when it turns READY.
                        log.error("Could not persist start of order {}", next.getOrderId(), e);
                    }
                    recordExecution(next, now, active.size(), freeChefs, "Chef assigned; started cooking");
                }
            }
        }
    }

    private List<Order> sortQueuedOrders(RestaurantProfile restaurant, List<Order> active) {
        List<Order> queued = new ArrayList<>();
        for (Order order : active) {
            if (order.getStatus() == OrderStatus.QUEUED) {
                queued.add(order);
            }
        }
        if (ShortestJobFirstStrategy.NAME.equalsIgnoreCase(restaurant.getDefaultStrategy())) {
            // Shortest actual cooking effort first; ties go to whoever ordered first.
            queued.sort(Comparator.comparingInt(Order::workSeconds).thenComparing(Order::getCreatedAt));
        } else {
            queued.sort(Comparator.comparing(Order::getCreatedAt));
        }
        return queued;
    }

    /**
     * Marks a READY order as picked up. Lookup and validation happen under the restaurant lock,
     * so concurrent requests cannot both succeed.
     */
    public Order markCompleted(RestaurantProfile restaurant, String orderId, Instant now) {
        synchronized (lockFor(restaurant.getRestaurantId())) {
            Order order = findOrder(restaurant.getRestaurantId(), orderId);
            if (order.getStatus() != OrderStatus.READY) {
                throw new OrderValidationException(
                        "Only READY orders can be completed; order " + orderId + " is " + order.getStatus());
            }
            order.markCompleted(now);
            repository.updateOrder(order);
            removeFromActive(restaurant.getRestaurantId(), orderId);
            recordExecution(order, now, countBacklogFor(restaurant.getRestaurantId()),
                    freeChefsFor(restaurant), "Picked up by customer");
            return order;
        }
    }

    public Order markCancelled(RestaurantProfile restaurant, String orderId, Instant now) {
        synchronized (lockFor(restaurant.getRestaurantId())) {
            Order order = findOrder(restaurant.getRestaurantId(), orderId);
            if (order.getStatus().isTerminal()) {
                throw new OrderValidationException("Order is already finished: " + order.getStatus());
            }
            order.markCancelled(now);
            repository.updateOrder(order);
            removeFromActive(restaurant.getRestaurantId(), orderId);
            recordExecution(order, now, countBacklogFor(restaurant.getRestaurantId()),
                    freeChefsFor(restaurant), "Cancelled");
            return order;
        }
    }

    // The active list holds the live object for in-flight orders; finished ones come from storage.
    private Order findOrder(String restaurantId, String orderId) {
        List<Order> active = activeOrdersByRestaurant.get(restaurantId);
        if (active != null) {
            for (Order candidate : active) {
                if (candidate.getOrderId().equals(orderId)) {
                    return candidate;
                }
            }
        }
        Optional<Order> stored = repository.findOrderById(orderId);
        return stored.orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
    }

    private void removeFromActive(String restaurantId, String orderId) {
        List<Order> list = activeOrdersByRestaurant.get(restaurantId);
        if (list != null) {
            list.removeIf(o -> o.getOrderId().equals(orderId));
        }
    }

    private int countBacklogFor(String restaurantId) {
        return countBacklog(activeOrdersByRestaurant.getOrDefault(restaurantId, List.of()));
    }

    private int freeChefsFor(RestaurantProfile restaurant) {
        List<Order> active = activeOrdersByRestaurant.getOrDefault(restaurant.getRestaurantId(), List.of());
        return Math.max(0, restaurant.getChefCount() - countPreparing(active));
    }

    private int countPreparing(List<Order> active) {
        int count = 0;
        for (Order order : active) {
            if (order.getStatus() == OrderStatus.PREPARING) {
                count++;
            }
        }
        return count;
    }

    private int countBacklog(List<Order> active) {
        int count = 0;
        for (Order order : active) {
            if (order.getStatus().isActiveBacklog()) {
                count++;
            }
        }
        return count;
    }

    // Audit logging must never undo or block an order state change that already succeeded.
    private void recordExecution(
            Order order,
            Instant timestamp,
            int activeBacklogCount,
            int availableChefs,
            String notes
    ) {
        try {
            OrderExecutionLog entry = new OrderExecutionLog(
                    UUID.randomUUID().toString(),
                    order.getOrderId(),
                    order.getRestaurantId(),
                    timestamp,
                    order.getElapsedSeconds(),
                    order.getEstimatedSeconds(),
                    order.getStatus(),
                    order.getAlgorithmChosen(),
                    activeBacklogCount,
                    availableChefs,
                    notes
            );
            repository.appendExecutionLog(entry);
        } catch (RuntimeException e) {
            log.error("Failed to write execution log for order {} ({})", order.getOrderId(), notes, e);
        }
    }

    @Override
    public void close() {
        if (scheduler != null) {
            log.info("Stopping kitchen scheduler...");
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                }
            } catch (InterruptedException e) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}
