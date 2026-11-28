package com.moonwalk.config;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class AppConfig {

    private final int serverPort;
    private final String dbMode;
    private final String dbUrl;
    private final String dbUsername;
    private final String dbPassword;
    private final int poolMaxSize;
    private final int poolMinIdle;
    private final long connectionTimeoutMs;
    private final long idleTimeoutMs;
    private final long maxLifetimeMs;
    private final long kitchenTickMs;

    private AppConfig(Properties props) {
        this.serverPort = Integer.parseInt(get(props, "SERVER_PORT", "server.port", "8080"));
        this.dbMode = get(props, "DB_MODE", "db.mode", "mysql").toLowerCase();
        this.dbUrl = get(props, "DB_URL", "db.url",
                "jdbc:mysql://localhost:3306/moonwalk_db?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
        this.dbUsername = get(props, "DB_USERNAME", "db.username", "root");
        this.dbPassword = get(props, "DB_PASSWORD", "db.password", "");
        this.poolMaxSize = Integer.parseInt(get(props, "DB_POOL_MAX", "db.pool.maxSize", "10"));
        this.poolMinIdle = Integer.parseInt(get(props, "DB_POOL_MIN_IDLE", "db.pool.minIdle", "2"));
        this.connectionTimeoutMs = Long.parseLong(get(props, "DB_CONN_TIMEOUT_MS", "db.pool.connectionTimeoutMs", "5000"));
        this.idleTimeoutMs = Long.parseLong(get(props, "DB_IDLE_TIMEOUT_MS", "db.pool.idleTimeoutMs", "300000"));
        this.maxLifetimeMs = Long.parseLong(get(props, "DB_MAX_LIFETIME_MS", "db.pool.maxLifetimeMs", "1800000"));
        this.kitchenTickMs = Long.parseLong(get(props, "KITCHEN_TICK_MS", "kitchen.tickMs", "1000"));
    }

    public static AppConfig load() {
        Properties props = new Properties();
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not read application.properties", e);
        }
        return new AppConfig(props);
    }

    private static String get(Properties props, String envKey, String propKey, String fallback) {
        String sysVal = System.getProperty(propKey);
        if (sysVal != null && !sysVal.isBlank()) {
            return sysVal.trim();
        }
        String envVal = System.getenv(envKey);
        if (envVal != null && !envVal.isBlank()) {
            return envVal.trim();
        }
        String propVal = props.getProperty(propKey);
        return (propVal != null && !propVal.isBlank()) ? propVal.trim() : fallback;
    }

    public int getServerPort() {
        return serverPort;
    }

    public boolean isMySqlMode() {
        return "mysql".equals(dbMode);
    }

    public String getDbUrl() {
        return dbUrl;
    }

    public String getDbUsername() {
        return dbUsername;
    }

    public String getDbPassword() {
        return dbPassword;
    }

    public int getPoolMaxSize() {
        return poolMaxSize;
    }

    public int getPoolMinIdle() {
        return poolMinIdle;
    }

    public long getConnectionTimeoutMs() {
        return connectionTimeoutMs;
    }

    public long getIdleTimeoutMs() {
        return idleTimeoutMs;
    }

    public long getMaxLifetimeMs() {
        return maxLifetimeMs;
    }

    public long getKitchenTickMs() {
        return kitchenTickMs;
    }
}
