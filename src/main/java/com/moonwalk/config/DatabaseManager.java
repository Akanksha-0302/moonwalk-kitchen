package com.moonwalk.config;

import com.moonwalk.exception.DatabaseAccessException;
import com.moonwalk.repository.OrderRepository;
import com.moonwalk.repository.SpringDataJdbcOrderRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;

/**
 * Configures the HikariCP MySQL pool, initializes schema.sql, and boots Spring Data JDBC.
 */
public class DatabaseManager implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(DatabaseManager.class);

    private final HikariDataSource dataSource;
    private final AnnotationConfigApplicationContext springContext;
    private final OrderRepository orderRepository;

    public DatabaseManager(AppConfig config) {
        HikariConfig hikari = new HikariConfig();
        hikari.setPoolName("MoonWalk-MySQL-Pool");
        hikari.setJdbcUrl(config.getDbUrl());
        hikari.setUsername(config.getDbUsername());
        hikari.setPassword(config.getDbPassword());
        hikari.setMaximumPoolSize(config.getPoolMaxSize());
        hikari.setMinimumIdle(config.getPoolMinIdle());
        hikari.setConnectionTimeout(config.getConnectionTimeoutMs());
        hikari.setIdleTimeout(config.getIdleTimeoutMs());
        hikari.setMaxLifetime(config.getMaxLifetimeMs());
        hikari.setLeakDetectionThreshold(15_000);

        this.dataSource = new HikariDataSource(hikari);
        try {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                    new ClassPathResource("db/schema.sql"));
            populator.execute(this.dataSource);

            this.springContext = new AnnotationConfigApplicationContext();
            this.springContext.registerBean("dataSource", DataSource.class, () -> this.dataSource);
            this.springContext.register(SpringDataJdbcConfig.class, SpringDataJdbcOrderRepository.class);
            this.springContext.refresh();

            this.orderRepository = this.springContext.getBean(OrderRepository.class);
            log.info("Spring Data JDBC repositories initialized.");
        } catch (Exception e) {
            close();
            throw new DatabaseAccessException("Failed to initialize Spring Data JDBC", e);
        }
    }

    public OrderRepository getOrderRepository() {
        return orderRepository;
    }

    @Override
    public void close() {
        if (springContext != null && springContext.isActive()) {
            log.info("Closing Spring Data JDBC context...");
            springContext.close();
        }
        if (dataSource != null && !dataSource.isClosed()) {
            log.info("Closing MySQL connection pool.");
            dataSource.close();
        }
    }
}
