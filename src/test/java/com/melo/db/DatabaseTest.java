package com.melo.db;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Unit tests use a recording JDBC driver and never contact MySQL. */
class DatabaseTest {
    private static final String URL = "jdbc:melo-factory-test:database";
    private RecordingDriver driver;

    @BeforeEach
    void registerDriver() throws SQLException {
        driver = new RecordingDriver();
        DriverManager.registerDriver(driver);
    }

    @AfterEach
    void deregisterDriver() throws SQLException {
        DriverManager.deregisterDriver(driver);
    }

    @Test
    void concreteConfigurationOpensWithExplicitSettings() throws SQLException {
        Database database = new Database(URL, "custom_user", "");
        try (Connection connection = database.connect()) {
            assertFalse(connection.isClosed());
            assertEquals("custom_user", driver.properties.getProperty("user"));
            assertEquals("", driver.properties.getProperty("password"));
            assertEquals("UTC", driver.properties.getProperty("connectionTimeZone"));
        }
    }

    @Test
    void passesCredentialsWithoutTrimmingAndConfiguresUtc() throws SQLException {
        Map<String, String> env = environment();
        env.put("MELO_DB_PASSWORD", " spaces & symbols=kept ");
        try (Connection connection = Database.open(env)) {
            assertFalse(connection.isClosed());
            assertEquals(URL, driver.url);
            assertEquals("melo_app", driver.properties.getProperty("user"));
            assertEquals(" spaces & symbols=kept ", driver.properties.getProperty("password"));
            assertEquals("UTC", driver.properties.getProperty("connectionTimeZone"));
            assertEquals("true", driver.properties.getProperty("forceConnectionTimeZoneToSession"));
        }
    }

    @Test
    void rejectsMissingAndBlankUrlOrUsernameBeforeConnecting() {
        for (String key : new String[] {"MELO_DB_URL", "MELO_DB_USER"}) {
            Map<String, String> missing = environment();
            missing.remove(key);
            assertTrue(assertThrows(SQLException.class, () -> Database.open(missing))
                    .getMessage().contains(key));
            Map<String, String> blank = environment();
            blank.put(key, "   ");
            assertTrue(assertThrows(SQLException.class, () -> Database.open(blank))
                    .getMessage().contains(key));
        }
        assertNull(driver.url);
    }

    @Test
    void rejectsAnUnsetPasswordWithoutExposingOtherValues() {
        Map<String, String> env = environment();
        env.remove("MELO_DB_PASSWORD");
        SQLException failure = assertThrows(SQLException.class, () -> Database.open(env));
        assertTrue(failure.getMessage().contains("MELO_DB_PASSWORD"));
        assertFalse(failure.getMessage().contains(URL));
        assertFalse(failure.getMessage().contains("melo_app"));
        assertNull(driver.url);
    }

    @Test
    void acceptsAnExplicitlyEmptyLocalPassword() throws SQLException {
        Map<String, String> env = environment();
        env.put("MELO_DB_PASSWORD", "");
        try (Connection connection = Database.open(env)) {
            assertEquals("", driver.properties.getProperty("password"));
        }
    }

    @Test
    void opensIndependentCallerOwnedConnections() throws SQLException {
        try (Connection first = Database.open(environment());
                Connection second = Database.open(environment())) {
            assertNotSame(first, second);
            first.close();
            assertTrue(first.isClosed());
            assertFalse(second.isClosed());
        }
    }

    @Test
    void preservesJdbcFailureAndSqlState() {
        SQLException expected = new SQLException("Driver failure", "08001", 100);
        driver.failure = expected;
        SQLException actual = assertThrows(SQLException.class,
                () -> Database.open(environment()));
        assertSame(expected, actual);
        assertEquals("08001", actual.getSQLState());
        assertEquals(100, actual.getErrorCode());
    }

    private static Map<String, String> environment() {
        return new HashMap<>(Map.of("MELO_DB_URL", URL,
                "MELO_DB_USER", "melo_app", "MELO_DB_PASSWORD", "example"));
    }

    private static final class RecordingDriver implements Driver {
        String url;
        Properties properties;
        SQLException failure;

        @Override
        public boolean acceptsURL(String candidate) {
            return URL.equals(candidate);
        }

        @Override
        public Connection connect(String candidate, Properties supplied) throws SQLException {
            if (!acceptsURL(candidate)) return null;
            url = candidate;
            properties = new Properties();
            properties.putAll(supplied);
            if (failure != null) throw failure;
            AtomicBoolean closed = new AtomicBoolean();
            return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "close": closed.set(true); return null;
                            case "isClosed": return closed.get();
                            default: throw new SQLFeatureNotSupportedException(method.getName());
                        }
                    });
        }

        @Override public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
            return new DriverPropertyInfo[0];
        }
        @Override public int getMajorVersion() { return 1; }
        @Override public int getMinorVersion() { return 0; }
        @Override public boolean jdbcCompliant() { return false; }
        @Override public Logger getParentLogger() throws SQLFeatureNotSupportedException {
            throw new SQLFeatureNotSupportedException();
        }
    }
}
