package com.melo.search;

import static com.melo.search.SearchFakes.album;
import static com.melo.search.SearchFakes.song;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.model.Song;
import com.melo.music.MusicSourceException;
import com.melo.music.SearchField;
import com.melo.music.MusicSourceException.Reason;
import com.melo.search.SearchFakes.FakeItemDAO;
import com.melo.search.SearchFakes.FakeRankedEntryDAO;
import com.melo.search.SearchFakes.FakeSource;
import com.melo.search.SearchService.SearchResult;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Business rules only: MusicBrainz and the items table are in-memory fakes. */
class SearchServiceTest {

    private static final long USER = 42;

    private final FakeSource source = new FakeSource();
    private final FakeItemDAO dao = new FakeItemDAO();
    private final FakeRankedEntryDAO rankedEntryDAO = new FakeRankedEntryDAO();
    // Both fakes ignore the connection, and try-with-resources accepts null.
    private final SearchService service =
            new SearchService(source, new com.melo.db.Database() { @Override public java.sql.Connection connect() { return null; } }, dao, rankedEntryDAO);

    @Test
    @DisplayName("TC-11: a search returns songs and albums with title, artist, cover, and year")
    void searchReturnsSongsThenAlbumsWithTheirDetails() throws Exception {
        Song paranoid = song("s1", "Paranoid Android");
        paranoid.setReleaseYear(1997);
        paranoid.setAlbumArtUrl("https://coverartarchive.org/release-group/x/front-250");
        source.songs = List.of(paranoid);
        source.albums = List.of(album("a1", "OK Computer", null));

        SearchResult result = service.search(USER, "ok computer", null);

        assertEquals(List.of("song", "album"), result.items().stream().map(ItemJson::itemType).toList());
        ItemJson first = result.items().get(0);
        assertEquals("Paranoid Android", first.title());
        assertEquals("Radiohead", first.artist());
        assertEquals(Integer.valueOf(1997), first.releaseYear());
        assertEquals("https://coverartarchive.org/release-group/x/front-250", first.albumArtUrl());
        assertFalse(result.fromCache());
        assertNull(result.message());
    }

    @Test
    void aTypeLimitsTheSearchToSongsOrAlbums() throws Exception {
        source.albums = List.of(album("a1", "OK Computer", null));
        SearchResult result = service.search(USER, "ok computer", "ALBUM");
        assertEquals(List.of("album"), result.items().stream().map(ItemJson::itemType).toList());
        assertEquals(1, source.calls);
    }

    @Test
    @DisplayName("TC-12: results already in the user's list are marked Already ranked")
    void resultsInTheUsersListAreMarkedAlreadyRanked() throws Exception {
        long ranked = dao.add(song("s1", "Creep")).getItemId();
        rankedEntryDAO.rankedIds.add(ranked);
        source.songs = List.of(song("s1", "Creep"), song("s2", "Karma Police"));

        List<ItemJson> items = service.search(USER, "radiohead", "song").items();

        assertTrue(items.get(0).alreadyRanked());
        assertEquals(ranked, items.get(0).itemId());
        assertFalse(items.get(1).alreadyRanked());
    }

    @Test
    @DisplayName("TC-13: a search with no matches returns no items and no error")
    void noMatchesReturnsAnEmptyLiveResult() throws Exception {
        SearchResult result = service.search(USER, "zzqxjv", null);
        assertTrue(result.items().isEmpty());
        assertFalse(result.fromCache(), "the page shows 'No results found. Check your spelling.'");
        assertNull(result.message());
    }

    @Test
    @DisplayName("TC-14: searching the same item twice keeps one catalog row")
    void searchingTheSameItemAgainReusesItsRow() throws Exception {
        source.songs = List.of(song("s1", "Creep"));
        long first = service.search(USER, "creep", "song").items().get(0).itemId();
        source.songs = List.of(song("s1", "Creep"));
        long second = service.search(USER, "creep", "song").items().get(0).itemId();
        assertEquals(first, second);
        assertEquals(1, dao.rows.size());
    }

    @Test
    @DisplayName("TC-48: with the source down, saved matches are shown with a message")
    void sourceDownShowsSavedMatchesWithAMessage() throws Exception {
        dao.add(song("s1", "Creep"));
        source.songFailure = new MusicSourceException(Reason.RATE_LIMITED, "busy");
        source.albumFailure = new MusicSourceException(Reason.RATE_LIMITED, "busy");

        SearchResult result = service.search(USER, "creep", null);

        assertEquals(List.of("Creep"), result.items().stream().map(ItemJson::title).toList());
        assertTrue(result.fromCache());
        assertEquals(SearchService.CACHED_MESSAGE, result.message());
        assertEquals("creep", dao.lastLocalQuery);
    }

    @Test
    @DisplayName("TC-48: with the source down and nothing saved, the message says no results are available")
    void sourceDownWithNothingSavedSaysSo() throws Exception {
        source.songFailure = new MusicSourceException(Reason.UNAVAILABLE, "down");
        source.albumFailure = new MusicSourceException(Reason.UNAVAILABLE, "down");
        SearchResult result = service.search(USER, "creep", null);
        assertTrue(result.items().isEmpty());
        assertEquals(SearchService.NOTHING_CACHED_MESSAGE, result.message());
    }

    @Test
    void ifOnlyTheAlbumCallFailsSongsAreLiveAndAlbumsAreSaved() throws Exception {
        dao.add(album("a9", "OK Computer", 12));
        source.songs = List.of(song("s1", "Airbag"));
        source.albumFailure = new MusicSourceException(Reason.RATE_LIMITED, "busy");

        SearchResult result = service.search(USER, "ok computer", null);

        assertEquals(List.of("Airbag", "OK Computer"), result.items().stream().map(ItemJson::title).toList());
        assertTrue(result.fromCache());
        assertEquals(SearchService.CACHED_MESSAGE, result.message());
    }

    @Test
    void blankOrOverlongQueryIsRejectedBeforeCallingTheSource() {
        assertThrows(IllegalArgumentException.class, () -> service.search(USER, null, null));
        assertThrows(IllegalArgumentException.class, () -> service.search(USER, "   ", null));
        assertThrows(IllegalArgumentException.class, () -> service.search(USER, "x".repeat(101), null));
        assertEquals(0, source.calls);
    }

    @Test
    void queryIsTrimmedAndInnerSpacesCollapsed() {
        assertEquals("ok computer", SearchService.normalizeQuery("  ok \t  computer "));
    }

    @Test
    void typeMustBeSongOrAlbum() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.search(USER, "creep", "artist"));
        assertEquals("type must be song or album", e.getMessage());
    }

    @Test
    void itemPageFetchesAMissingTrackCountOnceAndSavesIt() throws Exception {
        long id = dao.add(album("a1", "OK Computer", null)).getItemId();
        source.lookupResults.put("a1", album("a1", "OK Computer", 12));

        ItemJson shown = service.getItem(USER, id).orElseThrow();
        assertEquals(Integer.valueOf(12), shown.trackCount());
        assertEquals(id, shown.itemId());

        service.getItem(USER, id);
        assertEquals(1, source.lookedUp.size(), "a saved track count is not fetched again");
    }

    @Test
    void itemPageShowsSavedDataWhenTheSourceFails() throws Exception {
        long id = dao.add(album("a1", "OK Computer", null)).getItemId();
        source.lookupFailure = new MusicSourceException(Reason.UNAVAILABLE, "down");
        ItemJson shown = service.getItem(USER, id).orElseThrow();
        assertEquals("OK Computer", shown.title());
        assertNull(shown.trackCount());
    }

    @Test
    void itemPageMarksAnItemTheUserAlreadyRanked() throws Exception {
        long id = dao.add(song("s1", "Creep")).getItemId();
        assertFalse(service.getItem(USER, id).orElseThrow().alreadyRanked());
        rankedEntryDAO.rankedIds.add(id);
        assertTrue(service.getItem(USER, id).orElseThrow().alreadyRanked());
        assertEquals(0, source.calls, "songs are served from the catalog");
    }

    @Test
    void unknownItemIsEmptyAndNonPositiveIdIsRejected() throws Exception {
        assertTrue(service.getItem(USER, 99).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.getItem(USER, 0));
    }

    @Test
    @DisplayName("Search by song matches song titles only")
    void searchBySongUsesTitlesAndSongsOnly() throws Exception {
        source.songs = List.of(song("s1", "Creep"));
        source.albums = List.of(album("a1", "Pablo Honey", null));

        SearchResult result = service.search(USER, "creep", null, "song");

        assertEquals(List.of("song"), result.items().stream().map(ItemJson::itemType).toList());
        assertEquals(SearchField.TITLE, source.lastSongField);
        assertNull(source.lastAlbumField);
    }

    @Test
    @DisplayName("Search by album matches album titles only")
    void searchByAlbumUsesTitlesAndAlbumsOnly() throws Exception {
        source.songs = List.of(song("s1", "Creep"));
        source.albums = List.of(album("a1", "Pablo Honey", null));

        SearchResult result = service.search(USER, "pablo", null, "album");

        assertEquals(List.of("album"), result.items().stream().map(ItemJson::itemType).toList());
        assertEquals(SearchField.TITLE, source.lastAlbumField);
        assertNull(source.lastSongField);
    }

    @Test
    @DisplayName("Search by artist returns songs and albums matched on artist name")
    void searchByArtistReturnsBothTypesMatchedOnArtist() throws Exception {
        source.songs = List.of(song("s1", "Creep"));
        source.albums = List.of(album("a1", "Pablo Honey", null));

        SearchResult result = service.search(USER, "radiohead", null, "ARTIST");

        assertEquals(List.of("song", "album"), result.items().stream().map(ItemJson::itemType).toList());
        assertEquals(SearchField.ARTIST, source.lastSongField);
        assertEquals(SearchField.ARTIST, source.lastAlbumField);
    }

    @Test
    @DisplayName("Saved results use the same search-by field when the music source is down")
    void savedResultsHonorSearchBy() throws Exception {
        source.songFailure = new MusicSourceException(Reason.UNAVAILABLE, "down");

        service.search(USER, "radiohead", null, "artist");

        assertEquals(SearchField.ARTIST, dao.lastLocalField);
    }

    @Test
    void anUnknownSearchByIsRejectedAndBlankKeepsTheOldBehavior() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> service.search(USER, "x", null, "label"));
        source.songs = List.of(song("s1", "Creep"));
        source.albums = List.of(album("a1", "Pablo Honey", null));
        assertEquals(2, service.search(USER, "creep", null, " ").items().size());
        assertEquals(SearchField.ANY, source.lastSongField);
    }
}
