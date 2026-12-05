package com.melo.feed;

import com.melo.feed.FeedModels.FeedEvent;
import com.melo.feed.FeedModels.FeedItem;
import com.melo.feed.FeedModels.FeedUser;
import com.melo.social.VisibilityPolicy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/**
 * SQL for {@code rank_events}: the write the ranking transaction calls, and the feed reads. The
 * caller owns the connection, so {@link #insert} joins whatever transaction the caller started.
 *
 * <p>Every feed read joins the event owner as {@code u} and applies
 * {@link VisibilityPolicy#VISIBLE_OWNER_SQL}, so privacy is enforced in the query.
 *
 * <p>TODO(Member 8): the table and column names below follow docs/feed-schema-proposal.sql; confirm
 * them against schema.sql, and add the indexes listed there.
 */
public class RankEventDAO {

    private static final String INSERT =
            "INSERT INTO rank_events (user_id, item_id, event_type, old_position, new_position,"
                    + " created_at) VALUES (?, ?, ?, ?, ?, UTC_TIMESTAMP(3))";

    private static final String SELECT_EVENTS =
            "SELECT e.event_id, e.user_id, u.username, e.event_type, e.old_position,"
                    + " e.new_position, e.created_at, i.item_id AS feed_item_id, i.item_type,"
                    + " i.title, i.artist_name, i.release_year, i.album_art_url"
                    + " FROM rank_events e JOIN users u ON u.user_id = e.user_id";
    private static final String JOIN_FOLLOWING =
            " JOIN follows sf ON sf.followee_id = e.user_id AND sf.follower_id = ?";
    private static final String JOIN_TASTE_MATCHES =
            " JOIN taste_matches sm ON sm.matched_user_id = e.user_id AND sm.user_id = ?";
    // LEFT JOIN so an event never disappears if its catalog row does; the feed then has no item.
    private static final String JOIN_ITEM = " LEFT JOIN items i ON i.item_id = e.item_id";
    private static final String WHERE_VISIBLE = " WHERE " + VisibilityPolicy.VISIBLE_OWNER_SQL;
    private static final String OLDER = " AND e.event_id < ? ORDER BY e.event_id DESC LIMIT ?";
    private static final String NEWER = " AND e.event_id > ? ORDER BY e.event_id ASC LIMIT ?";

    private static final String FOLLOWING_OLDER = query(JOIN_FOLLOWING, OLDER);
    private static final String FOLLOWING_NEWER = query(JOIN_FOLLOWING, NEWER);
    private static final String FOR_YOU_OLDER = query(JOIN_TASTE_MATCHES, OLDER);
    private static final String FOR_YOU_NEWER = query(JOIN_TASTE_MATCHES, NEWER);

    private static String query(String scopeJoin, String tail) {
        return SELECT_EVENTS + scopeJoin + JOIN_ITEM + WHERE_VISIBLE + tail;
    }

    /**
     * Records one ranking change. Call it inside the same transaction as the list change so the
     * event exists if and only if the change does.
     *
     * @return the new event's ID
     */
    public long insert(Connection conn, RankEvent event) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(INSERT, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, event.userId());
            ps.setLong(2, event.itemId());
            ps.setString(3, event.type().dbValue());
            setNullableInt(ps, 4, event.oldPosition());
            setNullableInt(ps, 5, event.newPosition());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("rank_events insert returned no event ID.");
                }
                return keys.getLong(1);
            }
        }
    }

    /**
     * Visible events with an ID below {@code beforeId}, newest first. Pass {@code Long.MAX_VALUE}
     * for the first page.
     */
    public List<FeedEvent> findOlder(Connection conn, FeedScope scope, long viewerId,
            long beforeId, int limit) throws SQLException {
        String sql = scope == FeedScope.FOLLOWING ? FOLLOWING_OLDER : FOR_YOU_OLDER;
        return run(conn, sql, viewerId, beforeId, limit);
    }

    /**
     * Visible events with an ID above {@code afterId}, <strong>oldest first</strong>, so a limit
     * keeps the page contiguous with what the reader already has. The caller reverses it for
     * display.
     */
    public List<FeedEvent> findNewer(Connection conn, FeedScope scope, long viewerId,
            long afterId, int limit) throws SQLException {
        String sql = scope == FeedScope.FOLLOWING ? FOLLOWING_NEWER : FOR_YOU_NEWER;
        return run(conn, sql, viewerId, afterId, limit);
    }

    private List<FeedEvent> run(Connection conn, String sql, long viewerId, long cursor, int limit)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, viewerId); // scope: which users' events
            ps.setLong(2, viewerId); // visibility: owner check
            ps.setLong(3, viewerId); // visibility: follower check
            ps.setLong(4, cursor);
            ps.setInt(5, limit);
            List<FeedEvent> events = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    events.add(readEvent(rs));
                }
            }
            return events;
        }
    }

    private static FeedEvent readEvent(ResultSet rs) throws SQLException {
        long itemId = rs.getLong("feed_item_id");
        FeedItem item = rs.wasNull() ? null : new FeedItem(itemId, rs.getString("item_type"),
                rs.getString("title"), rs.getString("artist_name"),
                nullableInt(rs, "release_year"), rs.getString("album_art_url"));
        LocalDateTime created = rs.getObject("created_at", LocalDateTime.class);
        return new FeedEvent(rs.getLong("event_id"),
                RankEventType.fromDbValue(rs.getString("event_type")).dbValue(),
                // Timestamps are stored in UTC.
                created.toInstant(ZoneOffset.UTC).toString(),
                new FeedUser(rs.getLong("user_id"), rs.getString("username")), item,
                nullableInt(rs, "old_position"), nullableInt(rs, "new_position"));
    }

    private static void setNullableInt(PreparedStatement ps, int index, Integer value)
            throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }
}
