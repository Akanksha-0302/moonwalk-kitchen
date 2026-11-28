-- MoonWalk Multi-Restaurant Kitchen Database Schema (MySQL 8+)

CREATE TABLE IF NOT EXISTS restaurants (
    restaurant_id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    theme VARCHAR(120) NOT NULL,
    chef_count INT NOT NULL,
    default_strategy VARCHAR(64) NOT NULL,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
);

CREATE TABLE IF NOT EXISTS kitchen_stations (
    restaurant_id VARCHAR(64) NOT NULL,
    station_type VARCHAR(40) NOT NULL,
    capacity INT NOT NULL,
    PRIMARY KEY (restaurant_id, station_type),
    CONSTRAINT fk_station_restaurant
        FOREIGN KEY (restaurant_id) REFERENCES restaurants (restaurant_id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS menu_items (
    restaurant_id VARCHAR(64) NOT NULL,
    item_id VARCHAR(64) NOT NULL,
    name VARCHAR(120) NOT NULL,
    station_type VARCHAR(40) NOT NULL,
    base_prep_seconds INT NOT NULL,
    complexity_factor DOUBLE NOT NULL DEFAULT 1.0,
    PRIMARY KEY (restaurant_id, item_id),
    CONSTRAINT fk_menu_restaurant
        FOREIGN KEY (restaurant_id) REFERENCES restaurants (restaurant_id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS orders (
    order_id VARCHAR(64) PRIMARY KEY,
    restaurant_id VARCHAR(64) NOT NULL,
    customer_name VARCHAR(120) NOT NULL,
    items_json TEXT NOT NULL,
    status VARCHAR(32) NOT NULL,
    algorithm_chosen VARCHAR(64) NOT NULL,
    estimated_seconds INT NOT NULL,
    elapsed_seconds INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(3) NOT NULL,
    started_at TIMESTAMP(3) NULL,
    completed_at TIMESTAMP(3) NULL,
    INDEX idx_orders_restaurant_created (restaurant_id, created_at DESC),
    CONSTRAINT fk_orders_restaurant
        FOREIGN KEY (restaurant_id) REFERENCES restaurants (restaurant_id)
        ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS order_executions (
    execution_id VARCHAR(64) PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    restaurant_id VARCHAR(64) NOT NULL,
    event_timestamp TIMESTAMP(3) NOT NULL,
    time_elapsed_seconds INT NOT NULL,
    time_estimated_seconds INT NOT NULL,
    order_status VARCHAR(32) NOT NULL,
    algorithm_chosen VARCHAR(64) NOT NULL,
    active_backlog_count INT NOT NULL,
    available_chefs INT NOT NULL,
    notes VARCHAR(500) NULL,
    INDEX idx_exec_order (order_id, event_timestamp ASC),
    INDEX idx_exec_restaurant (restaurant_id, event_timestamp DESC),
    CONSTRAINT fk_exec_order
        FOREIGN KEY (order_id) REFERENCES orders (order_id)
        ON DELETE CASCADE
);
