package com.example.banking;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;

public final class DbConfig {
    private DbConfig() {}

    public static DataSource createDataSource() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(env("DB_URL", "jdbc:postgresql://localhost:5432/banking_db"));
        config.setUsername(env("DB_USER", "postgres"));
        config.setPassword(env("DB_PASSWORD", "postgres"));
        config.setMaximumPoolSize(Integer.parseInt(env("DB_POOL_SIZE", "20")));
        config.setPoolName("banking-db-pool");
        return new HikariDataSource(config);
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
