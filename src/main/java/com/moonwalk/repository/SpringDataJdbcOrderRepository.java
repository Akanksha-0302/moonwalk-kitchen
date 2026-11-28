package com.moonwalk.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.moonwalk.entity.KitchenStationEntity;
import com.moonwalk.entity.MenuItemEntity;
import com.moonwalk.entity.OrderEntity;
import com.moonwalk.entity.OrderExecutionEntity;
import com.moonwalk.entity.RestaurantEntity;
import com.moonwalk.exception.DatabaseAccessException;
import com.moonwalk.model.MenuItem;
import com.moonwalk.model.Order;
import com.moonwalk.model.OrderExecutionLog;
import com.moonwalk.model.OrderItem;
import com.moonwalk.model.OrderStatus;
import com.moonwalk.model.RestaurantProfile;
import com.moonwalk.model.StationType;
import com.moonwalk.repository.jdbc.OrderExecutionJdbcRepository;
import com.moonwalk.repository.jdbc.OrderJdbcRepository;
import com.moonwalk.repository.jdbc.RestaurantJdbcRepository;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Spring Data JDBC implementation of {@link OrderRepository} backed by MySQL.
 */
@Repository
public class SpringDataJdbcOrderRepository implements OrderRepository {

    private final RestaurantJdbcRepository restaurantRepo;
    private final OrderJdbcRepository orderRepo;
    private final OrderExecutionJdbcRepository executionRepo;
    private final JdbcAggregateTemplate jdbcAggregateTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SpringDataJdbcOrderRepository(
            RestaurantJdbcRepository restaurantRepo,
            OrderJdbcRepository orderRepo,
            OrderExecutionJdbcRepository executionRepo,
            JdbcAggregateTemplate jdbcAggregateTemplate
    ) {
        this.restaurantRepo = restaurantRepo;
        this.orderRepo = orderRepo;
        this.executionRepo = executionRepo;
        this.jdbcAggregateTemplate = jdbcAggregateTemplate;
    }

    @Override
    @Transactional
    public void saveRestaurant(RestaurantProfile profile) {
        try {
            Optional<RestaurantEntity> existing = restaurantRepo.findById(profile.getRestaurantId());
            RestaurantEntity entity = existing.orElseGet(RestaurantEntity::new);
            entity.setRestaurantId(profile.getRestaurantId());
            if (entity.getCreatedAt() == null) {
                entity.setCreatedAt(Instant.now());
            }
            entity.setName(profile.getName());
            entity.setTheme(profile.getTheme());
            entity.setChefCount(profile.getChefCount());
            entity.setDefaultStrategy(profile.getDefaultStrategy());

            Set<KitchenStationEntity> stations = new LinkedHashSet<>();
            for (Map.Entry<StationType, Integer> entry : profile.getStationCapacities().entrySet()) {
                stations.add(new KitchenStationEntity(entry.getKey().name(), entry.getValue()));
            }
            entity.setStations(stations);

            Set<MenuItemEntity> menu = new LinkedHashSet<>();
            for (MenuItem item : profile.getMenuItems().values()) {
                menu.add(new MenuItemEntity(
                        item.itemId(),
                        item.name(),
                        item.stationType().name(),
                        item.basePrepSeconds(),
                        item.complexityFactor()
                ));
            }
            entity.setMenuItems(menu);

            // Spring Data JDBC needs explicit insert vs update when the string @Id is pre-assigned.
            if (existing.isPresent()) {
                jdbcAggregateTemplate.update(entity);
            } else {
                jdbcAggregateTemplate.insert(entity);
            }
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to save restaurant: " + profile.getRestaurantId(), e);
        }
    }

    @Override
    public Optional<RestaurantProfile> findRestaurantById(String restaurantId) {
        try {
            return restaurantRepo.findById(restaurantId).map(this::toDomain);
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to load restaurant: " + restaurantId, e);
        }
    }

    @Override
    public List<RestaurantProfile> findAllRestaurants() {
        try {
            List<RestaurantProfile> list = new ArrayList<>();
            for (RestaurantEntity entity : restaurantRepo.findAllByOrderByNameAsc()) {
                list.add(toDomain(entity));
            }
            return list;
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to list restaurants", e);
        }
    }

    @Override
    @Transactional
    public void saveOrder(Order order) {
        try {
            jdbcAggregateTemplate.insert(toEntity(order));
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to save order: " + order.getOrderId(), e);
        }
    }

    @Override
    @Transactional
    public void updateOrder(Order order) {
        try {
            jdbcAggregateTemplate.update(toEntity(order));
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to update order: " + order.getOrderId(), e);
        }
    }

    @Override
    public Optional<Order> findOrderById(String orderId) {
        try {
            return orderRepo.findById(orderId).map(this::toDomain);
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to find order: " + orderId, e);
        }
    }

    @Override
    public List<Order> findOrdersByRestaurant(String restaurantId) {
        try {
            List<Order> result = new ArrayList<>();
            for (OrderEntity entity : orderRepo.findByRestaurantIdOrderByCreatedAtDesc(restaurantId)) {
                result.add(toDomain(entity));
            }
            return result;
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to list orders for restaurant: " + restaurantId, e);
        }
    }

    @Override
    public List<Order> findActiveOrdersByRestaurant(String restaurantId) {
        try {
            List<Order> result = new ArrayList<>();
            for (OrderEntity entity : orderRepo.findByRestaurantIdAndStatusIn(
                    restaurantId, List.of(OrderStatus.QUEUED.name(), OrderStatus.PREPARING.name()))) {
                result.add(toDomain(entity));
            }
            return result;
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to list active orders for restaurant: " + restaurantId, e);
        }
    }

    @Override
    public List<Order> findRecentOrdersByRestaurant(String restaurantId, int limit) {
        try {
            List<Order> result = new ArrayList<>();
            for (OrderEntity entity : orderRepo.findRecentByRestaurantId(restaurantId, limit)) {
                result.add(toDomain(entity));
            }
            return result;
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to list recent orders for restaurant: " + restaurantId, e);
        }
    }

    @Override
    @Transactional
    public void appendExecutionLog(OrderExecutionLog logEntry) {
        try {
            jdbcAggregateTemplate.insert(toEntity(logEntry));
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to save execution log for order: " + logEntry.orderId(), e);
        }
    }

    @Override
    public List<OrderExecutionLog> findExecutionLogsByOrder(String orderId) {
        try {
            return toExecutionLogs(executionRepo.findByOrderIdOrderByEventTimestampAsc(orderId));
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to query execution logs for order: " + orderId, e);
        }
    }

    @Override
    public List<OrderExecutionLog> findRecentExecutionLogs(String restaurantId, int limit) {
        try {
            return toExecutionLogs(executionRepo.findRecentByRestaurantId(restaurantId, limit));
        } catch (Exception e) {
            throw new DatabaseAccessException("Failed to query recent execution logs", e);
        }
    }

    public RestaurantProfile toDomain(RestaurantEntity entity) {
        Map<StationType, Integer> stations = new EnumMap<>(StationType.class);
        for (KitchenStationEntity s : entity.getStations()) {
            stations.put(StationType.valueOf(s.getStationType()), s.getCapacity());
        }
        Map<String, MenuItem> menu = new LinkedHashMap<>();
        for (MenuItemEntity m : entity.getMenuItems()) {
            MenuItem item = new MenuItem(
                    m.getItemId(),
                    m.getName(),
                    StationType.valueOf(m.getStationType()),
                    m.getBasePrepSeconds(),
                    m.getComplexityFactor()
            );
            menu.put(item.itemId(), item);
        }
        return new RestaurantProfile(
                entity.getRestaurantId(),
                entity.getName(),
                entity.getTheme(),
                entity.getChefCount(),
                entity.getDefaultStrategy(),
                stations,
                menu
        );
    }

    public OrderEntity toEntity(Order order) {
        OrderEntity entity = new OrderEntity();
        entity.setOrderId(order.getOrderId());
        entity.setRestaurantId(order.getRestaurantId());
        entity.setCustomerName(order.getCustomerName());
        entity.setItemsJson(serializeItems(order.getItems()));
        entity.setStatus(order.getStatus().name());
        entity.setAlgorithmChosen(order.getAlgorithmChosen());
        entity.setEstimatedSeconds(order.getEstimatedSeconds());
        entity.setElapsedSeconds(order.getElapsedSeconds());
        entity.setCreatedAt(order.getCreatedAt());
        entity.setStartedAt(order.getStartedAt());
        entity.setCompletedAt(order.getCompletedAt());
        return entity;
    }

    public Order toDomain(OrderEntity entity) {
        return new Order(
                entity.getOrderId(),
                entity.getRestaurantId(),
                entity.getCustomerName(),
                deserializeItems(entity.getItemsJson()),
                OrderStatus.valueOf(entity.getStatus()),
                entity.getAlgorithmChosen(),
                entity.getEstimatedSeconds(),
                entity.getElapsedSeconds(),
                entity.getCreatedAt(),
                entity.getStartedAt(),
                entity.getCompletedAt()
        );
    }

    public OrderExecutionEntity toEntity(OrderExecutionLog logEntry) {
        OrderExecutionEntity entity = new OrderExecutionEntity();
        entity.setExecutionId(logEntry.executionId());
        entity.setOrderId(logEntry.orderId());
        entity.setRestaurantId(logEntry.restaurantId());
        entity.setEventTimestamp(logEntry.timestamp());
        entity.setTimeElapsedSeconds(logEntry.timeElapsedSeconds());
        entity.setTimeEstimatedSeconds(logEntry.timeEstimatedSeconds());
        entity.setOrderStatus(logEntry.orderStatus().name());
        entity.setAlgorithmChosen(logEntry.algorithmChosen());
        entity.setActiveBacklogCount(logEntry.activeBacklogCount());
        entity.setAvailableChefs(logEntry.availableChefs());
        entity.setNotes(logEntry.notes());
        return entity;
    }

    private List<OrderExecutionLog> toExecutionLogs(List<OrderExecutionEntity> entities) {
        List<OrderExecutionLog> logs = new ArrayList<>();
        for (OrderExecutionEntity e : entities) {
            logs.add(new OrderExecutionLog(
                    e.getExecutionId(),
                    e.getOrderId(),
                    e.getRestaurantId(),
                    e.getEventTimestamp(),
                    e.getTimeElapsedSeconds(),
                    e.getTimeEstimatedSeconds(),
                    OrderStatus.valueOf(e.getOrderStatus()),
                    e.getAlgorithmChosen(),
                    e.getActiveBacklogCount(),
                    e.getAvailableChefs(),
                    e.getNotes()
            ));
        }
        return logs;
    }

    private String serializeItems(List<OrderItem> items) {
        try {
            List<StoredOrderItem> list = new ArrayList<>();
            for (OrderItem item : items) {
                list.add(new StoredOrderItem(
                        item.menuItem().itemId(),
                        item.menuItem().name(),
                        item.menuItem().stationType().name(),
                        item.menuItem().basePrepSeconds(),
                        item.menuItem().complexityFactor(),
                        item.quantity()
                ));
            }
            return objectMapper.writeValueAsString(list);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize order items", e);
        }
    }

    private List<OrderItem> deserializeItems(String json) {
        try {
            List<StoredOrderItem> stored = objectMapper.readValue(json, new TypeReference<>() {});
            List<OrderItem> items = new ArrayList<>();
            for (StoredOrderItem s : stored) {
                MenuItem menuItem = new MenuItem(
                        s.itemId(), s.name(), StationType.valueOf(s.stationType()),
                        s.basePrepSeconds(), s.complexityFactor());
                items.add(new OrderItem(menuItem, s.quantity()));
            }
            return items;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to parse order items JSON", e);
        }
    }

    private record StoredOrderItem(
            String itemId,
            String name,
            String stationType,
            int basePrepSeconds,
            double complexityFactor,
            int quantity
    ) {}
}
