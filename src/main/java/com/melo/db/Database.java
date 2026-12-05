package com.melo.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import java.util.Properties;

/**
 * Shared JDBC connection factory for Melo.
 *
 * <p>The Tomcat process must have MELO_DB_URL, MELO_DB_USER and MELO_DB_PASSWORD
 * in its environment. Each call opens a new connection; the caller closes it,
 * normally with try-with-resources. No Connection is shared between requests.
 */
public class Database {

    private final String url;
    private final String user;
    private final String password;
    private final boolean explicit;

    /** Uses the existing Tomcat environment on every connection. */
    public Database() {
        url = user = password = null;
        explicit = false;
    }

    /** Explicit settings, primarily for isolated database tests. */
    public Database(String url, String user, String password) {
        this.url = url;
        this.user = user;
        this.password = password;
        explicit = true;
    }

    public Connection connect() throws SQLException {
        return explicit ? getConnection(url, user, password) : getConnection();
    }

    public static Connection getConnection() throws SQLException {
        return open(System.getenv());
    }

    // Package-private to test configuration and JDBC behavior without changing
    // process-wide environment variables. Application callers use getConnection().
    static Connection open(Map<String, String> environment) throws SQLException {
        return getConnection(
                required(environment, "MELO_DB_URL", false),
                required(environment, "MELO_DB_USER", false),
                required(environment, "MELO_DB_PASSWORD", true));
    }

    /** Opens a connection using explicit settings instead of the environment. */
    public static Connection getConnection(String url, String user, String password)
            throws SQLException {
        if (url == null || url.isBlank()) throw new SQLException("A JDBC URL is required.");
        if (user == null || user.isBlank()) throw new SQLException("A database username is required.");
        if (password == null) throw new SQLException("A database password is required (it may be empty).");

        Properties properties = new Properties();
        properties.setProperty("user", user);
        properties.setProperty("password", password);
        properties.setProperty("connectionTimeZone", "UTC");
        properties.setProperty("forceConnectionTimeZoneToSession", "true");

        try {
            // Explicit loading also works when Connector/J lives in the WAR.
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("MySQL Connector/J is missing from the application classpath.", e);
        }
        return DriverManager.getConnection(url, properties);
    }

    private static String required(Map<String, String> environment, String name,
            boolean allowEmpty) throws SQLException {
        String value = environment.get(name);
        if (value == null || (!allowEmpty && value.isBlank())) {
            throw new SQLException("Set " + name + " in the Tomcat process environment.");
        }
        // Preserve credentials exactly, including spaces and special characters.
        return value;
    }
}
