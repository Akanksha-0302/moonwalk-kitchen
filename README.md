# MoonWalk Kitchen Order Countdown Server (Java + MySQL)

A long-running, multi-restaurant kitchen order countdown server built with **Java 21**, **Spring Data JDBC**, **MySQL**, **HikariCP**, and **JUnit 5**.

## Project Structure

```text
Moonwalk/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/moonwalk/
    │   │   ├── Main.java                       # Entry point, wiring & graceful shutdown hook
    │   │   ├── api/
    │   │   │   ├── ApiRouter.java              # REST routing & JSON handling
    │   │   │   └── MoonWalkHttpServer.java     # Embedded HTTP server
    │   │   ├── config/
    │   │   │   ├── AppConfig.java              # Properties & environment configuration
    │   │   │   ├── DatabaseManager.java        # HikariCP pool + Spring Data JDBC context
    │   │   │   └── SpringDataJdbcConfig.java   # Spring Data JDBC & transaction setup
    │   │   ├── entity/
    │   │   │   ├── RestaurantEntity.java       # Spring Data JDBC @Table entities
    │   │   │   ├── KitchenStationEntity.java
    │   │   │   ├── MenuItemEntity.java
    │   │   │   ├── OrderEntity.java
    │   │   │   └── OrderExecutionEntity.java
    │   │   ├── exception/
    │   │   │   ├── MoonWalkException.java
    │   │   │   ├── OrderValidationException.java
    │   │   │   ├── ResourceNotFoundException.java
    │   │   │   ├── ConflictException.java
    │   │   │   └── DatabaseAccessException.java
    │   │   ├── model/
    │   │   │   ├── OrderStatus.java
    │   │   │   ├── StationType.java
    │   │   │   ├── MenuItem.java
    │   │   │   ├── OrderItem.java
    │   │   │   ├── RestaurantProfile.java
    │   │   │   ├── Order.java
    │   │   │   ├── OrderExecutionLog.java
    │   │   │   └── CountdownSnapshot.java
    │   │   ├── repository/
    │   │   │   ├── OrderRepository.java
    │   │   │   ├── SpringDataJdbcOrderRepository.java # Spring Data JDBC + MySQL adapter
    │   │   │   ├── InMemoryOrderRepository.java
    │   │   │   └── jdbc/                       # ListCrudRepository interfaces
    │   │   ├── service/
    │   │   │   ├── KitchenEngine.java          # Long-running kitchen tick loop & state transitions
    │   │   │   └── OrderService.java           # Restaurant onboarding, validation, countdowns
    │   │   └── strategy/
    │   │       ├── KitchenSnapshot.java
    │   │       ├── PrepTimeStrategy.java
    │   │       ├── FifoStrategy.java
    │   │       ├── ShortestJobFirstStrategy.java
    │   │       ├── ParallelStationStrategy.java
    │   │       └── StrategyRegistry.java
    │   └── resources/
    │       ├── application.properties
    │       ├── logback.xml
    │       ├── db/schema.sql
    │       └── web/index.html
    └── test/java/com/moonwalk/
        ├── KitchenEngineRegressionTest.java
        ├── SpringDataJdbcMappingTest.java
        ├── StrategyComparisonTest.java
        ├── OrderServiceAndKitchenEngineTest.java
        └── MoonWalkHttpServerTest.java
```

## Quick Start

### 1. Run with MySQL (Default)
1. Ensure MySQL 8+ is running on `localhost:3306`.
2. Provide credentials through environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) or system properties (`-Ddb.password=...`). Passwords are never stored in `application.properties`.
3. Build and run:
   ```bash
   mvn test
   mvn exec:java -Dexec.mainClass="com.moonwalk.Main"
   ```
   *(Or run `com.moonwalk.Main` directly from IntelliJ IDEA.)*
4. Open `http://localhost:8080` in your browser to see the live countdown dashboard.

### 2. Run Without MySQL (In-Memory Demo Mode)
Set `db.mode=memory` in `application.properties` (or `DB_MODE=memory`), then start `Main`.

## REST API Endpoints

- `GET /api/health` — Server health status
- `GET /api/strategies` — List available estimation strategies
- `GET /api/restaurants` — List onboarded restaurants (`moonwalk`, `starlight-diner`, etc.)
- `POST /api/restaurants` — Onboard a new restaurant. Ids and menu item ids must match `[a-z0-9][a-z0-9-]{0,63}`; an existing id returns `409 Conflict`
- `GET /api/restaurants/{id}/orders?limit=N` — Live countdowns for the newest orders (default 100, max 500)
- `POST /api/restaurants/{id}/orders` — Place a new order
- `GET /api/orders/{orderId}` — Single order countdown snapshot
- `POST /api/orders/{orderId}/complete` — Mark a `READY` order as `COMPLETED` (any other status returns `400`)
- `POST /api/orders/{orderId}/cancel` — Cancel an active order
- `GET /api/orders/{orderId}/executions` — Audit log of order executions
- `GET /api/restaurants/{id}/executions` — Recent execution logs for a restaurant

## Behaviour notes

- An order's countdown runs from the moment it is placed and already includes any queue wait. Estimates are fixed at placement and are not recalculated when other orders are cancelled or finish early.
- With the `SHORTEST_JOB_FIRST` default strategy, queued orders start by real cooking effort (sum of item prep times), ties by arrival. Very large orders can wait behind a steady stream of small ones.
- Execution-log writes are best effort: a failed audit insert is logged at ERROR but does not undo the order state change.
