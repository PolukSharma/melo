package com.melo.ranking;

import com.melo.auth.AccountException;
import com.melo.model.ItemType;
import com.melo.ranking.RankingLists.Row;
import com.melo.search.ItemDAO;
import com.melo.search.ItemJson;
import com.melo.social.VisibilityPolicy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads and writes ranked entries using a caller-owned connection.
 *
 * <p>RankingService commits these writes together with RankEventDAO events.
 */
public class RankedEntryDAO {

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

    /** One ranked item with its 1-based rank within its item type. */
    public record RankedListItem(int rank, long itemId, String itemType, String title,
            String artistName, Integer releaseYear, String albumArtUrl) {
    }

    /** An item shared by two ranked lists, with both 1-based ranks. */
    public record SharedListItem(long itemId, String itemType, String title, String artistName,
            Integer releaseYear, String albumArtUrl, int myRank, int theirRank) {
    }

    /** Returns an owner's visible list of one type, best first. */
    public List<RankedListItem> rankedList(Connection conn, long viewerId, long ownerId,
            ItemType itemType) throws SQLException {
        if (itemType == null) {
            throw new IllegalArgumentException("Item type is required.");
        }
        List<RankedListItem> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(RANKED_LIST)) {
            ps.setLong(1, ownerId);
            ps.setString(2, itemType.dbValue());
            ps.setLong(3, viewerId);
            ps.setLong(4, viewerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(new RankedListItem(rs.getInt("item_rank"), rs.getLong("item_id"),
                            rs.getString("item_type"), rs.getString("title"),
                            rs.getString("artist_name"), nullableInt(rs, "release_year"),
                            rs.getString("album_art_url")));
                }
            }
        }
        return items;
    }

    /** Returns shared items only when the viewer may see the other user's list. */
    public List<SharedListItem> sharedItems(Connection conn, long viewerId, long otherId)
            throws SQLException {
        List<SharedListItem> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(SHARED_ITEMS)) {
            ps.setLong(1, viewerId);
            ps.setLong(2, otherId);
            ps.setLong(3, viewerId);
            ps.setLong(4, viewerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(new SharedListItem(rs.getLong("item_id"), rs.getString("item_type"),
                            rs.getString("title"), rs.getString("artist_name"),
                            nullableInt(rs, "release_year"), rs.getString("album_art_url"),
                            rs.getInt("my_rank"), rs.getInt("their_rank")));
                }
            }
        }
        return items;
    }

    /** Returns the requested item IDs that the user has already ranked. */
    public Set<Long> rankedByUser(Connection conn, long userId, List<Long> itemIds)
            throws SQLException {
        if (itemIds == null) {
            throw new IllegalArgumentException("Item IDs are required.");
        }
        if (itemIds.stream().anyMatch(itemId -> itemId == null || itemId <= 0)) {
            throw new IllegalArgumentException("Item IDs must be positive.");
        }
        Set<Long> ranked = new HashSet<>();
        if (itemIds.isEmpty()) {
            return ranked;
        }

        StringBuilder sql = new StringBuilder(
                "SELECT item_id FROM ranked_entries WHERE user_id = ? AND item_id IN (");
        for (int i = 0; i < itemIds.size(); i++) {
            sql.append(i == 0 ? "?" : ", ?");
        }
        sql.append(')');
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setLong(1, userId);
            for (int i = 0; i < itemIds.size(); i++) {
                ps.setLong(i + 2, itemIds.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ranked.add(rs.getLong("item_id"));
                }
            }
        }
        return ranked;
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    // Ranking writes: the service owns the connection and transaction.

    long version(Connection conn, long userId, boolean lock) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT ranking_version FROM users WHERE user_id = ?" + (lock ? " FOR UPDATE" : ""))) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new AccountException(401, "UNAUTHORIZED", "Please log in again.", null);
                return rs.getLong(1);
            }
        }
    }

    ItemJson item(Connection conn, long itemId) throws SQLException {
        return new ItemDAO().findById(conn, itemId).map(i -> ItemJson.of(i, false))
                .orElseThrow(() -> new AccountException(404, "ITEM_NOT_FOUND", "That music item was not found.", null));
    }

    List<Row> load(Connection conn, long userId, String type) throws SQLException {
        String sql = "SELECT re.entry_id, re.tier, re.score, re.tie_group_id, i.item_id, i.item_type,"
                + " i.title, i.artist_name, i.album_title, i.release_year, i.album_art_url, i.track_count"
                + " FROM ranked_entries re JOIN items i ON i.item_id = re.item_id"
                + " WHERE re.user_id = ? AND i.item_type = ? ORDER BY re.position, re.entry_id";
        List<Row> rows = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId); ps.setString(2, type);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String tier = rs.getString("tier");
                    ItemJson item = new ItemJson(rs.getLong("item_id"), rs.getString("item_type"),
                            rs.getString("title"), rs.getString("artist_name"), rs.getString("album_title"),
                            (Integer) rs.getObject("release_year"), rs.getString("album_art_url"),
                            (Integer) rs.getObject("track_count"), true);
                    long group = rs.getLong("tie_group_id");
                    Long tie = rs.wasNull() ? null : group;
                    rows.add(new Row(rs.getLong("entry_id"), item,
                            tier == null ? null : RankingTier.valueOf(tier.toUpperCase(Locale.ROOT)),
                            tie, rs.getBigDecimal("score")));
                }
            }
        }
        return rows;
    }

    void save(Connection conn, long userId, List<Row> rows, Long refreshItemId) throws SQLException {
        String insert = "INSERT INTO ranked_entries (user_id, item_id, position, tier, score, tie_group_id, added_at)"
                + " VALUES (?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3))";
        String update = "UPDATE ranked_entries SET position = ?, tier = ?, score = ?, tie_group_id = ?,"
                + " added_at = IF(item_id = ?, UTC_TIMESTAMP(3), added_at) WHERE entry_id = ? AND user_id = ?";
        try (PreparedStatement add = conn.prepareStatement(insert); PreparedStatement edit = conn.prepareStatement(update)) {
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                PreparedStatement ps = row.entryId() == 0 ? add : edit;
                int n = 1;
                if (row.entryId() == 0) { ps.setLong(n++, userId); ps.setLong(n++, row.id()); }
                ps.setInt(n++, i + 1);
                ps.setString(n++, row.tier() == null ? null : row.tier().name());
                ps.setBigDecimal(n++, row.score());
                if (row.tieGroup() == null) ps.setNull(n++, Types.BIGINT); else ps.setLong(n++, row.tieGroup());
                if (row.entryId() != 0) {
                    ps.setLong(n++, refreshItemId == null ? -1 : refreshItemId);
                    ps.setLong(n++, row.entryId()); ps.setLong(n, userId);
                }
                ps.executeUpdate();
            }
        }
    }

    void remove(Connection conn, long userId, long itemId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM ranked_entries WHERE user_id = ? AND item_id = ?")) {
            ps.setLong(1, userId); ps.setLong(2, itemId); ps.executeUpdate();
        }
    }

    void bumpVersion(Connection conn, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE users SET ranking_version = ranking_version + 1 WHERE user_id = ?")) {
            ps.setLong(1, userId); ps.executeUpdate();
        }
    }

}
