package com.moonwalk;

import com.moonwalk.model.MenuItem;
import com.moonwalk.model.Order;
import com.moonwalk.model.OrderItem;
import com.moonwalk.model.OrderStatus;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.model.StationType;
import com.moonwalk.strategy.FifoStrategy;
import com.moonwalk.strategy.KitchenSnapshot;
import com.moonwalk.strategy.ParallelStationStrategy;
import com.moonwalk.strategy.ShortestJobFirstStrategy;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StrategyComparisonTest {

    private static final Instant START_TIME = Instant.parse("2026-11-26T12:00:00Z");

    @Test
    void parallelStationRunsDistinctStationsConcurrently() {
        RestaurantProfile moonWalk = Main.createMoonWalkProfile();
        ParallelStationStrategy parallel = new ParallelStationStrategy();
        FifoStrategy fifo = new FifoStrategy();

        MenuItem burger = moonWalk.getMenuItem("lunar-burger"); // GRILL: 25 * 1.2 = 30s
        MenuItem shake = moonWalk.getMenuItem("moon-shake");    // DRINK_BAR: 10 * 1.0 = 10s
        List<OrderItem> combo = List.of(new OrderItem(burger, 1), new OrderItem(shake, 1));

        KitchenSnapshot emptyKitchen = new KitchenSnapshot(moonWalk, List.of(), START_TIME);

        int parallelEst = parallel.estimateSeconds(emptyKitchen, combo);
        int fifoEst = fifo.estimateSeconds(emptyKitchen, combo);

        assertEquals(30, parallelEst);
        assertEquals(40, fifoEst);
        assertTrue(parallelEst < fifoEst);
    }

    @Test
    void shortestJobFirstPrioritizesFastOrderAheadOfHeavyQueuedOrder() {
        RestaurantProfile profile = singleChefProfile();
        MenuItem steak = profile.getMenuItem("steak");
        MenuItem drink = profile.getMenuItem("drink");

        Order heavyQueued = new Order(
                "ORD-HEAVY", profile.getRestaurantId(), "Bob",
                List.of(new OrderItem(steak, 1)),
                OrderStatus.QUEUED, FifoStrategy.NAME, 120, 0, START_TIME, null, null
        );

        KitchenSnapshot snapshot = new KitchenSnapshot(profile, List.of(heavyQueued), START_TIME);
        List<OrderItem> quickOrder = List.of(new OrderItem(drink, 1));

        int fifoEstimate = new FifoStrategy().estimateSeconds(snapshot, quickOrder);
        int sjfEstimate = new ShortestJobFirstStrategy().estimateSeconds(snapshot, quickOrder);

        assertEquals(130, fifoEstimate);
        assertEquals(10, sjfEstimate);
    }

    @Test
    void batchingMultiplePortionsAppliesIncrementalEfficiency() {
        MenuItem fries = new MenuItem("fries", "Crater Fries", StationType.FRYER, 100, 1.0);
        OrderItem one = new OrderItem(fries, 1);
        OrderItem two = new OrderItem(fries, 2);

        assertEquals(100, one.effectivePrepSeconds());
        assertEquals(170, two.effectivePrepSeconds());
    }

    private RestaurantProfile singleChefProfile() {
        Map<StationType, Integer> stations = new EnumMap<>(StationType.class);
        stations.put(StationType.GRILL, 1);
        stations.put(StationType.DRINK_BAR, 1);
        Map<String, MenuItem> menu = Map.of(
                "steak", new MenuItem("steak", "Grilled Steak", StationType.GRILL, 120, 1.0),
                "drink", new MenuItem("drink", "Soda", StationType.DRINK_BAR, 10, 1.0)
        );
        return new RestaurantProfile("test", "Test Kitchen", "Standard", 1, FifoStrategy.NAME, stations, menu);
    }
}
