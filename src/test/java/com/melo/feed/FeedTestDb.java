package com.melo.feed;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.melo.social.ConnectionSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Fixtures for the feed tests that need MySQL. They run only when MELO_DB_URL names the melo_test
 * database and are skipped otherwise, so they can never touch the real melo database.
 *
 * <p>TODO(Member 8): the rank_events and taste_matches columns follow
 * docs/feed-schema-proposal.sql, and ranked_entries is assumed to have {@code tier} and
 * {@code score} columns. Adjust the inserts below if schema.sql differs.
 */
final class FeedTestDb {

    private static final String[] TABLES_CHILD_FIRST =
            {"rank_events", "taste_matches", "ranked_entries", "follows", "items", "users"};
    private static final int ER_NO_SUCH_TABLE = 1146;
    private static final String FAKE_HASH =
            "$2a$10$abcdefghijklmnopqrstuuabcdefghijklmnopqrstuvwxyzABCDE";

    private FeedTestDb() {
    }

    /** A connection source for melo_test, or skips the calling test when none is configured. */
    static ConnectionSource source() {
        String url = System.getenv("MELO_DB_URL");
        assumeTrue(url != null && url.contains("/melo_test"),
                "Set MELO_DB_URL to the melo_test database to run database tests.");
        String user = System.getenv("MELO_DB_USER");
        String password = System.getenv("MELO_DB_PASSWORD");
        return () -> DriverManager.getConnection(url, user, password);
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

    /** Adds a ranked entry at a 1-based position in the given tier (LIKED, OKAY, or DISLIKED). */
    static void rank(ConnectionSource source, long userId, long itemId, int position, String tier)
            throws SQLException {
        double score = "LIKED".equals(tier) ? 8.0 : "OKAY".equals(tier) ? 5.0 : 2.0;
        insert(source,
                "INSERT INTO ranked_entries (user_id, item_id, position, tier, score, added_at)"
                        + " VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP())",
                userId, itemId, position, tier, score);
    }

    static void follow(ConnectionSource source, long followerId, long followeeId)
            throws SQLException {
        insert(source, "INSERT INTO follows (follower_id, followee_id, created_at)"
                + " VALUES (?, ?, UTC_TIMESTAMP(3))", followerId, followeeId);
    }

    static void unfollow(ConnectionSource source, long followerId, long followeeId)
            throws SQLException {
        try (Connection conn = source.get();
                PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM follows WHERE follower_id = ? AND followee_id = ?")) {
            ps.setLong(1, followerId);
            ps.setLong(2, followeeId);
            ps.executeUpdate();
        }
    }

    /** Stores one direction of a taste match directly, to test the For You feed on its own. */
    static void match(ConnectionSource source, long userId, long matchedUserId)
            throws SQLException {
        insert(source,
                "INSERT INTO taste_matches (user_id, matched_user_id, shared_liked_count,"
                        + " computed_at) VALUES (?, ?, 3, UTC_TIMESTAMP(3))",
                userId, matchedUserId);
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
