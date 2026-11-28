package com.moonwalk;

import com.moonwalk.api.MoonWalkHttpServer;
import com.moonwalk.config.AppConfig;
import com.moonwalk.config.DatabaseManager;
import com.moonwalk.model.MenuItem;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.model.StationType;
import com.moonwalk.repository.InMemoryOrderRepository;
import com.moonwalk.repository.OrderRepository;
import com.moonwalk.service.KitchenEngine;
import com.moonwalk.service.OrderService;
import com.moonwalk.strategy.ParallelStationStrategy;
import com.moonwalk.strategy.ShortestJobFirstStrategy;
import com.moonwalk.strategy.StrategyRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) throws Exception {
        AppConfig config = AppConfig.load();

        DatabaseManager dbManager = null;
        OrderRepository repository;
        if (config.isMySqlMode()) {
            log.info("Using MySQL database with Spring Data JDBC: {}", config.getDbUrl());
            dbManager = new DatabaseManager(config);
            repository = dbManager.getOrderRepository();
        } else {
            log.info("Using in-memory storage");
            repository = new InMemoryOrderRepository();
        }

        StrategyRegistry strategyRegistry = new StrategyRegistry();
        KitchenEngine kitchenEngine = new KitchenEngine(repository, config.getKitchenTickMs());
        OrderService orderService = new OrderService(repository, strategyRegistry, kitchenEngine);

        seedDefaultRestaurants(orderService);

        MoonWalkHttpServer httpServer = new MoonWalkHttpServer(
                config.getServerPort(), orderService, strategyRegistry);

        DatabaseManager dbToClose = dbManager;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("Shutting down MoonWalk server...");
            closeQuietly(httpServer);
            closeQuietly(kitchenEngine);
            closeQuietly(dbToClose);
        }, "moonwalk-shutdown"));

        httpServer.start();
    }

    public static void seedDefaultRestaurants(OrderService orderService) {
        if (orderService.listRestaurants().stream().noneMatch(r -> "moonwalk".equals(r.getRestaurantId()))) {
            orderService.registerRestaurant(createMoonWalkProfile());
        }
        if (orderService.listRestaurants().stream().noneMatch(r -> "starlight-diner".equals(r.getRestaurantId()))) {
            orderService.registerRestaurant(createStarlightDinerProfile());
        }
    }

    public static RestaurantProfile createMoonWalkProfile() {
        Map<StationType, Integer> stations = new EnumMap<>(StationType.class);
        stations.put(StationType.GRILL, 2);
        stations.put(StationType.FRYER, 2);
        stations.put(StationType.OVEN, 1);
        stations.put(StationType.DRINK_BAR, 2);
        stations.put(StationType.PREP_COUNTER, 2);

        Map<String, MenuItem> menu = new LinkedHashMap<>();
        menu.put("lunar-burger", new MenuItem("lunar-burger", "Lunar Burger", StationType.GRILL, 25, 1.2));
        menu.put("crater-fries", new MenuItem("crater-fries", "Crater Fries", StationType.FRYER, 15, 1.0));
        menu.put("orbit-pizza", new MenuItem("orbit-pizza", "Orbit Pizza", StationType.OVEN, 40, 1.3));
        menu.put("moon-shake", new MenuItem("moon-shake", "Moon Shake", StationType.DRINK_BAR, 10, 1.0));
        menu.put("space-salad", new MenuItem("space-salad", "Space Salad", StationType.PREP_COUNTER, 12, 1.1));

        return new RestaurantProfile(
                "moonwalk",
                "MoonWalk Restaurant",
                "Space",
                3,
                ParallelStationStrategy.NAME,
                stations,
                menu
        );
    }

    public static RestaurantProfile createStarlightDinerProfile() {
        Map<StationType, Integer> stations = new EnumMap<>(StationType.class);
        stations.put(StationType.GRILL, 1);
        stations.put(StationType.FRYER, 1);
        stations.put(StationType.OVEN, 2);
        stations.put(StationType.DRINK_BAR, 1);
        stations.put(StationType.PREP_COUNTER, 2);

        Map<String, MenuItem> menu = new LinkedHashMap<>();
        menu.put("margherita-pizza", new MenuItem("margherita-pizza", "Margherita Pizza", StationType.OVEN, 30, 1.2));
        menu.put("pasta-alfredo", new MenuItem("pasta-alfredo", "Pasta Alfredo", StationType.PREP_COUNTER, 22, 1.3));
        menu.put("iced-coffee", new MenuItem("iced-coffee", "Iced Coffee", StationType.DRINK_BAR, 8, 1.0));

        return new RestaurantProfile(
                "starlight-diner",
                "Starlight Diner",
                "Classic Diner",
                2,
                ShortestJobFirstStrategy.NAME,
                stations,
                menu
        );
    }

    private static void closeQuietly(AutoCloseable resource) {
        if (resource != null) {
            try {
                resource.close();
            } catch (Exception e) {
                log.warn("Error closing {}", resource.getClass().getSimpleName(), e);
            }
        }
    }
}
