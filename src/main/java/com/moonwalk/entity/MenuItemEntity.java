package com.moonwalk.entity;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.util.Objects;

@Table("menu_items")
public class MenuItemEntity {

    @Column("item_id")
    private String itemId;

    @Column("name")
    private String name;

    @Column("station_type")
    private String stationType;

    @Column("base_prep_seconds")
    private int basePrepSeconds;

    @Column("complexity_factor")
    private double complexityFactor;

    public MenuItemEntity() {
    }

    public MenuItemEntity(
            String itemId,
            String name,
            String stationType,
            int basePrepSeconds,
            double complexityFactor
    ) {
        this.itemId = itemId;
        this.name = name;
        this.stationType = stationType;
        this.basePrepSeconds = basePrepSeconds;
        this.complexityFactor = complexityFactor;
    }

    public String getItemId() {
        return itemId;
    }

    public void setItemId(String itemId) {
        this.itemId = itemId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getStationType() {
        return stationType;
    }

    public void setStationType(String stationType) {
        this.stationType = stationType;
    }

    public int getBasePrepSeconds() {
        return basePrepSeconds;
    }

    public void setBasePrepSeconds(int basePrepSeconds) {
        this.basePrepSeconds = basePrepSeconds;
    }

    public double getComplexityFactor() {
        return complexityFactor;
    }

    public void setComplexityFactor(double complexityFactor) {
        this.complexityFactor = complexityFactor;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MenuItemEntity that)) return false;
        return Objects.equals(itemId, that.itemId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(itemId);
    }
}
