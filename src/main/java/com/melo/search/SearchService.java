package com.melo.search;

import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.music.MusicBrainzClient;
import com.melo.music.MusicSource;
import com.melo.music.MusicSourceException;
import com.melo.social.ConnectionSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Music search and item metadata. Search results are saved to the items table so every result
 * has an itemId that ranking, Explore, and profiles can use.
 */
public class SearchService {

    static final int MAX_RESULTS = 20;
    static final int MAX_QUERY_LENGTH = 100;

    private final MusicSource source;
    private final ConnectionSource connections;
    private final ItemDAO itemDao;

    /**
     * TODO(Member 8): switch to com.melo.db.Database once it is merged (same stand-in that
     * Member 5 and Member 7 use).
     */
    public SearchService() {
        this(MusicBrainzClient.getDefault(), ConnectionSource.fromEnvironment(), new ItemDAO());
    }

    public SearchService(MusicSource source, ConnectionSource connections, ItemDAO itemDao) {
        this.source = source;
        this.connections = connections;
        this.itemDao = itemDao;
    }

    /**
     * Searches MusicBrainz and saves the results. If MusicBrainz is busy or down, falls back to
     * matching items already in the catalog.
     *
     * @throws IllegalArgumentException with a user-safe message for invalid input
     * @throws MusicSourceException if MusicBrainz failed and the catalog has no match either
     */
    public List<Item> search(String rawQuery, String rawType)
            throws SQLException, MusicSourceException {
        String query = normalizeQuery(rawQuery);
        ItemType type = parseType(rawType);
        List<? extends Item> found;
        try {
            found = type == ItemType.SONG
                    ? source.searchSongs(query, MAX_RESULTS)
                    : source.searchAlbums(query, MAX_RESULTS);
        } catch (MusicSourceException e) {
            try (Connection conn = connections.get()) {
                List<Item> local = itemDao.searchLocal(conn, type, query, MAX_RESULTS);
                if (local.isEmpty()) {
                    throw e;
                }
                return local;
            }
        }
        List<Item> saved = new ArrayList<>(found.size());
        try (Connection conn = connections.get()) {
            for (Item item : found) {
                item.setItemId(itemDao.upsert(conn, item));
                saved.add(item);
            }
        }
        return saved;
    }

    /**
     * One item for the item page. An album whose track count was never fetched (search results
     * don't include it) is looked up once; if MusicBrainz can't answer, the saved data is shown.
     */
    public Optional<Item> getItem(long itemId) throws SQLException {
        if (itemId <= 0) {
            throw new IllegalArgumentException("itemId must be a positive number");
        }
        Optional<Item> found;
        try (Connection conn = connections.get()) {
            found = itemDao.findById(conn, itemId);
        }
        if (found.isEmpty() || !needsTrackCount(found.get())) {
            return found;
        }
        Item saved = found.get();
        Item fresh;
        try {
            // Looked up outside any connection so a slow MusicBrainz never holds a DB connection.
            fresh = source.lookup(saved.getItemType(), saved.getExternalId());
        } catch (MusicSourceException e) {
            return found;
        }
        if (fresh == null) {
            return found;
        }
        try (Connection conn = connections.get()) {
            fresh.setItemId(itemDao.upsert(conn, fresh));
        }
        return Optional.of(fresh);
    }

    /** Trims and collapses spaces; rejects blank or overlong text. */
    static String normalizeQuery(String raw) {
        String query = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
        if (query.isEmpty()) {
            throw new IllegalArgumentException("Enter a song, album, or artist to search for.");
        }
        if (query.length() > MAX_QUERY_LENGTH) {
            throw new IllegalArgumentException(
                    "Search text must be " + MAX_QUERY_LENGTH + " characters or fewer.");
        }
        return query;
    }

    static ItemType parseType(String raw) {
        try {
            return ItemType.fromDbValue(raw);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("type must be song or album");
        }
    }

    static boolean needsTrackCount(Item item) {
        return item instanceof Album album && album.getTrackCount() == null;
    }
}
