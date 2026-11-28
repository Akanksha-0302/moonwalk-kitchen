package com.moonwalk.api;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.moonwalk.exception.MoonWalkException;
import com.moonwalk.exception.OrderValidationException;
import com.moonwalk.model.MenuItem;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.model.StationType;
import com.moonwalk.service.OrderService;
import com.moonwalk.strategy.PrepTimeStrategy;
import com.moonwalk.strategy.StrategyRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Routes REST API and dashboard requests. Kept separate from socket I/O so routes can be tested directly.
 */
public class ApiRouter {

    private static final Logger log = LoggerFactory.getLogger(ApiRouter.class);

    private final OrderService orderService;
    private final StrategyRegistry strategyRegistry;
    private final ObjectMapper mapper;
    private final byte[] dashboardHtml;

    public ApiRouter(OrderService orderService, StrategyRegistry strategyRegistry) {
        this.orderService = orderService;
        this.strategyRegistry = strategyRegistry;
        this.mapper = createMapper();
        this.dashboardHtml = loadDashboardHtml();
    }

    private static final java.util.regex.Pattern ID_PATTERN =
            java.util.regex.Pattern.compile("^[a-z0-9][a-z0-9-]{0,63}$");
    private static final int DEFAULT_ORDER_LIMIT = 100;

    public ApiResponse handle(String rawMethod, String path, byte[] requestBody) {
        return handle(rawMethod, path, null, requestBody);
    }

    public ApiResponse handle(String rawMethod, String path, String rawQuery, byte[] requestBody) {
        String method = rawMethod == null ? "GET" : rawMethod.toUpperCase();
        try {
            if ("/".equals(path) || "/index.html".equals(path)) {
                if (!"GET".equals(method)) {
                    return json(405, Map.of("error", "Method Not Allowed"));
                }
                return new ApiResponse(200, "text/html; charset=UTF-8", dashboardHtml);
            }

            if ("GET".equals(method) && "/api/health".equals(path)) {
                return json(200, Map.of("status", "UP", "timestamp", Instant.now()));
            }

            if ("GET".equals(method) && "/api/strategies".equals(path)) {
                List<Map<String, String>> list = new ArrayList<>();
                for (PrepTimeStrategy strategy : strategyRegistry.getAll()) {
                    list.add(Map.of("name", strategy.name(), "description", strategy.description()));
                }
                return json(200, list);
            }

            if ("/api/restaurants".equals(path)) {
                if ("GET".equals(method)) {
                    return json(200, orderService.listRestaurants());
                }
                if ("POST".equals(method)) {
                    CreateRestaurantRequest req = readBody(requestBody, CreateRestaurantRequest.class);
                    return json(201, orderService.registerRestaurant(toRestaurantProfile(req)));
                }
            }

            String[] parts = path.split("/");
            if (parts.length < 4 || !"api".equals(parts[1])) {
                return json(404, Map.of("error", "Not found: " + method + " " + path));
            }
            if ("restaurants".equals(parts[2])) {
                String restaurantId = parts[3];
                if (parts.length == 4 && "GET".equals(method)) {
                    return json(200, orderService.getRestaurant(restaurantId));
                }
                if (parts.length == 5 && "orders".equals(parts[4])) {
                    if ("GET".equals(method)) {
                        int limit = queryInt(rawQuery, "limit", DEFAULT_ORDER_LIMIT);
                        return json(200, orderService.getRestaurantCountdowns(restaurantId, limit));
                    }
                    if ("POST".equals(method)) {
                        PlaceOrderRequest req = readBody(requestBody, PlaceOrderRequest.class);
                        return json(201, orderService.placeOrder(
                                restaurantId, req.customerName(), req.items(), req.strategy()));
                    }
                }
                if (parts.length == 5 && "executions".equals(parts[4]) && "GET".equals(method)) {
                    return json(200, orderService.getRecentExecutions(restaurantId, 50));
                }
            }

            if ("orders".equals(parts[2])) {
                String orderId = parts[3];
                if (parts.length == 4 && "GET".equals(method)) {
                    return json(200, orderService.getOrderCountdown(orderId));
                }
                if (parts.length == 5 && "complete".equals(parts[4]) && "POST".equals(method)) {
                    return json(200, orderService.completeOrder(orderId));
                }
                if (parts.length == 5 && "cancel".equals(parts[4]) && "POST".equals(method)) {
                    return json(200, orderService.cancelOrder(orderId));
                }
                if (parts.length == 5 && "executions".equals(parts[4]) && "GET".equals(method)) {
                    return json(200, orderService.getOrderExecutions(orderId));
                }
            }

            return json(404, Map.of("error", "Not found: " + method + " " + path));
        } catch (MoonWalkException ex) {
            return json(ex.getHttpStatus(), Map.of("error", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return json(400, Map.of("error", ex.getMessage()));
        } catch (Exception ex) {
            log.error("Unhandled error on {} {}", method, path, ex);
            return json(500, Map.of("error", "Internal server error"));
        }
    }

    private RestaurantProfile toRestaurantProfile(CreateRestaurantRequest req) {
        if (req == null) {
            throw new OrderValidationException("Request body is required");
        }
        if (req.restaurantId() == null || !ID_PATTERN.matcher(req.restaurantId()).matches()) {
            throw new OrderValidationException(
                    "restaurantId must be 1-64 characters: lowercase letters, digits and hyphens, not starting with a hyphen");
        }
        Map<StationType, Integer> stations = new EnumMap<>(StationType.class);
        if (req.stations() != null) {
            for (Map.Entry<String, Integer> entry : req.stations().entrySet()) {
                if (entry.getValue() == null || entry.getValue() <= 0) {
                    throw new OrderValidationException("Station capacity must be > 0 for: " + entry.getKey());
                }
                stations.put(parseStationType(entry.getKey()), entry.getValue());
            }
        }
        Map<String, MenuItem> menu = new LinkedHashMap<>();
        if (req.menu() != null) {
            for (MenuItemDto dto : req.menu()) {
                if (dto == null || dto.itemId() == null || !ID_PATTERN.matcher(dto.itemId()).matches()) {
                    throw new OrderValidationException(
                            "Each menu itemId must be 1-64 characters: lowercase letters, digits and hyphens");
                }
                MenuItem item = new MenuItem(
                        dto.itemId(),
                        dto.name(),
                        parseStationType(dto.stationType()),
                        dto.basePrepSeconds(),
                        dto.complexityFactor() <= 0 ? 1.0 : dto.complexityFactor()
                );
                menu.put(item.itemId(), item);
            }
        }
        return new RestaurantProfile(
                req.restaurantId(),
                req.name(),
                req.theme(),
                req.chefCount(),
                req.defaultStrategy(),
                stations,
                menu
        );
    }

    private static StationType parseStationType(String value) {
        if (value == null || value.isBlank()) {
            throw new OrderValidationException("stationType is required");
        }
        try {
            return StationType.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new OrderValidationException(
                    "Unknown stationType '" + value + "'. Allowed: " + java.util.Arrays.toString(StationType.values()));
        }
    }

    private static int queryInt(String rawQuery, String key, int fallback) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return fallback;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && key.equals(pair.substring(0, eq))) {
                try {
                    return Integer.parseInt(pair.substring(eq + 1).trim());
                } catch (NumberFormatException e) {
                    throw new OrderValidationException("Query parameter '" + key + "' must be an integer");
                }
            }
        }
        return fallback;
    }

    private <T> T readBody(byte[] bytes, Class<T> type) {
        if (bytes == null || bytes.length == 0) {
            throw new OrderValidationException("Request body cannot be empty");
        }
        try {
            return mapper.readValue(bytes, type);
        } catch (Exception e) {
            throw new OrderValidationException("Invalid JSON: " + e.getMessage());
        }
    }

    private ApiResponse json(int statusCode, Object payload) {
        try {
            byte[] bytes = mapper.writeValueAsBytes(payload);
            return new ApiResponse(statusCode, "application/json; charset=UTF-8", bytes);
        } catch (Exception e) {
            byte[] fallback = "{\"error\":\"JSON error\"}".getBytes(StandardCharsets.UTF_8);
            return new ApiResponse(500, "application/json; charset=UTF-8", fallback);
        }
    }

    private ObjectMapper createMapper() {
        ObjectMapper om = new ObjectMapper();
        om.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        SimpleModule module = new SimpleModule();
        module.addSerializer(Instant.class, new JsonSerializer<>() {
            @Override
            public void serialize(Instant value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
                gen.writeString(value.toString());
            }
        });
        om.registerModule(module);
        return om;
    }

    private byte[] loadDashboardHtml() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("web/index.html")) {
            if (in == null) {
                return "<h1>MoonWalk Server Running</h1>".getBytes(StandardCharsets.UTF_8);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            return "<h1>MoonWalk Server Running</h1>".getBytes(StandardCharsets.UTF_8);
        }
    }

    public record ApiResponse(int statusCode, String contentType, byte[] body) {
        public String bodyAsString() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    private record PlaceOrderRequest(String customerName, Map<String, Integer> items, String strategy) {}

    private record CreateRestaurantRequest(
            String restaurantId,
            String name,
            String theme,
            int chefCount,
            String defaultStrategy,
            Map<String, Integer> stations,
            List<MenuItemDto> menu
    ) {}

    private record MenuItemDto(
            String itemId,
            String name,
            String stationType,
            int basePrepSeconds,
            double complexityFactor
    ) {}
}
