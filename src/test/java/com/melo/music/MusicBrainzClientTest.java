package com.melo.music;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.model.Song;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Query building and response parsing are tested directly; HTTP handling is tested against a
 * local fake server so no test ever calls the real MusicBrainz.
 */
class MusicBrainzClientTest {

    private static final String GROUP_1 = "b1392450-e666-3926-a536-22c65f834433";
    private static final String GROUP_2 = "a0000000-0000-4000-8000-000000000002";
    private static final String GROUP_3 = "a0000000-0000-4000-8000-000000000003";
    private static final String RECORDING = "c0000000-0000-4000-8000-000000000001";
    private static final String USER_AGENT = "MeloTest/1.0 ( test@example.invalid )";

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    // ------------------------------------------------------------------ query building

    @Test
    void queryTermsAreLowercasedAndSymbolOnlyTermsDropped() {
        assertEquals(List.of("ok", "computer"), MusicBrainzClient.queryTerms("  OK   Computer & - "));
    }

    @Test
    void queryTermsKeepAtMostEightTerms() {
        assertEquals(8, MusicBrainzClient.queryTerms("a b c d e f g h i j").size());
    }

    @Test
    void blankOrMissingQueryHasNoTerms() {
        assertTrue(MusicBrainzClient.queryTerms(null).isEmpty());
        assertTrue(MusicBrainzClient.queryTerms("   ").isEmpty());
        assertTrue(MusicBrainzClient.queryTerms("& - !").isEmpty());
    }

    @Test
    void fieldQueryRequiresEveryTermAndBoostsTheExactPhrase() {
        String query = MusicBrainzClient.buildFieldQuery(List.of("ok", "computer"),
                new String[] {"releasegroup", "artist"}, new int[] {4, 2});
        assertEquals("(releasegroup:\"ok computer\"^4 OR artist:\"ok computer\"^2 OR "
                + "((releasegroup:ok OR artist:ok) AND (releasegroup:computer OR artist:computer)))", query);
    }

    @Test
    void albumQueryIsLimitedToAlbumsAndEps() {
        assertTrue(MusicBrainzClient.buildReleaseGroupQuery(List.of("ok"))
                .endsWith(" AND (primarytype:album OR primarytype:ep)"));
    }

    @Test
    void songQueryIsLimitedToOfficialReleases() {
        assertTrue(MusicBrainzClient.buildRecordingQuery(List.of("creep")).endsWith(" AND status:official"));
    }

    @Test
    void luceneSyntaxInUserInputIsEscaped() {
        assertEquals("ac\\/dc\\: \\\"live\\\" \\(remix\\)",
                MusicBrainzClient.escapeLucene("ac/dc: \"live\" (remix)"));
    }

    // ------------------------------------------------------------------ small helpers

    @Test
    void yearIsReadFromFullOrPartialDates() {
        assertEquals(Integer.valueOf(1997), MusicBrainzClient.parseYear("1997-05-21"));
        assertEquals(Integer.valueOf(1997), MusicBrainzClient.parseYear("1997-05"));
        assertEquals(Integer.valueOf(1997), MusicBrainzClient.parseYear("1997"));
    }

    @Test
    void missingOrMalformedDateHasNoYear() {
        assertNull(MusicBrainzClient.parseYear(null));
        assertNull(MusicBrainzClient.parseYear(""));
        assertNull(MusicBrainzClient.parseYear("97"));
        assertNull(MusicBrainzClient.parseYear("19x7-01-01"));
        assertNull(MusicBrainzClient.parseYear("0000"));
    }

    @Test
    void coverArtUrlIsTheLowercasedFront250Image() {
        assertEquals("https://coverartarchive.org/release-group/" + GROUP_1 + "/front-250",
                MusicBrainzClient.coverArtUrl("release-group", GROUP_1.toUpperCase(Locale.ROOT)));
    }

    @Test
    void coverArtUrlNeedsAValidId() {
        assertNull(MusicBrainzClient.coverArtUrl("release-group", null));
        assertNull(MusicBrainzClient.coverArtUrl("release-group", "not-an-id"));
        assertNull(MusicBrainzClient.coverArtUrl("release-group", "../" + GROUP_1));
    }

    @Test
    void artistCreditJoinsNamesWithJoinPhrases() {
        JsonObject recording = json("""
                {"artist-credit": [
                  {"name": "Lemaitre", "joinphrase": " & "},
                  {"name": "RebMoe", "joinphrase": ""}
                ]}""");
        assertEquals("Lemaitre & RebMoe", MusicBrainzClient.artistCredit(recording));
    }

    @Test
    void artistCreditFallsBackToTheArtistName() {
        assertEquals("Radiohead", MusicBrainzClient.artistCredit(json("""
                {"artist-credit": [{"artist": {"name": "Radiohead"}}]}""")));
        assertEquals("", MusicBrainzClient.artistCredit(json("{}")));
    }

    // ------------------------------------------------------------------ song parsing

    @Test
    void duplicateRecordingsMergeIntoTheOneOnTheMostReleases() {
        JsonObject body = json("""
                {"recordings": [
                  {"id": "r1", "title": "Creep", "artist-credit": [{"name": "Radiohead"}],
                   "releases": [{"id": "x1"}]},
                  {"id": "r2", "title": "Karma Police", "artist-credit": [{"name": "Radiohead"}],
                   "releases": [{"id": "x2"}]},
                  {"id": "r3", "title": "creep", "artist-credit": [{"name": "RADIOHEAD"}],
                   "releases": [{"id": "x3"}, {"id": "x4"}, {"id": "x5"}]}
                ]}""");
        List<Song> songs = MusicBrainzClient.parseRecordingSearch(body, 10);
        assertEquals(2, songs.size());
        assertEquals("r3", songs.get(0).getExternalId(), "merged result keeps the first position");
        assertEquals("Karma Police", songs.get(1).getTitle());
    }

    @Test
    void songSearchStopsAtTheLimitAndSkipsIncompleteEntries() {
        JsonObject body = json("""
                {"recordings": [
                  {"id": "", "title": "No id"},
                  {"id": "r1", "title": " "},
                  {"id": "r2", "title": "One"},
                  {"id": "r3", "title": "Two"},
                  {"id": "r4", "title": "Three"}
                ]}""");
        List<Song> songs = MusicBrainzClient.parseRecordingSearch(body, 2);
        assertEquals(List.of("One", "Two"), songs.stream().map(Song::getTitle).toList());
        assertEquals("Unknown artist", songs.get(0).getArtistName());
    }

    @Test
    void songTakesItsAlbumAndCoverFromTheOriginalStudioAlbum() {
        JsonObject recording = json("""
                {"id": "r1", "title": "Creep", "first-release-date": "1992-09-21",
                 "artist-credit": [{"name": "Radiohead"}],
                 "releases": [
                   {"id": "x1", "status": "Official", "date": "2008-06-02",
                    "release-group": {"id": "%s", "title": "The Best Of",
                                      "primary-type": "Album", "secondary-types": ["Compilation"]}},
                   {"id": "x2", "status": "Official", "date": "1993-02-22",
                    "release-group": {"id": "%s", "title": "Pablo Honey",
                                      "primary-type": "Album", "secondary-types": []}},
                   {"id": "x3", "status": "Official", "date": "1992-09-21",
                    "release-group": {"id": "%s", "title": "Creep", "primary-type": "Single"}}
                 ]}""".formatted(GROUP_1, GROUP_2, GROUP_3));
        Song song = MusicBrainzClient.toSong(recording);
        assertEquals("Pablo Honey", song.getAlbumTitle());
        assertEquals(MusicBrainzClient.coverArtUrl("release-group", GROUP_2), song.getAlbumArtUrl());
        assertEquals(Integer.valueOf(1992), song.getReleaseYear());
        assertEquals("Radiohead", song.getArtistName());
    }

    @Test
    void officialReleaseIsPreferredOverAnEarlierUnofficialOne() {
        JsonArray releases = json("""
                {"releases": [
                  {"id": "bootleg", "status": "Bootleg", "date": "1990",
                   "release-group": {"primary-type": "Album"}},
                  {"id": "single", "status": "Official", "date": "1995",
                   "release-group": {"primary-type": "Single"}}
                ]}""").getAsJsonArray("releases");
        assertEquals("single", MusicBrainzClient.bestRelease(releases).get("id").getAsString());
    }

    @Test
    void releasesWithoutADateSortLast() {
        JsonArray releases = json("""
                {"releases": [
                  {"id": "undated", "status": "Official", "release-group": {"primary-type": "Album"}},
                  {"id": "dated", "status": "Official", "date": "2001",
                   "release-group": {"primary-type": "Album"}}
                ]}""").getAsJsonArray("releases");
        assertEquals("dated", MusicBrainzClient.bestRelease(releases).get("id").getAsString());
    }

    @Test
    void songWithoutReleasesHasNoAlbumCoverOrYear() {
        Song song = MusicBrainzClient.toSong(json("""
                {"id": "r1", "title": "Demo", "releases": []}"""));
        assertNull(song.getAlbumTitle());
        assertNull(song.getAlbumArtUrl());
        assertNull(song.getReleaseYear());
        assertEquals("Unknown artist", song.getArtistName());
    }

    // ------------------------------------------------------------------ album parsing

    @Test
    void albumSearchKeepsOnlyAlbumsAndEps() {
        JsonObject body = json("""
                {"release-groups": [
                  {"id": "%s", "title": "OK Computer", "primary-type": "Album",
                   "first-release-date": "1997-05-21", "artist-credit": [{"name": "Radiohead"}]},
                  {"id": "%s", "title": "Creep", "primary-type": "Single"},
                  {"id": "%s", "title": "My Iron Lung", "primary-type": "EP"},
                  {"id": "", "title": "No id", "primary-type": "Album"},
                  {"id": "%s", "title": "", "primary-type": "Album"}
                ]}""".formatted(GROUP_1, GROUP_2, GROUP_3, GROUP_2));
        List<Album> albums = MusicBrainzClient.parseReleaseGroupSearch(body, 10);
        assertEquals(List.of("OK Computer", "My Iron Lung"), albums.stream().map(Album::getTitle).toList());
        Album first = albums.get(0);
        assertEquals(GROUP_1, first.getExternalId());
        assertEquals(Integer.valueOf(1997), first.getReleaseYear());
        assertEquals("Radiohead", first.getArtistName());
        assertNull(first.getTrackCount(), "search results do not include a track count");
    }

    @Test
    void albumTrackCountComesFromTheEarliestOfficialRelease() {
        JsonObject body = json("""
                {"releases": [
                  {"id": "reissue", "status": "Official", "date": "2009-03-24",
                   "media": [{"track-count": 12}, {"track-count": 20}],
                   "release-group": {"id": "%s", "title": "OK Computer",
                                     "first-release-date": "1997-05-21"}},
                  {"id": "promo", "status": "Promotion", "date": "1997-04-01",
                   "media": [{"track-count": 3}]},
                  {"id": "original", "status": "Official", "date": "1997-05-21",
                   "media": [{"track-count": 12}], "artist-credit": [{"name": "Radiohead"}]}
                ]}""".formatted(GROUP_1));
        Album album = MusicBrainzClient.parseAlbumBrowse(body, GROUP_1);
        assertEquals(Integer.valueOf(12), album.getTrackCount());
        assertEquals("OK Computer", album.getTitle());
        assertEquals("Radiohead", album.getArtistName());
        assertEquals(Integer.valueOf(1997), album.getReleaseYear());
        assertEquals(GROUP_1, album.getExternalId());
    }

    @Test
    void albumTrackCountAddsUpEveryDisc() {
        JsonObject body = json("""
                {"releases": [
                  {"id": "deluxe", "status": "Official", "date": "2000",
                   "media": [{"track-count": 10}, {"track-count": 8}],
                   "release-group": {"title": "Double"}}
                ]}""");
        assertEquals(Integer.valueOf(18), MusicBrainzClient.parseAlbumBrowse(body, GROUP_1).getTrackCount());
    }

    @Test
    void albumWithNoReleasesParsesAsNull() {
        assertNull(MusicBrainzClient.parseAlbumBrowse(json("{\"releases\": []}"), GROUP_1));
    }

    @Test
    void releaseGroupLookupGivesAnAlbumWithZeroTracks() {
        Album album = MusicBrainzClient.parseReleaseGroupLookup(json("""
                {"id": "%s", "title": "Unreleased", "primary-type": "Album"}""".formatted(GROUP_1)), GROUP_1);
        assertEquals(Integer.valueOf(0), album.getTrackCount());
        assertNull(MusicBrainzClient.parseReleaseGroupLookup(json("{\"title\": \"\"}"), GROUP_1));
    }

    // ------------------------------------------------------------------ requests that must not be sent

    /** Port 9 is never contacted: these tests check that no request is sent at all. */
    private static MusicBrainzClient offlineClient(RateLimiter limiter) {
        return new MusicBrainzClient("http://127.0.0.1:9/ws/2/", USER_AGENT, limiter,
                Duration.ZERO, Duration.ofSeconds(1));
    }

    @Test
    void invalidIdIsNotLookedUp() throws MusicSourceException {
        RateLimiter limiter = new RateLimiter(Duration.ofSeconds(10));
        MusicBrainzClient client = offlineClient(limiter);
        assertNull(client.lookup(ItemType.SONG, "not-an-id"));
        assertNull(client.lookup(null, GROUP_1));
        assertTrue(limiter.tryAcquire(), "no request should have used the rate limit");
    }

    @Test
    void blankSearchSendsNoRequest() throws MusicSourceException {
        RateLimiter limiter = new RateLimiter(Duration.ofSeconds(10));
        MusicBrainzClient client = offlineClient(limiter);
        assertTrue(client.searchSongs(" & ", 10).isEmpty());
        assertTrue(client.searchAlbums("", 10).isEmpty());
        assertTrue(client.searchSongs("creep", 0).isEmpty());
        assertTrue(limiter.tryAcquire(), "no request should have used the rate limit");
    }

    @Test
    void busyRateLimitFailsFastWithoutCallingMusicBrainz() {
        RateLimiter limiter = new RateLimiter(Duration.ofSeconds(10));
        assertTrue(limiter.tryAcquire());
        MusicSourceException e = assertThrows(MusicSourceException.class,
                () -> offlineClient(limiter).searchSongs("creep", 5));
        assertTrue(e.isRateLimited());
    }

    // ------------------------------------------------------------------ HTTP handling

    @Nested
    class AgainstAFakeServer {

        private HttpServer server;
        private volatile int status = 200;
        private volatile String responseBody = "{}";
        private final AtomicReference<String> userAgent = new AtomicReference<>();
        private final AtomicReference<String> requestPath = new AtomicReference<>();
        private final AtomicReference<String> rawQuery = new AtomicReference<>();

        @BeforeEach
        void startServer() throws IOException {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/ws/2/", exchange -> {
                userAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
                requestPath.set(exchange.getRequestURI().getPath());
                rawQuery.set(exchange.getRequestURI().getRawQuery());
                byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            });
            server.start();
        }

        @AfterEach
        void stopServer() {
            server.stop(0);
        }

        /** Base URL without a trailing slash, to check the client adds one. */
        private MusicBrainzClient client() {
            return new MusicBrainzClient("http://127.0.0.1:" + server.getAddress().getPort() + "/ws/2",
                    USER_AGENT, new RateLimiter(Duration.ofMillis(1)), Duration.ofSeconds(1),
                    Duration.ofSeconds(3));
        }

        @Test
        void searchSendsTheUserAgentAndAsksForJson() throws MusicSourceException {
            responseBody = """
                    {"recordings": [{"id": "r1", "title": "Creep", "artist-credit": [{"name": "Radiohead"}]}]}""";
            List<Song> songs = client().searchSongs("Creep", 5);
            assertEquals("Creep", songs.get(0).getTitle());
            assertEquals(USER_AGENT, userAgent.get());
            assertEquals("/ws/2/recording", requestPath.get());
            assertTrue(rawQuery.get().startsWith("fmt=json&query="), rawQuery.get());
        }

        @Test
        void http503IsReportedAsRateLimited() {
            status = 503;
            responseBody = "{\"error\": \"rate limited\"}";
            MusicSourceException e = assertThrows(MusicSourceException.class,
                    () -> client().searchAlbums("ok computer", 5));
            assertTrue(e.isRateLimited());
        }

        @Test
        void serverErrorIsReportedAsUnavailable() {
            status = 500;
            responseBody = "{\"error\": \"oops\"}";
            MusicSourceException e = assertThrows(MusicSourceException.class,
                    () -> client().searchSongs("creep", 5));
            assertEquals(MusicSourceException.Reason.UNAVAILABLE, e.getReason());
        }

        @Test
        void unreadableResponseIsReportedAsUnavailable() {
            responseBody = "<html>not json</html>";
            MusicSourceException e = assertThrows(MusicSourceException.class,
                    () -> client().searchSongs("creep", 5));
            assertEquals(MusicSourceException.Reason.UNAVAILABLE, e.getReason());
        }

        @Test
        void unknownIdLooksUpAsNull() throws MusicSourceException {
            status = 404;
            responseBody = "{\"error\": \"Not Found\"}";
            assertNull(client().lookup(ItemType.SONG, RECORDING));
        }

        @Test
        void songLookupKeepsTheRequestedIdEvenIfMusicBrainzMergedIt() throws MusicSourceException {
            responseBody = """
                    {"id": "c0000000-0000-4000-8000-000000000099", "title": "Creep",
                     "artist-credit": [{"name": "Radiohead"}]}""";
            Item item = client().lookup(ItemType.SONG, RECORDING);
            assertEquals(ItemType.SONG, item.getItemType());
            assertEquals(RECORDING, item.getExternalId());
            assertEquals("/ws/2/recording/" + RECORDING, requestPath.get());
        }

        @Test
        void albumLookupBrowsesTheReleasesOfTheGroup() throws MusicSourceException {
            responseBody = """
                    {"releases": [{"id": "x1", "status": "Official", "date": "1997-05-21",
                      "media": [{"track-count": 12}], "artist-credit": [{"name": "Radiohead"}],
                      "release-group": {"id": "%s", "title": "OK Computer"}}]}""".formatted(GROUP_1);
            Album album = (Album) client().lookup(ItemType.ALBUM, GROUP_1);
            assertEquals(Integer.valueOf(12), album.getTrackCount());
            assertEquals("/ws/2/release", requestPath.get());
            assertTrue(rawQuery.get().contains("release-group=" + GROUP_1), rawQuery.get());
        }
    }

    @Test
    void searchByFieldMatchesOnlyTheChosenField() {
        String songTitle = MusicBrainzClient.buildRecordingQuery(List.of("creep"), SearchField.TITLE);
        assertTrue(songTitle.contains("recording:"));
        assertFalse(songTitle.contains("artist:"));
        assertFalse(songTitle.contains("release:"));

        String songArtist = MusicBrainzClient.buildRecordingQuery(List.of("radiohead"), SearchField.ARTIST);
        assertTrue(songArtist.contains("artist:"));
        assertFalse(songArtist.contains("recording:"));
        assertTrue(songArtist.endsWith(" AND status:official"));

        String albumTitle = MusicBrainzClient.buildReleaseGroupQuery(List.of("ok"), SearchField.TITLE);
        assertTrue(albumTitle.contains("releasegroup:"));
        assertFalse(albumTitle.contains("artist:"));

        String albumArtist = MusicBrainzClient.buildReleaseGroupQuery(List.of("radiohead"), SearchField.ARTIST);
        assertTrue(albumArtist.contains("artist:"));
        assertFalse(albumArtist.contains("releasegroup:"));
    }
}
