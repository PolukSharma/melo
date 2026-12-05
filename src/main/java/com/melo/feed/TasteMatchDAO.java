package com.melo.feed;

import com.melo.ranking.RankingTier;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * SQL for {@code taste_matches}. The caller owns the connection and the transaction.
 *
 * <p>A match is stored once for each direction, so the For You feed can look up "who matches me"
 * with a single indexed column.
 *
 * <p>TODO(Member 8): this assumes {@code ranked_entries.tier} holds the tier name (LIKED, OKAY,
 * DISLIKED) and an index on {@code ranked_entries (item_id, tier, user_id)}; confirm both in
 * schema.sql. Table and columns follow docs/feed-schema-proposal.sql.
 */
public class TasteMatchDAO {

    private static final String DELETE_ALL = "DELETE FROM taste_matches";

    // COUNT(DISTINCT ...) keeps the count honest even if a schema ever allowed a repeated entry.
    // Songs and albums count together toward the threshold.
    private static final String INSERT_MATCHES =
            "INSERT INTO taste_matches (user_id, matched_user_id, shared_liked_count, computed_at)"
                    + " SELECT a.user_id, b.user_id, COUNT(DISTINCT a.item_id), UTC_TIMESTAMP(3)"
                    + " FROM ranked_entries a"
                    + " JOIN ranked_entries b ON b.item_id = a.item_id AND b.user_id <> a.user_id"
                    + " WHERE a.tier = ? AND b.tier = ?"
                    + " GROUP BY a.user_id, b.user_id"
                    + " HAVING COUNT(DISTINCT a.item_id) >= ?";

    private static final String FIND_FOR_USER =
            "SELECT user_id, matched_user_id, shared_liked_count FROM taste_matches"
                    + " WHERE user_id = ? ORDER BY shared_liked_count DESC, matched_user_id";

    /** One direction of a match: {@code userId} is matched with {@code matchedUserId}. */
    public record TasteMatch(long userId, long matchedUserId, int sharedLikedCount) {
    }

    /**
     * Replaces every match with a fresh calculation: each pair of users who both ranked at least
     * {@code minSharedLiked} of the same items in the Liked tier. Because it replaces rather than
     * adds, a pair that no longer qualifies is dropped. Run it inside one transaction so readers
     * never see a half-built table.
     *
     * @return the number of rows written (two per matching pair)
     */
    public int replaceAll(Connection conn, int minSharedLiked) throws SQLException {
        if (minSharedLiked < 1) {
            throw new IllegalArgumentException("The shared-item threshold must be at least 1.");
        }
        try (PreparedStatement delete = conn.prepareStatement(DELETE_ALL)) {
            delete.executeUpdate();
        }
        String liked = RankingTier.LIKED.name();
        try (PreparedStatement insert = conn.prepareStatement(INSERT_MATCHES)) {
            insert.setString(1, liked);
            insert.setString(2, liked);
            insert.setInt(3, minSharedLiked);
            return insert.executeUpdate();
        }
    }

    /** The users matched with {@code userId}, most shared items first. */
    public List<TasteMatch> findForUser(Connection conn, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_FOR_USER)) {
            ps.setLong(1, userId);
            List<TasteMatch> matches = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    matches.add(new TasteMatch(rs.getLong("user_id"),
                            rs.getLong("matched_user_id"), rs.getInt("shared_liked_count")));
                }
            }
            return matches;
        }
    }
}
