package com.moonwalk;

import com.moonwalk.api.ApiRouter;
import com.moonwalk.repository.InMemoryOrderRepository;
import com.moonwalk.service.KitchenEngine;
import com.moonwalk.service.OrderService;
import com.moonwalk.strategy.StrategyRegistry;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoonWalkHttpServerTest {

    @Test
    void restApiPlacesOrderCreatesRestaurantsAndReturnsExecutionLogs() {
        InMemoryOrderRepository repo = new InMemoryOrderRepository();
        StrategyRegistry registry = new StrategyRegistry();
        try (KitchenEngine engine = new KitchenEngine(repo, 1000)) {
            OrderService service = new OrderService(repo, registry, engine);
            Main.seedDefaultRestaurants(service);
            ApiRouter router = new ApiRouter(service, registry);

            ApiRouter.ApiResponse home = router.handle("GET", "/", null);
            assertEquals(200, home.statusCode());
            assertTrue(home.bodyAsString().contains("MoonWalk Kitchen Countdown"));

            ApiRouter.ApiResponse health = router.handle("GET", "/api/health", null);
            assertEquals(200, health.statusCode());
            assertTrue(health.bodyAsString().contains("\"status\":\"UP\""));

            String orderJson = """
                    {
                      "customerName": "Alex",
                      "strategy": "PARALLEL_STATION_LOAD_BALANCED",
                      "items": { "lunar-burger": 1, "moon-shake": 1 }
                    }
                    """;
            ApiRouter.ApiResponse placed = router.handle(
                    "POST", "/api/restaurants/moonwalk/orders", orderJson.getBytes(StandardCharsets.UTF_8));
            assertEquals(201, placed.statusCode());
            assertTrue(placed.bodyAsString().contains("\"estimatedSeconds\":30"));
            assertTrue(placed.bodyAsString().contains("\"algorithmChosen\":\"PARALLEL_STATION_LOAD_BALANCED\""));

            ApiRouter.ApiResponse execLogs = router.handle("GET", "/api/restaurants/moonwalk/executions", null);
            assertEquals(200, execLogs.statusCode());
            assertTrue(execLogs.bodyAsString().contains("\"orderStatus\":\"PREPARING\""));

            String newRestaurantJson = """
                    {
                      "restaurantId": "bistro-9",
                      "name": "Bistro 9",
                      "theme": "Bistro",
                      "chefCount": 2,
                      "defaultStrategy": "FIFO_QUEUE",
                      "stations": { "GRILL": 2 },
                      "menu": [
                        { "itemId": "grilled-steak", "name": "Grilled Steak", "stationType": "GRILL", "basePrepSeconds": 45, "complexityFactor": 1.2 }
                      ]
                    }
                    """;
            ApiRouter.ApiResponse createdRest = router.handle(
                    "POST", "/api/restaurants", newRestaurantJson.getBytes(StandardCharsets.UTF_8));
            assertEquals(201, createdRest.statusCode());
            assertTrue(createdRest.bodyAsString().contains("\"restaurantId\":\"bistro-9\""));

            ApiRouter.ApiResponse badReq = router.handle(
                    "POST", "/api/restaurants/moonwalk/orders",
                    "{\"customerName\":\"\",\"items\":{}}".getBytes(StandardCharsets.UTF_8));
            assertEquals(400, badReq.statusCode());

            ApiRouter.ApiResponse notFound = router.handle("GET", "/api/does-not-exist", null);
            assertEquals(404, notFound.statusCode());

            // Re-registering an existing id is a conflict rather than a silent overwrite.
            ApiRouter.ApiResponse duplicate = router.handle(
                    "POST", "/api/restaurants", newRestaurantJson.getBytes(StandardCharsets.UTF_8));
            assertEquals(409, duplicate.statusCode());

            // Ids are restricted so they stay safe inside URL paths.
            String badId = newRestaurantJson.replace("bistro-9", "Bad/Id");
            assertEquals(400, router.handle("POST", "/api/restaurants", badId.getBytes(StandardCharsets.UTF_8)).statusCode());

            // Unknown station types are a client error, not a server error.
            String badStation = newRestaurantJson.replace("bistro-9", "bistro-10").replace("\"GRILL\": 2", "\"LASER\": 2");
            assertEquals(400, router.handle("POST", "/api/restaurants", badStation.getBytes(StandardCharsets.UTF_8)).statusCode());

            // Order listing honours ?limit= and rejects non-numeric values.
            for (int i = 0; i < 3; i++) {
                router.handle("POST", "/api/restaurants/moonwalk/orders",
                        "{\"customerName\":\"Guest\",\"items\":{\"moon-shake\":1}}".getBytes(StandardCharsets.UTF_8));
            }
            ApiRouter.ApiResponse limited = router.handle("GET", "/api/restaurants/moonwalk/orders", "limit=2", null);
            assertEquals(200, limited.statusCode());
            assertEquals(2, limited.bodyAsString().split("\"orderId\"", -1).length - 1);
            assertEquals(400, router.handle("GET", "/api/restaurants/moonwalk/orders", "limit=abc", null).statusCode());

            // Paths outside /api/... never reach the REST routes.
            assertEquals(404, router.handle("GET", "/x/restaurants/moonwalk/orders", null).statusCode());
        }
    }
}
