package com.moonwalk.entity;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.util.Objects;

@Table("kitchen_stations")
public class KitchenStationEntity {

    @Column("station_type")
    private String stationType;

    @Column("capacity")
    private int capacity;

    public KitchenStationEntity() {
    }

    public KitchenStationEntity(String stationType, int capacity) {
        this.stationType = stationType;
        this.capacity = capacity;
    }

    public String getStationType() {
        return stationType;
    }

    public void setStationType(String stationType) {
        this.stationType = stationType;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof KitchenStationEntity that)) return false;
        return Objects.equals(stationType, that.stationType);
    }

    @Override
    public int hashCode() {
        return Objects.hash(stationType);
    }
}
