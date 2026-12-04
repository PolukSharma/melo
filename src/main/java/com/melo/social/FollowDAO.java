package com.melo.social;

import com.melo.social.SocialModels.UserSummary;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.List;

/**
 * SQL for the {@code follows} table. The caller owns the connection.
 */
public class FollowDAO {

    /** MySQL error for a duplicate primary key. */
    private static final int ER_DUP_ENTRY = 1062;

    private static final String INSERT =
            "INSERT INTO follows (follower_id, followee_id, created_at) VALUES (?, ?, UTC_TIMESTAMP(3))";
    private static final String DELETE =
            "DELETE FROM follows WHERE follower_id = ? AND followee_id = ?";
    private static final String EXISTS =
            "SELECT 1 FROM follows WHERE follower_id = ? AND followee_id = ?";
    private static final String COUNT_FOLLOWERS =
            "SELECT COUNT(*) FROM follows WHERE followee_id = ?";
    private static final String COUNT_FOLLOWING =
            "SELECT COUNT(*) FROM follows WHERE follower_id = ?";

    // The owner is aliased u so the shared visibility condition applies to them; lu is the listed
    // user and vf marks whether the viewer already follows each listed user.
    private static final String LIST_FOLLOWERS =
            "SELECT lu.user_id, lu.username, (vf.follower_id IS NOT NULL) AS is_following,"
                    + " (lu.user_id = ?) AS is_self"
                    + " FROM follows f"
                    + " JOIN users u ON u.user_id = f.followee_id"
                    + " JOIN users lu ON lu.user_id = f.follower_id"
                    + " LEFT JOIN follows vf ON vf.follower_id = ? AND vf.followee_id = lu.user_id"
                    + " WHERE f.followee_id = ? AND " + VisibilityPolicy.VISIBLE_OWNER_SQL
                    + " ORDER BY f.created_at DESC, lu.user_id LIMIT ?";
    private static final String LIST_FOLLOWING =
            "SELECT lu.user_id, lu.username, (vf.follower_id IS NOT NULL) AS is_following,"
                    + " (lu.user_id = ?) AS is_self"
                    + " FROM follows f"
                    + " JOIN users u ON u.user_id = f.follower_id"
                    + " JOIN users lu ON lu.user_id = f.followee_id"
                    + " LEFT JOIN follows vf ON vf.follower_id = ? AND vf.followee_id = lu.user_id"
                    + " WHERE f.follower_id = ? AND " + VisibilityPolicy.VISIBLE_OWNER_SQL
                    + " ORDER BY f.created_at DESC, lu.user_id LIMIT ?";

    /**
     * Inserts a follow.
     *
     * @return false if the follow already existed
     */
    public boolean insert(Connection conn, long followerId, long followeeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT)) {
            ps.setLong(1, followerId);
            ps.setLong(2, followeeId);
            ps.executeUpdate();
            return true;
        } catch (SQLIntegrityConstraintViolationException e) {
            if (e.getErrorCode() == ER_DUP_ENTRY) {
                return false;
            }
            throw e;
        }
    }

    /** @return false if there was no follow to delete */
    public boolean delete(Connection conn, long followerId, long followeeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(DELETE)) {
            ps.setLong(1, followerId);
            ps.setLong(2, followeeId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean exists(Connection conn, long followerId, long followeeId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(EXISTS)) {
            ps.setLong(1, followerId);
            ps.setLong(2, followeeId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public int countFollowers(Connection conn, long userId) throws SQLException {
        return count(conn, COUNT_FOLLOWERS, userId);
    }

    public int countFollowing(Connection conn, long userId) throws SQLException {
        return count(conn, COUNT_FOLLOWING, userId);
    }

    /** Users who follow {@code ownerId}, newest first. Empty if the viewer may not see them. */
    public List<UserSummary> listFollowers(Connection conn, long viewerId, long ownerId, int limit)
            throws SQLException {
        return list(conn, LIST_FOLLOWERS, viewerId, ownerId, limit);
    }

    /** Users {@code ownerId} follows, newest first. Empty if the viewer may not see them. */
    public List<UserSummary> listFollowing(Connection conn, long viewerId, long ownerId, int limit)
            throws SQLException {
        return list(conn, LIST_FOLLOWING, viewerId, ownerId, limit);
    }

    private int count(Connection conn, String sql, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private List<UserSummary> list(Connection conn, String sql, long viewerId, long ownerId,
            int limit) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, viewerId);
            ps.setLong(2, viewerId);
            ps.setLong(3, ownerId);
            ps.setLong(4, viewerId);
            ps.setLong(5, viewerId);
            ps.setInt(6, limit);
            List<UserSummary> users = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    users.add(new UserSummary(rs.getLong("user_id"), rs.getString("username"),
                            rs.getBoolean("is_following"), rs.getBoolean("is_self")));
                }
            }
            return users;
        }
    }
}
