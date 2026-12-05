package com.melo.social;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import com.melo.db.Database;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Fixtures for tests that need MySQL. They run only when MELO_DB_URL names the melo_test
 * database (Deployment Document section 5) and are skipped otherwise, so they can never
 * touch the real melo database.
 *
 * <p>TODO(Member 8): if schema.sql adds NOT NULL columns without defaults (for example tier or
 * score on ranked_entries), add them to the inserts below.
 */
final class TestDb {

    private static final String[] TABLES_CHILD_FIRST =
            {"rank_events", "taste_matches", "ranked_entries", "follows", "items", "users"};
    private static final int ER_NO_SUCH_TABLE = 1146;
    private static final String FAKE_HASH =
            "$2a$10$abcdefghijklmnopqrstuuabcdefghijklmnopqrstuvwxyzABCDE";

    private TestDb() {
    }

    /** A connection source for melo_test, or skips the calling test when none is configured. */
    static ConnectionSource source() {
        String url = System.getenv("MELO_DB_URL");
        assumeTrue(url != null && url.matches("jdbc:mysql://[^/?#]+/melo_test(?:\\?.*)?"),
                "Set MELO_DB_URL to the melo_test database to run database tests.");
        String user = System.getenv("MELO_DB_USER");
        String password = System.getenv("MELO_DB_PASSWORD");
        return () -> Database.getConnection(url, user, password);
    }

    /** Empties every Melo table so each test starts clean. */
    static void reset(ConnectionSource source) throws SQLException {
        try (Connection conn = source.get(); Statement st = conn.createStatement()) {
            st.execute("SET FOREIGN_KEY_CHECKS = 0");
            try {
                for (String table : TABLES_CHILD_FIRST) {
                    try {
                        st.executeUpdate("DELETE FROM " + table);
                    } catch (SQLException e) {
                        if (e.getErrorCode() != ER_NO_SUCH_TABLE) {
                            throw e;
                        }
                    }
                }
            } finally {
                st.execute("SET FOREIGN_KEY_CHECKS = 1");
            }
        }
    }

    static long user(ConnectionSource source, String username, boolean isPublic)
            throws SQLException {
        return insert(source,
                "INSERT INTO users (username, password_hash, is_public, created_at)"
                        + " VALUES (?, ?, ?, UTC_TIMESTAMP())",
                username, FAKE_HASH, isPublic);
    }

    static long item(ConnectionSource source, String type, String title, String artist)
            throws SQLException {
        return insert(source,
                "INSERT INTO items (item_type, external_id, title, artist_name, release_year,"
                        + " album_art_url, last_refreshed_at) VALUES (?, ?, ?, ?, ?, ?, UTC_TIMESTAMP())",
                type, type + "-" + title, title, artist, 2000, "https://example.org/" + title + ".jpg");
    }

    /** Adds an entry at a 1-based position, as stored in the database. */
    static void rank(ConnectionSource source, long userId, long itemId, int position)
            throws SQLException {
        insert(source,
                "INSERT INTO ranked_entries (user_id, item_id, position, added_at)"
                        + " VALUES (?, ?, ?, UTC_TIMESTAMP())",
                userId, itemId, position);
    }

    static void follow(ConnectionSource source, long followerId, long followeeId)
            throws SQLException {
        insert(source, "INSERT INTO follows (follower_id, followee_id, created_at)"
                + " VALUES (?, ?, UTC_TIMESTAMP(3))", followerId, followeeId);
    }

    static int countFollows(ConnectionSource source, long followerId, long followeeId)
            throws SQLException {
        try (Connection conn = source.get();
                PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) FROM follows WHERE follower_id = ? AND followee_id = ?")) {
            ps.setLong(1, followerId);
            ps.setLong(2, followeeId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static long insert(ConnectionSource source, String sql, Object... values)
            throws SQLException {
        try (Connection conn = source.get();
                PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < values.length; i++) {
                ps.setObject(i + 1, values[i]);
            }
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : 0L;
            }
        }
    }
}
