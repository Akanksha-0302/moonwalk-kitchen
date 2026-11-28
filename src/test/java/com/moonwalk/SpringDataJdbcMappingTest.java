package com.moonwalk;

import com.moonwalk.entity.KitchenStationEntity;
import com.moonwalk.entity.MenuItemEntity;
import com.moonwalk.entity.OrderEntity;
import com.moonwalk.entity.OrderExecutionEntity;
import com.moonwalk.entity.RestaurantEntity;
import com.moonwalk.model.MenuItem;
import com.moonwalk.model.Order;
import com.moonwalk.model.OrderExecutionLog;
import com.moonwalk.model.OrderItem;
import com.moonwalk.model.OrderStatus;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.model.StationType;
import com.moonwalk.repository.SpringDataJdbcOrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.jdbc.core.mapping.JdbcMappingContext;
import org.springframework.data.relational.core.mapping.RelationalPersistentEntity;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SpringDataJdbcMappingTest {

    @Test
    void springDataJdbcMapsAllEntitiesAndCollections() {
        JdbcMappingContext mappingContext = new JdbcMappingContext();
        mappingContext.setInitialEntitySet(Set.of(
                RestaurantEntity.class,
                KitchenStationEntity.class,
                MenuItemEntity.class,
                OrderEntity.class,
                OrderExecutionEntity.class
        ));
        mappingContext.afterPropertiesSet();

        RelationalPersistentEntity<?> restaurant = mappingContext.getPersistentEntity(RestaurantEntity.class);
        RelationalPersistentEntity<?> order = mappingContext.getPersistentEntity(OrderEntity.class);
        RelationalPersistentEntity<?> exec = mappingContext.getPersistentEntity(OrderExecutionEntity.class);

        assertNotNull(restaurant);
        assertEquals("restaurants", restaurant.getTableName().getReference());
        assertEquals("restaurant_id", restaurant.getRequiredIdProperty().getColumnName().getReference());

        assertNotNull(order);
        assertEquals("orders", order.getTableName().getReference());
        assertEquals("order_id", order.getRequiredIdProperty().getColumnName().getReference());

        assertNotNull(exec);
        assertEquals("order_executions", exec.getTableName().getReference());
        assertEquals("execution_id", exec.getRequiredIdProperty().getColumnName().getReference());
    }

    @Test
    void repositoryConvertsOrdersRestaurantsAndExecutionLogsCleanly() {
        SpringDataJdbcOrderRepository repo = new SpringDataJdbcOrderRepository(null, null, null, null);
        Instant now = Instant.parse("2026-11-27T10:00:00Z");

        MenuItem burger = new MenuItem("lunar-burger", "Lunar Burger", StationType.GRILL, 25, 1.2);
        Order order = new Order(
                "ORD-12345678",
                "moonwalk",
                "Alex",
                List.of(new OrderItem(burger, 2)),
                OrderStatus.PREPARING,
                "PARALLEL_STATION_LOAD_BALANCED",
                51,
                5,
                now,
                now,
                null
        );

        OrderEntity entity = repo.toEntity(order);
        Order restored = repo.toDomain(entity);
        assertEquals(order.getOrderId(), restored.getOrderId());
        assertEquals(order.getCustomerName(), restored.getCustomerName());
        assertEquals(OrderStatus.PREPARING, restored.getStatus());
        assertEquals(2, restored.getItems().get(0).quantity());

        RestaurantEntity restEntity = new RestaurantEntity();
        restEntity.setRestaurantId("moonwalk");
        restEntity.setName("MoonWalk Restaurant");
        restEntity.setTheme("Space");
        restEntity.setChefCount(3);
        restEntity.setDefaultStrategy("PARALLEL_STATION_LOAD_BALANCED");
        restEntity.getStations().add(new KitchenStationEntity("GRILL", 2));
        restEntity.getMenuItems().add(new MenuItemEntity("lunar-burger", "Lunar Burger", "GRILL", 25, 1.2));

        RestaurantProfile profile = repo.toDomain(restEntity);
        assertEquals("MoonWalk Restaurant", profile.getName());
        assertEquals(2, profile.getStationCapacity(StationType.GRILL));
        assertEquals("Lunar Burger", profile.getMenuItem("lunar-burger").name());

        OrderExecutionLog logEntry = new OrderExecutionLog(
                "EXEC-1", order.getOrderId(), "moonwalk", now, 5, 51,
                OrderStatus.PREPARING, "PARALLEL_STATION_LOAD_BALANCED", 1, 2, "Started cooking"
        );
        OrderExecutionEntity execEntity = repo.toEntity(logEntry);
        assertEquals("EXEC-1", execEntity.getExecutionId());
        assertEquals(51, execEntity.getTimeEstimatedSeconds());
    }
}
