package com.melo.social;

import com.melo.db.Database;
import java.sql.Connection;
import java.sql.SQLException;

/**
 * Where the profile and social services get database connections. Tests pass one that points
 * at {@code melo_test}.
 */
@FunctionalInterface
public interface ConnectionSource {

    Connection get() throws SQLException;

    /**
     * Adapts the shared environment-configured factory for social, search,
     * metadata refresh and Explore. Each caller owns and closes its connection.
     */
    static ConnectionSource fromEnvironment() {
        return Database::getConnection;
    }
}
