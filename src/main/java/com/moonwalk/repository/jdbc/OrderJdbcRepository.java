package com.moonwalk.repository.jdbc;

import com.moonwalk.entity.OrderEntity;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface OrderJdbcRepository extends ListCrudRepository<OrderEntity, String> {

    List<OrderEntity> findByRestaurantIdOrderByCreatedAtDesc(String restaurantId);

    List<OrderEntity> findByRestaurantIdAndStatusIn(String restaurantId, Collection<String> statuses);

    @Query("SELECT * FROM orders WHERE restaurant_id = :restaurantId ORDER BY created_at DESC LIMIT :limit")
    List<OrderEntity> findRecentByRestaurantId(
            @Param("restaurantId") String restaurantId,
            @Param("limit") int limit
    );
}
