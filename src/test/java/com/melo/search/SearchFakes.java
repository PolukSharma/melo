package com.melo.search;

import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.model.Song;
import com.melo.music.MusicSource;
import com.melo.music.MusicSourceException;
import com.melo.music.SearchField;
import com.melo.ranking.RankedEntryDAO;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** In-memory stand-ins for MusicBrainz and the items table, shared by the search tests. */
final class SearchFakes {

    private SearchFakes() {
    }

    static Song song(String externalId, String title) {
        Song song = new Song();
        song.setExternalId(externalId);
        song.setTitle(title);
        song.setArtistName("Radiohead");
        return song;
    }

    static Album album(String externalId, String title, Integer trackCount) {
        Album album = new Album();
        album.setExternalId(externalId);
        album.setTitle(title);
        album.setArtistName("Radiohead");
        album.setTrackCount(trackCount);
        return album;
    }

    static final class FakeSource implements MusicSource {
        List<Song> songs = new ArrayList<>();
        List<Album> albums = new ArrayList<>();
        final Map<String, Item> lookupResults = new HashMap<>();
        final List<String> lookedUp = new ArrayList<>();
        MusicSourceException songFailure;
        MusicSourceException albumFailure;
        MusicSourceException lookupFailure;
        int calls;

        SearchField lastSongField;
        SearchField lastAlbumField;

        @Override
        public List<Song> searchSongs(String query, int limit, SearchField field) throws MusicSourceException {
            lastSongField = field;
            return searchSongs(query, limit);
        }

        @Override
        public List<Album> searchAlbums(String query, int limit, SearchField field) throws MusicSourceException {
            lastAlbumField = field;
            return searchAlbums(query, limit);
        }

        @Override
        public List<Song> searchSongs(String query, int limit) throws MusicSourceException {
            calls++;
            if (songFailure != null) {
                throw songFailure;
            }
            return songs;
        }

        @Override
        public List<Album> searchAlbums(String query, int limit) throws MusicSourceException {
            calls++;
            if (albumFailure != null) {
                throw albumFailure;
            }
            return albums;
        }

        @Override
        public Item lookup(ItemType type, String externalId) throws MusicSourceException {
            calls++;
            lookedUp.add(externalId);
            if (lookupFailure != null) {
                throw lookupFailure;
            }
            return lookupResults.get(externalId);
        }
    }

    /** Rows keyed like the real unique key (type plus external ID). Ignores the connection. */
    static final class FakeItemDAO extends ItemDAO {
        final Map<String, Item> rows = new LinkedHashMap<>();
        final Set<Long> staleIds = new HashSet<>();
        final List<Item> upserted = new ArrayList<>();
        final List<Long> markedRefreshed = new ArrayList<>();
        String lastLocalQuery;
        SearchField lastLocalField;
        boolean failFindStale;
        private long nextId = 1;

        /** Saves an item as if an earlier search had stored it. */
        <T extends Item> T add(T item) {
            item.setItemId(nextId++);
            rows.put(key(item), item);
            return item;
        }

        @Override
        public long upsert(Connection conn, Item item) {
            upserted.add(item);
            Item existing = rows.get(key(item));
            long id = existing == null ? nextId++ : existing.getItemId();
            item.setItemId(id);
            rows.put(key(item), item);
            return id;
        }

        @Override
        public Optional<Item> findById(Connection conn, long itemId) {
            return rows.values().stream().filter(i -> i.getItemId() == itemId).findFirst();
        }

        @Override
        public List<Item> searchLocal(Connection conn, ItemType type, String query, int limit,
                SearchField field) {
            lastLocalQuery = query;
            lastLocalField = field;
            return rows.values().stream().filter(i -> i.getItemType() == type).toList();
        }

        @Override
        public List<Item> findStale(Connection conn, int maxAgeDays, int limit) throws SQLException {
            if (failFindStale) {
                throw new SQLException("database is down");
            }
            return rows.values().stream().filter(i -> staleIds.contains(i.getItemId())).toList();
        }

        @Override
        public void markRefreshed(Connection conn, long itemId) {
            markedRefreshed.add(itemId);
        }

        private static String key(Item item) {
            return item.getItemType().dbValue() + ":" + item.getExternalId();
        }
    }

    static final class FakeRankedEntryDAO extends RankedEntryDAO {
        final Set<Long> rankedIds = new HashSet<>();

        @Override
        public Set<Long> rankedByUser(Connection conn, long userId, List<Long> itemIds) {
            Set<Long> ranked = new HashSet<>(itemIds);
            ranked.retainAll(rankedIds);
            return ranked;
        }
    }
}
