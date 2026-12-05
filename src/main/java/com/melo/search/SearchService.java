package com.melo.search;

import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.music.MusicBrainzClient;
import com.melo.music.MusicSource;
import com.melo.music.MusicSourceException;
import com.melo.ranking.RankedEntryDAO;
import com.melo.social.ConnectionSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Music search with source fallback (Design 3.6) and item details for the item page.
 * Live results are saved to items, so every result has an itemId that ranking, Explore, and
 * profiles can use, and searching the same item again reuses its row.
 */
public class SearchService {

    /** A search with no type returns up to this many songs and this many albums. */
    static final int RESULTS_PER_TYPE = 10;
    static final int MAX_QUERY_LENGTH = 100;
    static final String CACHED_MESSAGE =
            "Music search is unavailable right now, so these are saved results.";
    static final String NOTHING_CACHED_MESSAGE =
            "Music search is unavailable right now and no saved results match. Please try again later.";

    private static final Logger LOG = Logger.getLogger(SearchService.class.getName());

    /**
     * One search response. {@code message} is set only when the music source failed: it says the
     * items are saved results, or that nothing could be shown.
     */
    public record SearchResult(List<ItemJson> items, boolean fromCache, String message) {
    }

    private final MusicSource source;
    private final ConnectionSource connections;
    private final ItemDAO itemDao;
    private final RankedEntryDAO rankedEntryDAO;

    /**
     * TODO(Member 8): switch to com.melo.db.Database once it is merged (same stand-in that
     * Member 5 and Member 7 use).
     */
    public SearchService() {
        this(MusicBrainzClient.getDefault(), ConnectionSource.fromEnvironment(), new ItemDAO(),
                new RankedEntryDAO());
    }

    public SearchService(MusicSource source, ConnectionSource connections, ItemDAO itemDao) {
        this(source, connections, itemDao, new RankedEntryDAO());
    }

    public SearchService(MusicSource source, ConnectionSource connections, ItemDAO itemDao,
            RankedEntryDAO rankedEntryDAO) {
        this.source = source;
        this.connections = connections;
        this.itemDao = itemDao;
        this.rankedEntryDAO = rankedEntryDAO;
    }

    /**
     * Searches songs and albums by title, artist, or album name, or only one type when
     * {@code rawType} is "song" or "album". A type whose source call fails falls back to matching
     * saved items, and the result then carries a message.
     *
     * @throws IllegalArgumentException with a user-safe message for invalid input
     */
    public SearchResult search(long userId, String rawQuery, String rawType) throws SQLException {
        String query = normalizeQuery(rawQuery);
        List<ItemType> types = parseTypes(rawType);

        // Call the source before opening a connection, so a slow source never holds one.
        Map<ItemType, List<? extends Item>> live = new EnumMap<>(ItemType.class);
        for (ItemType type : types) {
            try {
                live.put(type, type == ItemType.SONG
                        ? source.searchSongs(query, RESULTS_PER_TYPE)
                        : source.searchAlbums(query, RESULTS_PER_TYPE));
            } catch (MusicSourceException e) {
                LOG.log(Level.WARNING, "Music source failed (" + e.getReason() + "); using saved items", e);
            }
        }
        boolean fromCache = live.size() < types.size();

        List<Item> found = new ArrayList<>();
        Set<Long> ranked;
        try (Connection conn = connections.get()) {
            for (ItemType type : types) {
                List<? extends Item> results = live.get(type);
                if (results == null) {
                    found.addAll(itemDao.searchLocal(conn, type, query, RESULTS_PER_TYPE));
                } else {
                    for (Item item : results) {
                        item.setItemId(itemDao.upsert(conn, item));
                        found.add(item);
                    }
                }
            }
            ranked = rankedEntryDAO.rankedByUser(conn, userId,
                    found.stream().map(Item::getItemId).toList());
        }
        String message = !fromCache ? null : found.isEmpty() ? NOTHING_CACHED_MESSAGE : CACHED_MESSAGE;
        List<ItemJson> items = found.stream()
                .map(item -> ItemJson.of(item, ranked.contains(item.getItemId())))
                .toList();
        return new SearchResult(items, fromCache, message);
    }

    /**
     * One item for the item page, with the viewer's "Already ranked" mark. An album whose track
     * count was never fetched (search results don't include it) is looked up once; if the source
     * can't answer, the saved data is shown.
     */
    public Optional<ItemJson> getItem(long userId, long itemId) throws SQLException {
        if (itemId <= 0) {
            throw new IllegalArgumentException("itemId must be a positive number");
        }
        Item item;
        boolean ranked;
        try (Connection conn = connections.get()) {
            Optional<Item> found = itemDao.findById(conn, itemId);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            item = found.get();
            ranked = !rankedEntryDAO.rankedByUser(conn, userId, List.of(itemId)).isEmpty();
        }
        if (needsTrackCount(item)) {
            item = fetchTrackCount(item);
        }
        return Optional.of(ItemJson.of(item, ranked));
    }

    private Item fetchTrackCount(Item saved) throws SQLException {
        Item fresh;
        try {
            fresh = source.lookup(saved.getItemType(), saved.getExternalId());
        } catch (MusicSourceException e) {
            return saved;
        }
        if (fresh == null) {
            return saved;
        }
        try (Connection conn = connections.get()) {
            fresh.setItemId(itemDao.upsert(conn, fresh));
        }
        return fresh;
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

    /** Missing or blank means both types (songs first); otherwise "song" or "album". */
    static List<ItemType> parseTypes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of(ItemType.SONG, ItemType.ALBUM);
        }
        try {
            return List.of(ItemType.fromDbValue(raw));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("type must be song or album");
        }
    }

    static boolean needsTrackCount(Item item) {
        return item instanceof Album album && album.getTrackCount() == null;
    }
}
