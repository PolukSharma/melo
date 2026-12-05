package com.melo.auth;

import jakarta.servlet.*;
import java.sql.DriverManager;
import java.util.Properties;

/** Amelia may replace the connection factory with the shared connection pool. */
@jakarta.servlet.annotation.WebListener
public final class AccountsBootstrap implements ServletContextListener {
    public static final String SERVICE = AuthService.class.getName();
    @Override public void contextInitialized(ServletContextEvent event) {
        ServletContext context = event.getServletContext();
        if (context.getAttribute(SERVICE) != null) return; // Test/host application injection.
        context.getSessionCookieConfig().setHttpOnly(true);
        context.setSessionTrackingModes(java.util.Set.of(SessionTrackingMode.COOKIE));
        context.setAttribute(SERVICE, new AuthService(new UserDAO(AccountsBootstrap::openConnection)));
    }

    private static java.sql.Connection openConnection() throws java.sql.SQLException {
        String url = required("MELO_DB_URL");
        Properties props = new Properties();
        props.setProperty("user", required("MELO_DB_USER"));
        props.setProperty("password", required("MELO_DB_PASSWORD"));
        props.setProperty("connectionTimeZone", "UTC");
        props.setProperty("forceConnectionTimeZoneToSession", "true");
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new java.sql.SQLException("MySQL JDBC driver is missing", e);
        }
        return DriverManager.getConnection(url, props);
    }

    private static String required(String name) throws java.sql.SQLException {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) throw new java.sql.SQLException("Set " + name + " for the Tomcat process.");
        return value;
    }
}
