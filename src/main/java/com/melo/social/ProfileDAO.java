package com.melo.social;

import com.melo.social.SocialModels.ProfileUser;
import com.melo.social.SocialModels.UserSummary;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * User reads and edits that Member 5 needs from tables owned by other members.
 *
 * <p>This is a temporary proposal until Member 1's UserDAO is available. Ranked-list queries live
 * in {@code com.melo.ranking.RankedEntryDAO}.
 */
public class ProfileDAO {

    private static final int ER_DUP_ENTRY = 1062;

    // TODO(Member 1): move to UserDAO.findById.
    private static final String FIND_USER =
            "SELECT user_id, username, is_public FROM users WHERE user_id = ?";

    // TODO(Member 1): move to UserDAO.searchByUsername. Exact match first, then prefix
    // matches, then shorter names. Usernames are searchable by everyone so people can follow.
    private static final String SEARCH_USERS =
            "SELECT u.user_id, u.username, (f.follower_id IS NOT NULL) AS is_following"
                    + " FROM users u"
                    + " LEFT JOIN follows f ON f.follower_id = ? AND f.followee_id = u.user_id"
                    + " WHERE u.username LIKE ? ESCAPE '\\\\' AND u.user_id <> ?"
                    + " ORDER BY (u.username = ?) DESC, (u.username LIKE ? ESCAPE '\\\\') DESC,"
                    + " CHAR_LENGTH(u.username), u.username LIMIT ?";

    // TODO(Member 1): move to UserDAO.updateUsername.
    private static final String UPDATE_USERNAME =
            "UPDATE users SET username = ? WHERE user_id = ?";

    // TODO(Member 1): move to UserDAO.setPublic (AuthService.setPublic in the design).
    private static final String SET_PUBLIC =
            "UPDATE users SET is_public = ? WHERE user_id = ?";

    public Optional<ProfileUser> findUser(Connection conn, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(FIND_USER)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new ProfileUser(rs.getLong("user_id"),
                        rs.getString("username"), rs.getBoolean("is_public")));
            }
        }
    }

    /** Other users whose username contains {@code query}, excluding the viewer. */
    public List<UserSummary> searchUsers(Connection conn, long viewerId, String query, int limit)
            throws SQLException {
        String contains = SocialRules.containsPattern(query);
        // containsPattern starts with %; dropping it gives the escaped prefix pattern.
        String prefix = contains.substring(1);
        try (PreparedStatement ps = conn.prepareStatement(SEARCH_USERS)) {
            ps.setLong(1, viewerId);
            ps.setString(2, contains);
            ps.setLong(3, viewerId);
            ps.setString(4, query);
            ps.setString(5, prefix);
            ps.setInt(6, limit);
            List<UserSummary> users = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    users.add(new UserSummary(rs.getLong("user_id"), rs.getString("username"),
                            rs.getBoolean("is_following"), false));
                }
            }
            return users;
        }
    }

    /**
     * Changes a username.
     *
     * @return false if another user already has that username
     */
    public boolean updateUsername(Connection conn, long userId, String username)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(UPDATE_USERNAME)) {
            ps.setString(1, username);
            ps.setLong(2, userId);
            ps.executeUpdate();
            return true;
        } catch (SQLIntegrityConstraintViolationException e) {
            if (e.getErrorCode() == ER_DUP_ENTRY) {
                return false;
            }
            throw e;
        }
    }

    /** @return false if the user does not exist */
    public boolean setPublic(Connection conn, long userId, boolean isPublic) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SET_PUBLIC)) {
            ps.setBoolean(1, isPublic);
            ps.setLong(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

}
