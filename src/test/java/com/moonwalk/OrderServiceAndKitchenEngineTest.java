package com.moonwalk;

import com.moonwalk.exception.OrderValidationException;
import com.moonwalk.exception.ResourceNotFoundException;
import com.moonwalk.model.CountdownSnapshot;
import com.moonwalk.model.MenuItem;
import com.moonwalk.model.OrderExecutionLog;
import com.moonwalk.model.OrderStatus;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.model.StationType;
import com.moonwalk.repository.InMemoryOrderRepository;
import com.moonwalk.service.KitchenEngine;
import com.moonwalk.service.OrderService;
import com.moonwalk.strategy.FifoStrategy;
import com.moonwalk.strategy.StrategyRegistry;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderServiceAndKitchenEngineTest {

    private static final class TestClock extends Clock {
        private Instant current;

        TestClock(Instant start) {
            this.current = start;
        }

        void advanceSeconds(long seconds) {
            this.current = this.current.plusSeconds(seconds);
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

    @Test
    void countdownProgressesAndLogsAllExecutionEvents() {
        TestClock clock = new TestClock(Instant.parse("2026-11-26T12:00:00Z"));
        InMemoryOrderRepository repo = new InMemoryOrderRepository();
        StrategyRegistry registry = new StrategyRegistry();
        KitchenEngine engine = new KitchenEngine(repo, clock, 1000, false);
        OrderService service = new OrderService(repo, registry, engine, clock);

        Main.seedDefaultRestaurants(service);

        CountdownSnapshot placed = service.placeOrder("moonwalk", "Alex", Map.of("moon-shake", 1), null);
        assertEquals(OrderStatus.PREPARING, placed.status());
        assertEquals(10, placed.estimatedSeconds());
        assertEquals("00:10", placed.formattedCountdown());

        clock.advanceSeconds(4);
        engine.tickAll(clock.instant());
        CountdownSnapshot mid = service.getOrderCountdown(placed.orderId());
        assertEquals(OrderStatus.PREPARING, mid.status());
        assertEquals(4, mid.elapsedSeconds());
        assertEquals(6, mid.remainingSeconds());
        assertEquals("00:06", mid.formattedCountdown());

        clock.advanceSeconds(6);
        engine.tickAll(clock.instant());
        CountdownSnapshot ready = service.getOrderCountdown(placed.orderId());
        assertEquals(OrderStatus.READY, ready.status());
        assertEquals(0, ready.remainingSeconds());
        assertEquals("00:00", ready.formattedCountdown());

        CountdownSnapshot completed = service.completeOrder(placed.orderId());
        assertEquals(OrderStatus.COMPLETED, completed.status());

        List<OrderExecutionLog> logs = service.getOrderExecutions(placed.orderId());
        assertEquals(3, logs.size());
        assertEquals(OrderStatus.PREPARING, logs.get(0).orderStatus());
        assertEquals(OrderStatus.READY, logs.get(1).orderStatus());
        assertEquals(OrderStatus.COMPLETED, logs.get(2).orderStatus());
        assertEquals("PARALLEL_STATION_LOAD_BALANCED", logs.get(0).algorithmChosen());
        assertEquals(10, logs.get(1).timeEstimatedSeconds());
        assertEquals(10, logs.get(1).timeElapsedSeconds());
    }

    @Test
    void multiRestaurantTenantsAreIsolatedAndCustomizable() {
        TestClock clock = new TestClock(Instant.parse("2026-11-26T12:00:00Z"));
        InMemoryOrderRepository repo = new InMemoryOrderRepository();
        KitchenEngine engine = new KitchenEngine(repo, clock, 1000, false);
        OrderService service = new OrderService(repo, new StrategyRegistry(), engine, clock);

        Main.seedDefaultRestaurants(service);

        RestaurantProfile cornerCafe = new RestaurantProfile(
                "corner-cafe",
                "Corner Cafe",
                "Cafe",
                2,
                FifoStrategy.NAME,
                Map.of(StationType.DRINK_BAR, 2),
                Map.of("latte", new MenuItem("latte", "Latte", StationType.DRINK_BAR, 15, 1.0))
        );
        service.registerRestaurant(cornerCafe);

        for (int i = 0; i < 4; i++) {
            service.placeOrder("moonwalk", "Guest-" + i, Map.of("orbit-pizza", 2), null);
        }

        CountdownSnapshot cafeOrder = service.placeOrder("corner-cafe", "Sam", Map.of("latte", 1), null);
        assertEquals(15, cafeOrder.estimatedSeconds());
        assertEquals("FIFO_QUEUE", cafeOrder.algorithmChosen());
    }

    @Test
    void invalidInputsThrowDescriptiveExceptions() {
        InMemoryOrderRepository repo = new InMemoryOrderRepository();
        KitchenEngine engine = new KitchenEngine(repo, 1000);
        OrderService service = new OrderService(repo, new StrategyRegistry(), engine);
        Main.seedDefaultRestaurants(service);

        try {
            assertThrows(ResourceNotFoundException.class, () ->
                    service.placeOrder("unknown-rest", "Alice", Map.of("moon-shake", 1), null));
            assertThrows(OrderValidationException.class, () ->
                    service.placeOrder("moonwalk", "", Map.of("moon-shake", 1), null));
            assertThrows(OrderValidationException.class, () ->
                    service.placeOrder("moonwalk", "Alice", Map.of("bad-dish", 1), null));
            assertThrows(OrderValidationException.class, () ->
                    service.placeOrder("moonwalk", "Alice", Map.of("moon-shake", 0), null));
            assertThrows(OrderValidationException.class, () ->
                    service.placeOrder("moonwalk", "Alice", Map.of("moon-shake", 1), "NON_EXISTENT_ALGO"));
        } finally {
            engine.close();
        }
    }

    @Test
    void concurrentOrderSubmissionsAreThreadSafe() throws Exception {
        TestClock clock = new TestClock(Instant.parse("2026-11-26T12:00:00Z"));
        InMemoryOrderRepository repo = new InMemoryOrderRepository();
        KitchenEngine engine = new KitchenEngine(repo, clock, 1000, false);
        OrderService service = new OrderService(repo, new StrategyRegistry(), engine, clock);
        Main.seedDefaultRestaurants(service);

        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<CountdownSnapshot>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                tasks.add(() -> service.placeOrder("moonwalk", "User-" + idx, Map.of("lunar-burger", 1), null));
            }
            List<Future<CountdownSnapshot>> futures = pool.invokeAll(tasks);
            for (Future<CountdownSnapshot> f : futures) {
                assertTrue(f.get().estimatedSeconds() >= 30);
            }
            assertEquals(threads, service.getRestaurantCountdowns("moonwalk").size());

            long preparing = service.getRestaurantCountdowns("moonwalk").stream()
                    .filter(o -> o.status() == OrderStatus.PREPARING).count();
            long queued = service.getRestaurantCountdowns("moonwalk").stream()
                    .filter(o -> o.status() == OrderStatus.QUEUED).count();
            assertEquals(3, preparing);
            assertEquals(7, queued);
        } finally {
            pool.shutdownNow();
        }
    }
}
