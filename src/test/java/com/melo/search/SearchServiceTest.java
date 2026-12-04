package com.melo.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.model.Song;
import com.melo.music.MusicSource;
import com.melo.music.MusicSourceException;
import com.melo.music.MusicSourceException.Reason;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

/** Business rules only: MusicBrainz and the items table are replaced by in-memory fakes. */
class SearchServiceTest {

    private final FakeSource source = new FakeSource();
    private final FakeItemDAO dao = new FakeItemDAO();
    // The fake DAO ignores the connection, and try-with-resources accepts null.
    private final SearchService service = new SearchService(source, () -> null, dao);

    @Test
    void everySearchResultIsSavedAndGetsAnItemId() throws Exception {
        source.songs = List.of(song("s1", "Creep"), song("s2", "Karma Police"));
        List<Item> results = service.search("radiohead", "song");
        assertEquals(List.of(1L, 2L), results.stream().map(Item::getItemId).toList());
        assertEquals(2, dao.rows.size());
    }

    @Test
    void searchingTheSameSongAgainKeepsItsItemId() throws Exception {
        source.songs = List.of(song("s1", "Creep"));
        long first = service.search("creep", "song").get(0).getItemId();
        source.songs = List.of(song("s1", "Creep"));
        assertEquals(first, service.search("creep", "song").get(0).getItemId());
    }

    @Test
    void albumTypeSearchesAlbums() throws Exception {
        source.albums = List.of(album("a1", "OK Computer", null));
        assertInstanceOf(Album.class, service.search("ok computer", "ALBUM").get(0));
    }

    @Test
    void blankOrOverlongQueryIsRejectedBeforeCallingMusicBrainz() {
        assertThrows(IllegalArgumentException.class, () -> service.search(null, "song"));
        assertThrows(IllegalArgumentException.class, () -> service.search("   ", "song"));
        assertThrows(IllegalArgumentException.class, () -> service.search("x".repeat(101), "song"));
        assertEquals(0, source.calls);
    }

    @Test
    void queryIsTrimmedAndInnerSpacesCollapsed() {
        assertEquals("ok computer", SearchService.normalizeQuery("  ok \t  computer "));
    }

    @Test
    void typeMustBeSongOrAlbum() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.search("creep", "artist"));
        assertEquals("type must be song or album", e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> service.search("creep", null));
    }

    @Test
    void whenMusicBrainzIsBusySearchFallsBackToTheCatalog() throws Exception {
        Song saved = dao.add(song("s1", "Creep"));
        source.failure = new MusicSourceException(Reason.RATE_LIMITED, "busy");
        assertEquals(List.of(saved), service.search("creep", "song"));
        assertEquals("creep", dao.lastLocalQuery);
    }

    @Test
    void whenMusicBrainzIsDownAndTheCatalogHasNoMatchTheErrorIsReported() {
        source.failure = new MusicSourceException(Reason.UNAVAILABLE, "down");
        MusicSourceException e = assertThrows(MusicSourceException.class,
                () -> service.search("creep", "song"));
        assertSame(source.failure, e);
    }

    @Test
    void itemPageFetchesAMissingTrackCountOnceAndSavesIt() throws Exception {
        long id = dao.add(album("a1", "OK Computer", null)).getItemId();
        source.lookupResult = album("a1", "OK Computer", 12);

        Album shown = (Album) service.getItem(id).orElseThrow();
        assertEquals(Integer.valueOf(12), shown.getTrackCount());
        assertEquals(id, shown.getItemId());

        int callsAfterFirstVisit = source.calls;
        service.getItem(id);
        assertEquals(callsAfterFirstVisit, source.calls, "a saved track count is not fetched again");
    }

    @Test
    void itemPageShowsSavedDataWhenMusicBrainzFails() throws Exception {
        long id = dao.add(album("a1", "OK Computer", null)).getItemId();
        source.failure = new MusicSourceException(Reason.UNAVAILABLE, "down");
        Album shown = (Album) service.getItem(id).orElseThrow();
        assertEquals("OK Computer", shown.getTitle());
        assertNull(shown.getTrackCount());
    }

    @Test
    void songsAreServedFromTheCatalogWithoutCallingMusicBrainz() throws Exception {
        long id = dao.add(song("s1", "Creep")).getItemId();
        assertEquals("Creep", service.getItem(id).orElseThrow().getTitle());
        assertEquals(0, source.calls);
    }

    @Test
    void unknownItemIsEmptyAndNonPositiveIdIsRejected() throws Exception {
        assertTrue(service.getItem(99).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.getItem(0));
    }

    // ---- fakes -----------------------------------------------------------

    private static Song song(String externalId, String title) {
        Song song = new Song();
        song.setExternalId(externalId);
        song.setTitle(title);
        song.setArtistName("Radiohead");
        return song;
    }

    private static Album album(String externalId, String title, Integer trackCount) {
        Album album = new Album();
        album.setExternalId(externalId);
        album.setTitle(title);
        album.setArtistName("Radiohead");
        album.setTrackCount(trackCount);
        return album;
    }

    private static final class FakeSource implements MusicSource {
        List<Song> songs = new ArrayList<>();
        List<Album> albums = new ArrayList<>();
        Item lookupResult;
        MusicSourceException failure;
        int calls;

        @Override
        public List<Song> searchSongs(String query, int limit) throws MusicSourceException {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return songs;
        }

        @Override
        public List<Album> searchAlbums(String query, int limit) throws MusicSourceException {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return albums;
        }

        @Override
        public Item lookup(ItemType type, String externalId) throws MusicSourceException {
            calls++;
            if (failure != null) {
                throw failure;
            }
            return lookupResult;
        }
    }

    /** In-memory items table keyed like the real unique key: type plus external ID. */
    private static final class FakeItemDAO extends ItemDAO {
        final Map<String, Item> rows = new LinkedHashMap<>();
        String lastLocalQuery;
        private long nextId = 1;

        <T extends Item> T add(T item) {
            item.setItemId(upsert(null, item));
            return item;
        }

        @Override
        public long upsert(Connection conn, Item item) {
            String key = item.getItemType().dbValue() + ":" + item.getExternalId();
            Item existing = rows.get(key);
            long id = existing == null ? nextId++ : existing.getItemId();
            rows.put(key, item);
            return id;
        }

        @Override
        public Optional<Item> findById(Connection conn, long itemId) {
            return rows.values().stream().filter(i -> i.getItemId() == itemId).findFirst();
        }

        @Override
        public List<Item> searchLocal(Connection conn, ItemType type, String query, int limit) {
            lastLocalQuery = query;
            return rows.values().stream().filter(i -> i.getItemType() == type).toList();
        }
    }
}
