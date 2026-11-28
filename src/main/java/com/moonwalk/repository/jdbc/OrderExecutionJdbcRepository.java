package com.moonwalk.repository.jdbc;

import com.moonwalk.entity.OrderExecutionEntity;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface OrderExecutionJdbcRepository extends ListCrudRepository<OrderExecutionEntity, String> {

    List<OrderExecutionEntity> findByOrderIdOrderByEventTimestampAsc(String orderId);

    @Query("SELECT * FROM order_executions WHERE restaurant_id = :restaurantId ORDER BY event_timestamp DESC LIMIT :limit")
    List<OrderExecutionEntity> findRecentByRestaurantId(
            @Param("restaurantId") String restaurantId,
            @Param("limit") int limit
    );
}
