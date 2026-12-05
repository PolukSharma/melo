package com.melo.ranking;

import com.melo.model.ItemType;
import com.melo.social.VisibilityPolicy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Queries ranked entries using a caller-owned connection.
 *
 * <p>TODO(Member 8): add transactional writes after the final ranked_entries schema is agreed.
 * TODO(Member 6): write ranking events in those transactions once RankEventDAO is available.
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
}
