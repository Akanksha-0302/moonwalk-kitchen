package com.moonwalk.repository.jdbc;

import com.moonwalk.entity.RestaurantEntity;
import org.springframework.data.repository.ListCrudRepository;

import java.util.List;

public interface RestaurantJdbcRepository extends ListCrudRepository<RestaurantEntity, String> {

    List<RestaurantEntity> findAllByOrderByNameAsc();
}
