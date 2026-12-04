package com.melo.social;

import com.melo.social.SocialModels.ProfileUser;
import com.melo.social.SocialModels.RankedItem;
import com.melo.social.SocialModels.SharedItem;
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
 * Profile reads and edits that Member 5 needs from tables owned by other members.
 *
 * <p>This class is a proposal so profiles can be built and tested now. The user methods belong
 * in Member 1's UserDAO and the ranked-list methods in Member 3's RankedEntryDAO; once those
 * exist, move each method and delete this class. Every query that exposes another user's
 * ranked data applies {@link VisibilityPolicy#VISIBLE_OWNER_SQL}.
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

    // TODO(Member 3): move to RankedEntryDAO. Rank is computed per item type so it is correct
    // whether positions are numbered per type or across both types.
    private static final String RANKED_LIST =
            "SELECT ROW_NUMBER() OVER (ORDER BY re.position, re.entry_id) AS item_rank,"
                    + " i.item_id, i.item_type, i.title, i.artist_name, i.release_year,"
                    + " i.album_art_url"
                    + " FROM ranked_entries re"
                    + " JOIN items i ON i.item_id = re.item_id"
                    + " JOIN users u ON u.user_id = re.user_id"
                    + " WHERE re.user_id = ? AND i.item_type = ? AND "
                    + VisibilityPolicy.VISIBLE_OWNER_SQL
                    + " ORDER BY re.position, re.entry_id";

    // TODO(Member 3): move to RankedEntryDAO. The viewer's own list needs no visibility check;
    // the other user's list does.
    private static final String SHARED_ITEMS =
            "WITH mine AS ("
                    + " SELECT re.item_id, ROW_NUMBER() OVER ("
                    + " PARTITION BY i.item_type ORDER BY re.position, re.entry_id) AS item_rank"
                    + " FROM ranked_entries re JOIN items i ON i.item_id = re.item_id"
                    + " WHERE re.user_id = ?),"
                    + " theirs AS ("
                    + " SELECT re.item_id, ROW_NUMBER() OVER ("
                    + " PARTITION BY i.item_type ORDER BY re.position, re.entry_id) AS item_rank"
                    + " FROM ranked_entries re JOIN items i ON i.item_id = re.item_id"
                    + " JOIN users u ON u.user_id = re.user_id"
                    + " WHERE re.user_id = ? AND " + VisibilityPolicy.VISIBLE_OWNER_SQL + ")"
                    + " SELECT i.item_id, i.item_type, i.title, i.artist_name, i.release_year,"
                    + " i.album_art_url, mine.item_rank AS my_rank, theirs.item_rank AS their_rank"
                    + " FROM mine"
                    + " JOIN theirs ON theirs.item_id = mine.item_id"
                    + " JOIN items i ON i.item_id = mine.item_id"
                    + " ORDER BY i.item_type, mine.item_rank";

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

    /** The owner's list of one type, best first. Empty if the viewer may not see it. */
    public List<RankedItem> rankedList(Connection conn, long viewerId, long ownerId,
            String itemType) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(RANKED_LIST)) {
            ps.setLong(1, ownerId);
            ps.setString(2, itemType);
            ps.setLong(3, viewerId);
            ps.setLong(4, viewerId);
            List<RankedItem> items = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(new RankedItem(rs.getInt("item_rank"), rs.getLong("item_id"),
                            rs.getString("item_type"), rs.getString("title"),
                            rs.getString("artist_name"), nullableInt(rs, "release_year"),
                            rs.getString("album_art_url")));
                }
            }
            return items;
        }
    }

    /** Items both users ranked. Empty if the viewer may not see the other user's lists. */
    public List<SharedItem> sharedItems(Connection conn, long viewerId, long otherId)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SHARED_ITEMS)) {
            ps.setLong(1, viewerId);
            ps.setLong(2, otherId);
            ps.setLong(3, viewerId);
            ps.setLong(4, viewerId);
            List<SharedItem> items = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(new SharedItem(rs.getLong("item_id"), rs.getString("item_type"),
                            rs.getString("title"), rs.getString("artist_name"),
                            nullableInt(rs, "release_year"), rs.getString("album_art_url"),
                            rs.getInt("my_rank"), rs.getInt("their_rank")));
                }
            }
            return items;
        }
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }
}
