package com.moonwalk;

import com.moonwalk.exception.ConflictException;
import com.moonwalk.exception.DatabaseAccessException;
import com.moonwalk.exception.OrderValidationException;
import com.moonwalk.model.CountdownSnapshot;
import com.moonwalk.model.MenuItem;
import com.moonwalk.model.Order;
import com.moonwalk.model.OrderStatus;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.model.StationType;
import com.moonwalk.repository.InMemoryOrderRepository;
import com.moonwalk.service.KitchenEngine;
import com.moonwalk.service.OrderService;
import com.moonwalk.strategy.FifoStrategy;
import com.moonwalk.strategy.KitchenSnapshot;
import com.moonwalk.strategy.ShortestJobFirstStrategy;
import com.moonwalk.strategy.StrategyRegistry;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression tests for order lifecycle rules, queue ordering, estimate accuracy and persistence failures.
 */
class KitchenEngineRegressionTest {

    private static final Instant T0 = Instant.parse("2026-11-27T12:00:00Z");

    private static final class TestClock extends Clock {
        private Instant current = T0;

        void advanceSeconds(long seconds) {
            current = current.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    /** Repository whose writes can be made to fail on demand. */
    private static final class FlakyRepository extends InMemoryOrderRepository {
        volatile boolean failSaveOrder;
        volatile boolean failReadyUpdate;

        @Override
        public void saveOrder(Order order) {
            if (failSaveOrder) {
                throw new DatabaseAccessException("simulated outage", null);
            }
            super.saveOrder(order);
        }

        @Override
        public void updateOrder(Order order) {
            if (failReadyUpdate && order.getStatus() == OrderStatus.READY) {
                throw new DatabaseAccessException("simulated outage", null);
            }
            super.updateOrder(order);
        }
    }

    private static RestaurantProfile kitchen(String id, int chefs, String strategy) {
        Map<StationType, Integer> stations = new EnumMap<>(StationType.class);
        stations.put(StationType.GRILL, 5);
        stations.put(StationType.DRINK_BAR, 5);
        Map<String, MenuItem> menu = new LinkedHashMap<>();
        menu.put("steak", new MenuItem("steak", "Steak", StationType.GRILL, 100, 1.0));
        menu.put("soda", new MenuItem("soda", "Soda", StationType.DRINK_BAR, 10, 1.0));
        return new RestaurantProfile(id, "Kitchen " + id, "Test", chefs, strategy, stations, menu);
    }

    private final TestClock clock = new TestClock();
    private final FlakyRepository repo = new FlakyRepository();
    private final KitchenEngine engine = new KitchenEngine(repo, clock, 1000, false);
    private final OrderService service = new OrderService(repo, new StrategyRegistry(), engine, clock);

    @Test
    void onlyReadyOrdersCanBeCompletedAndOnlyOnce() {
        service.registerRestaurant(kitchen("k1", 1, FifoStrategy.NAME));
        String id = service.placeOrder("k1", "Ann", Map.of("soda", 1), null).orderId();

        assertThrows(OrderValidationException.class, () -> service.completeOrder(id));

        clock.advanceSeconds(10);
        engine.tickAll(clock.instant());
        assertEquals(OrderStatus.COMPLETED, service.completeOrder(id).status());

        assertThrows(OrderValidationException.class, () -> service.completeOrder(id));
        assertThrows(OrderValidationException.class, () -> service.cancelOrder(id));
        assertEquals(3, service.getOrderExecutions(id).size());
    }

    @Test
    void shortestJobFirstStartsTheLighterQueuedOrderFirst() {
        service.registerRestaurant(kitchen("sjf", 1, ShortestJobFirstStrategy.NAME));
        service.placeOrder("sjf", "first", Map.of("soda", 1), null);
        String heavy = service.placeOrder("sjf", "heavy", Map.of("steak", 1), null).orderId();
        clock.advanceSeconds(1);
        String light = service.placeOrder("sjf", "light", Map.of("soda", 2), null).orderId();

        clock.advanceSeconds(9);
        engine.tickAll(clock.instant());

        assertEquals(OrderStatus.PREPARING, service.getOrderCountdown(light).status());
        assertEquals(OrderStatus.QUEUED, service.getOrderCountdown(heavy).status());
    }

    @Test
    void fifoKitchenKeepsArrivalOrder() {
        service.registerRestaurant(kitchen("fifo", 1, FifoStrategy.NAME));
        service.placeOrder("fifo", "first", Map.of("soda", 1), null);
        String heavy = service.placeOrder("fifo", "heavy", Map.of("steak", 1), null).orderId();
        clock.advanceSeconds(1);
        String light = service.placeOrder("fifo", "light", Map.of("soda", 1), null).orderId();

        clock.advanceSeconds(9);
        engine.tickAll(clock.instant());

        assertEquals(OrderStatus.PREPARING, service.getOrderCountdown(heavy).status());
        assertEquals(OrderStatus.QUEUED, service.getOrderCountdown(light).status());
    }

    @Test
    void queueWaitIsNotCountedAsCookingWork() {
        RestaurantProfile profile = kitchen("est", 1, FifoStrategy.NAME);
        MenuItem soda = profile.getMenuItem("soda");
        // 10s of real work but a 300s countdown, because it waited behind other orders.
        Order waiting = new Order("W", "est", "Bob", List.of(new com.moonwalk.model.OrderItem(soda, 1)),
                OrderStatus.QUEUED, FifoStrategy.NAME, 300, 0, T0, null, null);
        KitchenSnapshot snapshot = new KitchenSnapshot(profile, List.of(waiting), T0);

        int estimate = new FifoStrategy().estimateSeconds(snapshot, List.of(new com.moonwalk.model.OrderItem(soda, 1)));

        // 10s queue work + 10s own work, with the 15% single-station congestion penalty applied to 2 sodas.
        assertTrue(estimate < 40, "estimate should not include the other order's wait, was " + estimate);
    }

    @Test
    void failedSaveDoesNotLeaveAGhostOrderInTheKitchen() {
        service.registerRestaurant(kitchen("k4", 1, FifoStrategy.NAME));
        repo.failSaveOrder = true;
        assertThrows(DatabaseAccessException.class,
                () -> service.placeOrder("k4", "Ann", Map.of("soda", 1), null));
        assertTrue(engine.getActiveBacklog("k4").isEmpty());

        repo.failSaveOrder = false;
        CountdownSnapshot ok = service.placeOrder("k4", "Ben", Map.of("soda", 1), null);
        assertEquals(OrderStatus.PREPARING, ok.status());
    }

    @Test
    void readyTransitionIsRetriedAfterATransientDatabaseFailure() {
        service.registerRestaurant(kitchen("k5", 1, FifoStrategy.NAME));
        String id = service.placeOrder("k5", "Ann", Map.of("soda", 1), null).orderId();

        repo.failReadyUpdate = true;
        clock.advanceSeconds(10);
        engine.tickAll(clock.instant());

        repo.failReadyUpdate = false;
        clock.advanceSeconds(1);
        engine.tickAll(clock.instant());

        assertEquals(OrderStatus.READY, repo.findOrderById(id).orElseThrow().getStatus());
        long readyLogs = service.getOrderExecutions(id).stream()
                .filter(l -> l.orderStatus() == OrderStatus.READY).count();
        assertEquals(1, readyLogs);
    }

    @Test
    void registeringTheSameRestaurantTwiceIsAConflict() {
        service.registerRestaurant(kitchen("dup", 1, FifoStrategy.NAME));
        ConflictException ex = assertThrows(ConflictException.class,
                () -> service.registerRestaurant(kitchen("dup", 2, FifoStrategy.NAME)));
        assertEquals(409, ex.getHttpStatus());
    }

    @Test
    void concurrentCompletesHaveExactlyOneWinner() throws Exception {
        service.registerRestaurant(kitchen("k7", 2, FifoStrategy.NAME));
        String id = service.placeOrder("k7", "Ann", Map.of("soda", 1), null).orderId();
        clock.advanceSeconds(10);
        engine.tickAll(clock.instant());

        AtomicInteger wins = new AtomicInteger();
        Thread[] threads = new Thread[8];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = new Thread(() -> {
                try {
                    service.completeOrder(id);
                    wins.incrementAndGet();
                } catch (OrderValidationException expected) {
                    // lost the race
                }
            });
            threads[i].start();
        }
        for (Thread t : threads) {
            t.join();
        }
        assertEquals(1, wins.get());
    }
}
