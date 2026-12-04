package com.melo.search;

import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.model.Song;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * SQL for the items table, Melo's local copy of song and album metadata. Callers pass the
 * connection so one search can save all of its results on a single connection, and so Member 3's
 * ranking code can read items inside its own transaction.
 *
 * <p>TODO(Member 8): add the nullable album_title and track_count columns (Song and Album in the
 * class design; agreed in Session 1). The upsert relies on the design's UNIQUE (item_type, external_id).
 */
public class ItemDAO {

    private static final String COLUMNS = "item_id, item_type, external_id, title, artist_name, "
            + "album_title, release_year, album_art_url, track_count";
    private static final int MAX_LOCAL_TERMS = 8;

    // Search results carry no track count, so a count fetched earlier is kept instead of cleared.
    // The "AS new" row alias needs MySQL 8.0.19 or later.
    private static final String UPSERT_SQL = "INSERT INTO items (item_type, external_id, title, "
            + "artist_name, album_title, release_year, album_art_url, track_count, last_refreshed_at) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, UTC_TIMESTAMP()) AS new "
            + "ON DUPLICATE KEY UPDATE title = new.title, artist_name = new.artist_name, "
            + "album_title = new.album_title, release_year = new.release_year, "
            + "album_art_url = new.album_art_url, "
            + "track_count = COALESCE(new.track_count, items.track_count), "
            + "last_refreshed_at = new.last_refreshed_at";

    /**
     * Saves the item, or refreshes the row with the same type and external ID.
     *
     * @return the item's item_id
     */
    public long upsert(Connection conn, Item item) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(UPSERT_SQL)) {
            ps.setString(1, item.getItemType().dbValue());
            ps.setString(2, item.getExternalId());
            ps.setString(3, item.getTitle());
            ps.setString(4, item.getArtistName());
            ps.setString(5, item instanceof Song song ? song.getAlbumTitle() : null);
            setNullableInt(ps, 6, item.getReleaseYear());
            ps.setString(7, item.getAlbumArtUrl());
            setNullableInt(ps, 8, item instanceof Album album ? album.getTrackCount() : null);
            ps.executeUpdate();
        }
        // Under Connector/J's default settings the affected-row count is 1 for both a new row and
        // an unchanged one, so read the ID back through the unique key instead of guessing.
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT item_id FROM items WHERE item_type = ? AND external_id = ?")) {
            ps.setString(1, item.getItemType().dbValue());
            ps.setString(2, item.getExternalId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Saved item could not be read back.");
                }
                return rs.getLong(1);
            }
        }
    }

    public Optional<Item> findById(Connection conn, long itemId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT " + COLUMNS + " FROM items WHERE item_id = ?")) {
            ps.setLong(1, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(read(rs)) : Optional.empty();
            }
        }
    }

    /**
     * Catalog search used when MusicBrainz can't answer. Every word must appear in the title,
     * artist, or album title (case-insensitive); recently refreshed items come first.
     */
    public List<Item> searchLocal(Connection conn, ItemType type, String query, int limit)
            throws SQLException {
        List<String> terms = new ArrayList<>();
        for (String word : query.trim().split("\\s+")) {
            if (!word.isEmpty() && terms.size() < MAX_LOCAL_TERMS) {
                terms.add(word);
            }
        }
        List<Item> items = new ArrayList<>();
        if (terms.isEmpty() || limit <= 0) {
            return items;
        }
        StringBuilder sql = new StringBuilder("SELECT ").append(COLUMNS)
                .append(" FROM items WHERE item_type = ?");
        for (int i = 0; i < terms.size(); i++) {
            sql.append(" AND (title LIKE ? ESCAPE '!' OR artist_name LIKE ? ESCAPE '!'")
                    .append(" OR album_title LIKE ? ESCAPE '!')");
        }
        sql.append(" ORDER BY last_refreshed_at DESC, item_id DESC LIMIT ?");
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int p = 1;
            ps.setString(p++, type.dbValue());
            for (String term : terms) {
                String pattern = "%" + escapeLike(term) + "%";
                ps.setString(p++, pattern);
                ps.setString(p++, pattern);
                ps.setString(p++, pattern);
            }
            ps.setInt(p, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(read(rs));
                }
            }
        }
        return items;
    }

    /**
     * Which of these items the user has already ranked, for the "Already ranked" mark. A
     * read-only query on Member 3's table (agreed in Session 1), so search does not depend on
     * ranking code. TODO(Member 3): move it to RankedEntryDAO if you prefer; it must stay read-only.
     */
    public Set<Long> rankedByUser(Connection conn, long userId, List<Long> itemIds)
            throws SQLException {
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
                    ranked.add(rs.getLong(1));
                }
            }
        }
        return ranked;
    }

    /** Items last refreshed more than {@code maxAgeDays} ago, oldest first (for MetadataRefreshJob). */
    public List<Item> findStale(Connection conn, int maxAgeDays, int limit) throws SQLException {
        List<Item> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT " + COLUMNS + " FROM items "
                + "WHERE last_refreshed_at < UTC_TIMESTAMP() - INTERVAL ? DAY "
                + "ORDER BY last_refreshed_at, item_id LIMIT ?")) {
            ps.setInt(1, maxAgeDays);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(read(rs));
                }
            }
        }
        return items;
    }

    /** Records that an item was checked even though the source had nothing to update. */
    public void markRefreshed(Connection conn, long itemId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE items SET last_refreshed_at = UTC_TIMESTAMP() WHERE item_id = ?")) {
            ps.setLong(1, itemId);
            ps.executeUpdate();
        }
    }

    /** Escapes LIKE wildcards so user text matches literally. The escape character is '!'. */
    static String escapeLike(String text) {
        return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private static Item read(ResultSet rs) throws SQLException {
        Item item = Item.of(ItemType.fromDbValue(rs.getString("item_type")));
        item.setItemId(rs.getLong("item_id"));
        item.setExternalId(rs.getString("external_id"));
        item.setTitle(rs.getString("title"));
        item.setArtistName(rs.getString("artist_name"));
        item.setReleaseYear(nullableInt(rs, "release_year"));
        item.setAlbumArtUrl(rs.getString("album_art_url"));
        if (item instanceof Song song) {
            song.setAlbumTitle(rs.getString("album_title"));
        } else if (item instanceof Album album) {
            album.setTrackCount(nullableInt(rs, "track_count"));
        }
        return item;
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static void setNullableInt(PreparedStatement ps, int index, Integer value)
            throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }
}
