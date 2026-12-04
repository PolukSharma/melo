package com.melo.explore;

import com.melo.social.ConnectionSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Aggregation queries for Explore and the charts. Read-only.
 *
 * <p>Assumes ranked_entries has a DECIMAL(3,1) {@code score} column (design doc 3.1: "the score
 * is stored with the entry"). TODO(Member 8): add it, plus an index on (item_id, score).
 *
 * <p>Privacy is enforced in the queries, never in the browser. These are anonymous aggregates,
 * so they follow design doc 3.2 rather than the per-list rule in VisibilityPolicy:
 * <ul>
 *   <li>ALL: only users with {@code is_public = 1}.</li>
 *   <li>FRIENDS: only users the viewer follows (a follower may see a private list, which is
 *       the same outcome VisibilityPolicy gives).</li>
 * </ul>
 *
 * <p>Window: {@code ranked_entries.added_at >= now - 30 days} (UTC). Re-ranking must refresh
 * added_at (agree with Member 3).
 *
 * <p>"Position" means the 1-based place within the user's list for that item type, computed with
 * ROW_NUMBER(), so it is correct whether positions are numbered per type or across both types.
 */
public class ExploreDAO {

    public static final int WINDOW_DAYS = 30;
    public static final int MAX_ROWS = 50;

    private final ConnectionSource connections;

    public ExploreDAO() {
        // TODO(Member 8): switch to the shared com.melo.db.Database once it is merged.
        this(ConnectionSource.fromEnvironment());
    }

    public ExploreDAO(ConnectionSource connections) {
        this.connections = connections;
    }

    /** Join and bind value that restrict rows to what the viewer may see. */
    private record ScopeSql(String join, boolean usesViewer) {}

    private static ScopeSql scopeSql(Scope scope) {
        if (scope == Scope.FRIENDS) {
            return new ScopeSql(
                    "JOIN follows f ON f.followee_id = e.user_id AND f.follower_id = ? ", true);
        }
        return new ScopeSql("JOIN users u ON u.user_id = e.user_id AND u.is_public = 1 ", false);
    }

    private static Timestamp windowStart() {
        return Timestamp.from(Instant.now().minus(WINDOW_DAYS, ChronoUnit.DAYS));
    }

    // ------------------------------------------------------------------
    // Explore (always the public "All" community view)
    // ------------------------------------------------------------------

    /**
     * Most-ranked items in the last 30 days, at most 50.
     *
     * @param byAverage false = order by number of users, true = by average position
     */
    public List<ExploreItem> topItems(String itemType, boolean byAverage) throws SQLException {
        String order = byAverage
                ? "avg_position ASC, rank_count DESC, i.item_id ASC"
                : "rank_count DESC, avg_position ASC, i.item_id ASC";
        String sql =
                "WITH ranked AS ("
              + "  SELECT e.user_id, e.item_id, e.added_at, "
              + "         ROW_NUMBER() OVER (PARTITION BY e.user_id ORDER BY e.position) AS type_rank "
              + "  FROM ranked_entries e JOIN items ri ON ri.item_id = e.item_id "
              + "  WHERE ri.item_type = ?) "
              + "SELECT i.item_id, i.item_type, i.title, i.artist_name, i.release_year, "
              + "       i.album_art_url, COUNT(DISTINCT r.user_id) AS rank_count, "
              + "       AVG(r.type_rank) AS avg_position "
              + "FROM ranked r "
              + "JOIN users u ON u.user_id = r.user_id AND u.is_public = 1 "
              + "JOIN items i ON i.item_id = r.item_id "
              + "WHERE r.added_at >= ? "
              + "GROUP BY i.item_id, i.item_type, i.title, i.artist_name, i.release_year, "
              + "         i.album_art_url "
              + "ORDER BY " + order + " LIMIT " + MAX_ROWS;

        List<ExploreItem> out = new ArrayList<>();
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, itemType);
            ps.setTimestamp(2, windowStart());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new ExploreItem(
                            rs.getLong("item_id"), rs.getString("item_type"),
                            rs.getString("title"), rs.getString("artist_name"),
                            nullableInt(rs, "release_year"), rs.getString("album_art_url"),
                            rs.getInt("rank_count"),
                            ChartMath.round1(rs.getDouble("avg_position")),
                            null, null));
                }
            }
        }
        return out;
    }

    /** Stats for the item page (Task 6): average position and rank count, public users only. */
    public Optional<ExploreItem> itemStats(long itemId) throws SQLException {
        String sql =
                "WITH ranked AS ("
              + "  SELECT e.user_id, e.item_id, "
              + "         ROW_NUMBER() OVER (PARTITION BY e.user_id ORDER BY e.position) AS type_rank "
              + "  FROM ranked_entries e JOIN items ri ON ri.item_id = e.item_id "
              + "  WHERE ri.item_type = (SELECT item_type FROM items WHERE item_id = ?)) "
              + "SELECT i.item_id, i.item_type, i.title, i.artist_name, i.release_year, "
              + "       i.album_art_url, COUNT(DISTINCT r.user_id) AS rank_count, "
              + "       AVG(r.type_rank) AS avg_position "
              + "FROM items i "
              + "LEFT JOIN ranked r ON r.item_id = i.item_id "
              + "     AND EXISTS (SELECT 1 FROM users u "
              + "                 WHERE u.user_id = r.user_id AND u.is_public = 1) "
              + "WHERE i.item_id = ? "
              + "GROUP BY i.item_id, i.item_type, i.title, i.artist_name, i.release_year, "
              + "         i.album_art_url";
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, itemId);
            ps.setLong(2, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                int n = rs.getInt("rank_count");
                Double avg = n == 0 ? null : ChartMath.round1(rs.getDouble("avg_position"));
                return Optional.of(new ExploreItem(
                        rs.getLong("item_id"), rs.getString("item_type"),
                        rs.getString("title"), rs.getString("artist_name"),
                        nullableInt(rs, "release_year"), rs.getString("album_art_url"),
                        n, avg, null, null));
            }
        }
    }

    // ------------------------------------------------------------------
    // Rating distribution (bar chart)
    // ------------------------------------------------------------------

    /** Sparse {band -> count}, grouped by FLOOR(score). 10.0 lands in band 10. */
    public Map<Integer, Integer> distribution(long itemId, Scope scope, long viewerId)
            throws SQLException {
        ScopeSql s = scopeSql(scope);
        String sql =
                "SELECT FLOOR(e.score) AS band, COUNT(*) AS cnt "
              + "FROM ranked_entries e " + s.join()
              + "WHERE e.item_id = ? AND e.score IS NOT NULL "
              + "GROUP BY FLOOR(e.score)";
        Map<Integer, Integer> out = new HashMap<>();
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            if (s.usesViewer()) {
                ps.setLong(i++, viewerId);
            }
            ps.setLong(i, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.put(rs.getInt("band"), rs.getInt("cnt"));
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // Community Chart inputs
    // ------------------------------------------------------------------

    /** Per-item rating count and mean score for the last 30 days (unsorted, unscored). */
    public List<ExploreItem> chartInputs(String itemType, Scope scope, long viewerId)
            throws SQLException {
        ScopeSql s = scopeSql(scope);
        String sql =
                "SELECT i.item_id, i.item_type, i.title, i.artist_name, i.release_year, "
              + "       i.album_art_url, COUNT(*) AS n, AVG(e.score) AS avg_score "
              + "FROM ranked_entries e " + s.join()
              + "JOIN items i ON i.item_id = e.item_id "
              + "WHERE e.added_at >= ? AND e.score IS NOT NULL AND i.item_type = ? "
              + "GROUP BY i.item_id, i.item_type, i.title, i.artist_name, i.release_year, "
              + "         i.album_art_url";
        List<ExploreItem> out = new ArrayList<>();
        try (Connection c = connections.get();
             PreparedStatement ps = c.prepareStatement(sql)) {
            int i = 1;
            if (s.usesViewer()) {
                ps.setLong(i++, viewerId);
            }
            ps.setTimestamp(i++, windowStart());
            ps.setString(i, itemType);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new ExploreItem(
                            rs.getLong("item_id"), rs.getString("item_type"),
                            rs.getString("title"), rs.getString("artist_name"),
                            nullableInt(rs, "release_year"), rs.getString("album_art_url"),
                            rs.getInt("n"), null, rs.getDouble("avg_score"), null));
                }
            }
        }
        return out;
    }

    private static Integer nullableInt(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }
}
