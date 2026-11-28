package com.moonwalk.entity;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

@Table("restaurants")
public class RestaurantEntity {

    @Id
    @Column("restaurant_id")
    private String restaurantId;

    @Column("name")
    private String name;

    @Column("theme")
    private String theme;

    @Column("chef_count")
    private int chefCount;

    @Column("default_strategy")
    private String defaultStrategy;

    @Column("created_at")
    private Instant createdAt;

    @MappedCollection(idColumn = "restaurant_id")
    private Set<KitchenStationEntity> stations = new LinkedHashSet<>();

    @MappedCollection(idColumn = "restaurant_id")
    private Set<MenuItemEntity> menuItems = new LinkedHashSet<>();

    public RestaurantEntity() {
    }

    public String getRestaurantId() {
        return restaurantId;
    }

    public void setRestaurantId(String restaurantId) {
        this.restaurantId = restaurantId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTheme() {
        return theme;
    }

    public void setTheme(String theme) {
        this.theme = theme;
    }

    public int getChefCount() {
        return chefCount;
    }

    public void setChefCount(int chefCount) {
        this.chefCount = chefCount;
    }

    public String getDefaultStrategy() {
        return defaultStrategy;
    }

    public void setDefaultStrategy(String defaultStrategy) {
        this.defaultStrategy = defaultStrategy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Set<KitchenStationEntity> getStations() {
        return stations;
    }

    public void setStations(Set<KitchenStationEntity> stations) {
        this.stations = stations;
    }

    public Set<MenuItemEntity> getMenuItems() {
        return menuItems;
    }

    public void setMenuItems(Set<MenuItemEntity> menuItems) {
        this.menuItems = menuItems;
    }
}
