package com.melo.social;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Where the profile and social services get database connections. Tests pass one that points
 * at {@code melo_test}.
 */
@FunctionalInterface
public interface ConnectionSource {

    Connection get() throws SQLException;

    /**
     * Connections from the MELO_DB_URL, MELO_DB_USER, and MELO_DB_PASSWORD environment variables
     * described in the Deployment Document.
     *
     * <p>TODO(Member 8): replace with the shared com.melo.db.Database.getConnection() (pooled)
     * once it is merged.
     */
    static ConnectionSource fromEnvironment() {
        try {
            // Tomcat's DriverManager does not discover drivers inside WEB-INF/lib on its own.
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("MySQL Connector/J is missing from the WAR.", e);
        }
        return () -> {
            String url = System.getenv("MELO_DB_URL");
            if (url == null || url.isBlank()) {
                throw new SQLException("MELO_DB_URL is not set.");
            }
            return DriverManager.getConnection(url, System.getenv("MELO_DB_USER"),
                    System.getenv("MELO_DB_PASSWORD"));
        };
    }
}
