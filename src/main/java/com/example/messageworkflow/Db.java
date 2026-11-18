package com.example.messageworkflow;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Database connection settings, read from environment variables with local defaults:
 *   DB_URL      (default jdbc:postgresql://localhost:5432/message_workflow)
 *   DB_USER     (default postgres)
 *   DB_PASSWORD (default postgres)
 */
final class Db {

    static {
        // Register the driver explicitly. Automatic discovery depends on the calling
        // thread's class loader, which fails on web-server threads under mvn exec:java.
        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException e) {
            throw new ExceptionInInitializerError("PostgreSQL JDBC driver is not on the classpath");
        }
    }

    private Db() {
    }

    static Connection connect() throws SQLException {
        return connect("");
    }

    static Connection connect(String urlParams) throws SQLException {
        String url = env("DB_URL", "jdbc:postgresql://localhost:5432/message_workflow");
        if (!urlParams.isEmpty()) {
            url += (url.contains("?") ? "&" : "?") + urlParams;
        }
        return DriverManager.getConnection(url, env("DB_USER", "postgres"), env("DB_PASSWORD", "postgres"));
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
