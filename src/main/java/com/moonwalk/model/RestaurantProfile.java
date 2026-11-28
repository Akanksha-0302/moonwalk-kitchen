package com.moonwalk.model;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Kitchen setup, menu, and default estimation strategy for a restaurant.
 */
public class RestaurantProfile {

    private final String restaurantId;
    private final String name;
    private final String theme;
    private final int chefCount;
    private final String defaultStrategy;
    private final Map<StationType, Integer> stationCapacities;
    private final Map<String, MenuItem> menuItems;

    public RestaurantProfile(
            String restaurantId,
            String name,
            String theme,
            int chefCount,
            String defaultStrategy,
            Map<StationType, Integer> stationCapacities,
            Map<String, MenuItem> menuItems
    ) {
        if (restaurantId == null || restaurantId.isBlank()) {
            throw new IllegalArgumentException("restaurantId cannot be empty");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name cannot be empty");
        }
        if (chefCount <= 0) {
            throw new IllegalArgumentException("chefCount must be > 0");
        }

        this.restaurantId = restaurantId;
        this.name = name;
        this.theme = (theme == null || theme.isBlank()) ? "Standard" : theme;
        this.chefCount = chefCount;
        this.defaultStrategy = (defaultStrategy == null || defaultStrategy.isBlank())
                ? "PARALLEL_STATION_LOAD_BALANCED"
                : defaultStrategy;

        EnumMap<StationType, Integer> stations = new EnumMap<>(StationType.class);
        if (stationCapacities != null) {
            stations.putAll(stationCapacities);
        }
        for (StationType type : StationType.values()) {
            stations.putIfAbsent(type, 1);
        }
        this.stationCapacities = Collections.unmodifiableMap(stations);
        this.menuItems = Collections.unmodifiableMap(
                new LinkedHashMap<>(menuItems != null ? menuItems : Map.of()));
    }

    public String getRestaurantId() {
        return restaurantId;
    }

    public String getName() {
        return name;
    }

    public String getTheme() {
        return theme;
    }

    public int getChefCount() {
        return chefCount;
    }

    public String getDefaultStrategy() {
        return defaultStrategy;
    }

    public Map<StationType, Integer> getStationCapacities() {
        return stationCapacities;
    }

    public int getStationCapacity(StationType stationType) {
        return stationCapacities.getOrDefault(stationType, 1);
    }

    public Map<String, MenuItem> getMenuItems() {
        return menuItems;
    }

    public MenuItem getMenuItem(String itemId) {
        return menuItems.get(itemId);
    }
}
