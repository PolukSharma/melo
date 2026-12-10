package com.melo.music;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.model.Song;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * MusicSource backed by the MusicBrainz Web Service v2, with cover images from the
 * Cover Art Archive.
 *
 * Songs are MusicBrainz recordings and albums are release groups whose primary type is Album or
 * EP. Every request goes through the shared RateLimiter (1 request per second) and sends the
 * User-Agent from the MELO_MB_USER_AGENT environment variable, as MusicBrainz requires.
 * Cover images are not downloaded or stored; only their Cover Art Archive URLs are saved.
 */
public class MusicBrainzClient implements MusicSource {

    private static final Logger LOG = Logger.getLogger(MusicBrainzClient.class.getName());

    public static final String DEFAULT_BASE_URL = "https://musicbrainz.org/ws/2/";
    public static final String COVER_ART_BASE_URL = "https://coverartarchive.org/";
    public static final String USER_AGENT_ENV = "MELO_MB_USER_AGENT";
    static final String FALLBACK_USER_AGENT = "Melo/1.0 ( https://github.com/PolukSharma/melo )";

    /** How long a request may wait for the rate limiter before giving up (search makes 2 calls). */
    static final Duration DEFAULT_ACQUIRE_TIMEOUT = Duration.ofSeconds(2);
    static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(6);

    private static final int MAX_QUERY_TERMS = 8;
    private static final int MIN_RECORDING_FETCH = 25;
    private static final int MAX_FETCH = 100;
    private static final Pattern MBID =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final String LUCENE_SPECIAL = "+-&|!(){}[]^\"~*?:\\/";

    private final HttpClient http;
    private final String baseUrl;
    private final String userAgent;
    private final RateLimiter rateLimiter;
    private final Duration acquireTimeout;
    private final Duration requestTimeout;

    /** Lazily created so the environment is read only when MusicBrainz is first used. */
    private static final class DefaultHolder {
        static final MusicBrainzClient INSTANCE = createDefault();
    }

    /**
     * The application-wide client. Search, item pages, and the refresh job all use this one
     * instance so they share a single rate limiter.
     */
    public static MusicBrainzClient getDefault() {
        return DefaultHolder.INSTANCE;
    }

    private static MusicBrainzClient createDefault() {
        String userAgent = System.getenv(USER_AGENT_ENV);
        if (userAgent == null || userAgent.isBlank()) {
            LOG.warning(USER_AGENT_ENV + " is not set; MusicBrainz may throttle requests that have no "
                    + "contact email. Using the default User-Agent instead.");
            userAgent = FALLBACK_USER_AGENT;
        }
        return new MusicBrainzClient(DEFAULT_BASE_URL, userAgent.trim(), RateLimiter.onePerSecond(),
                DEFAULT_ACQUIRE_TIMEOUT, DEFAULT_REQUEST_TIMEOUT);
    }

    public MusicBrainzClient(String baseUrl, String userAgent, RateLimiter rateLimiter,
                             Duration acquireTimeout, Duration requestTimeout) {
        if (baseUrl == null || userAgent == null || rateLimiter == null
                || acquireTimeout == null || requestTimeout == null) {
            throw new IllegalArgumentException("all MusicBrainzClient settings are required");
        }
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl : baseUrl + "/";
        this.userAgent = userAgent;
        this.rateLimiter = rateLimiter;
        this.acquireTimeout = acquireTimeout;
        this.requestTimeout = requestTimeout;
        Duration connectTimeout = requestTimeout.compareTo(Duration.ofSeconds(4)) < 0
                ? requestTimeout : Duration.ofSeconds(4);
        this.http = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    // ------------------------------------------------------------------ MusicSource

    @Override
    public List<Song> searchSongs(String query, int limit) throws MusicSourceException {
        return searchSongs(query, limit, SearchField.ANY);
    }

    @Override
    public List<Song> searchSongs(String query, int limit, SearchField field) throws MusicSourceException {
        List<String> terms = queryTerms(query);
        if (terms.isEmpty() || limit <= 0) {
            return new ArrayList<>();
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("query", buildRecordingQuery(terms, field));
        params.put("limit", String.valueOf(Math.min(MAX_FETCH, Math.max(limit * 2, MIN_RECORDING_FETCH))));
        JsonObject body = get("recording", params);
        if (body == null) {
            return new ArrayList<>();
        }
        return parseRecordingSearch(body, limit);
    }

    @Override
    public List<Album> searchAlbums(String query, int limit) throws MusicSourceException {
        return searchAlbums(query, limit, SearchField.ANY);
    }

    @Override
    public List<Album> searchAlbums(String query, int limit, SearchField field) throws MusicSourceException {
        List<String> terms = queryTerms(query);
        if (terms.isEmpty() || limit <= 0) {
            return new ArrayList<>();
        }
        Map<String, String> params = new LinkedHashMap<>();
        params.put("query", buildReleaseGroupQuery(terms, field));
        params.put("limit", String.valueOf(Math.min(MAX_FETCH, limit)));
        JsonObject body = get("release-group", params);
        if (body == null) {
            return new ArrayList<>();
        }
        return parseReleaseGroupSearch(body, limit);
    }

    @Override
    public Item lookup(ItemType type, String externalId) throws MusicSourceException {
        if (type == null || externalId == null || !MBID.matcher(externalId).matches()) {
            return null;
        }
        if (type == ItemType.SONG) {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("inc", "artist-credits releases release-groups");
            JsonObject recording = get("recording/" + externalId, params);
            if (recording == null || isBlank(string(recording, "id")) || isBlank(string(recording, "title"))) {
                return null;
            }
            Song song = toSong(recording);
            song.setExternalId(externalId);
            return song;
        }

        // Album: one browse request returns the group's releases with their track lists.
        Map<String, String> params = new LinkedHashMap<>();
        params.put("release-group", externalId);
        params.put("inc", "media artist-credits release-groups");
        params.put("limit", String.valueOf(MAX_FETCH));
        JsonObject browse = get("release", params);
        if (browse == null) {
            return null;
        }
        Album album = parseAlbumBrowse(browse, externalId);
        if (album != null) {
            return album;
        }
        // A release group with no releases: fall back to the group itself (no track count).
        Map<String, String> groupParams = new LinkedHashMap<>();
        groupParams.put("inc", "artist-credits");
        JsonObject group = get("release-group/" + externalId, groupParams);
        return group == null ? null : parseReleaseGroupLookup(group, externalId);
    }

    // ------------------------------------------------------------------ HTTP

    /**
     * Sends one rate-limited GET request.
     *
     * @return the parsed JSON body, or null for 400 (bad query/ID) and 404 (not found)
     */
    private JsonObject get(String path, Map<String, String> params) throws MusicSourceException {
        if (!rateLimiter.tryAcquire(acquireTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
            throw new MusicSourceException(MusicSourceException.Reason.RATE_LIMITED,
                    "Melo's MusicBrainz request limit was reached");
        }
        HttpRequest request = HttpRequest.newBuilder(buildUri(path, params))
                .timeout(requestTimeout)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .GET()
                .build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new MusicSourceException(MusicSourceException.Reason.UNAVAILABLE,
                    "MusicBrainz did not respond in time", e);
        } catch (IOException e) {
            throw new MusicSourceException(MusicSourceException.Reason.UNAVAILABLE,
                    "Could not reach MusicBrainz", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MusicSourceException(MusicSourceException.Reason.UNAVAILABLE,
                    "Interrupted while calling MusicBrainz", e);
        }

        int status = response.statusCode();
        if (status == 200) {
            try {
                JsonElement root = JsonParser.parseString(response.body());
                if (root != null && root.isJsonObject()) {
                    return root.getAsJsonObject();
                }
            } catch (JsonParseException e) {
                throw new MusicSourceException(MusicSourceException.Reason.UNAVAILABLE,
                        "MusicBrainz sent a response Melo could not read", e);
            }
            throw new MusicSourceException(MusicSourceException.Reason.UNAVAILABLE,
                    "MusicBrainz sent a response Melo could not read");
        }
        if (status == 400 || status == 404) {
            if (status == 400) {
                LOG.log(Level.WARNING, "MusicBrainz rejected request {0}", request.uri());
            }
            return null;
        }
        if (status == 503 || status == 429) {
            // MusicBrainz answers 503 when its request limit is exceeded.
            throw new MusicSourceException(MusicSourceException.Reason.RATE_LIMITED,
                    "MusicBrainz request limit reached (HTTP " + status + ")");
        }
        throw new MusicSourceException(MusicSourceException.Reason.UNAVAILABLE,
                "MusicBrainz returned HTTP " + status);
    }

    private URI buildUri(String path, Map<String, String> params) {
        StringBuilder url = new StringBuilder(baseUrl).append(path).append("?fmt=json");
        for (Map.Entry<String, String> entry : params.entrySet()) {
            url.append('&').append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
        }
        return URI.create(url.toString());
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ query building

    /**
     * Splits a user query into lowercase search terms. Terms with no letters or digits
     * (such as "&" or "-") are dropped because they can never match.
     */
    static List<String> queryTerms(String query) {
        List<String> terms = new ArrayList<>();
        if (query == null) {
            return terms;
        }
        for (String raw : query.trim().split("\\s+")) {
            if (raw.codePoints().anyMatch(Character::isLetterOrDigit)) {
                terms.add(raw.toLowerCase(Locale.ROOT));
                if (terms.size() == MAX_QUERY_TERMS) {
                    break;
                }
            }
        }
        return terms;
    }

    /** Matches songs by title, artist, or album name; only songs with an official release. */
    static String buildRecordingQuery(List<String> terms) {
        return buildRecordingQuery(terms, SearchField.ANY);
    }

    /** As above, but TITLE matches only the song title and ARTIST only the artist name. */
    static String buildRecordingQuery(List<String> terms, SearchField field) {
        String[] fields = field == SearchField.TITLE ? new String[] {"recording"}
                : field == SearchField.ARTIST ? new String[] {"artist"}
                : new String[] {"recording", "artist", "release"};
        int[] boosts = field == SearchField.ANY ? new int[] {4, 2, 2} : new int[] {4};
        return buildFieldQuery(terms, fields, boosts) + " AND status:official";
    }

    /** Matches albums and EPs by title or artist. */
    static String buildReleaseGroupQuery(List<String> terms) {
        return buildReleaseGroupQuery(terms, SearchField.ANY);
    }

    /** As above, but TITLE matches only the album title and ARTIST only the artist name. */
    static String buildReleaseGroupQuery(List<String> terms, SearchField field) {
        String[] fields = field == SearchField.TITLE ? new String[] {"releasegroup"}
                : field == SearchField.ARTIST ? new String[] {"artist"}
                : new String[] {"releasegroup", "artist"};
        int[] boosts = field == SearchField.ANY ? new int[] {4, 2} : new int[] {4};
        return buildFieldQuery(terms, fields, boosts)
                + " AND (primarytype:album OR primarytype:ep)";
    }

    /**
     * Builds a Lucene query where every term must appear in at least one field, and an exact
     * phrase match in a field ranks higher. Example for "ok computer" on [releasegroup, artist]:
     * (releasegroup:"ok computer"^4 OR artist:"ok computer"^2 OR
     *  ((releasegroup:ok OR artist:ok) AND (releasegroup:computer OR artist:computer)))
     */
    static String buildFieldQuery(List<String> terms, String[] fields, int[] phraseBoosts) {
        String phrase = escapeLucene(String.join(" ", terms));
        StringBuilder q = new StringBuilder("(");
        for (int i = 0; i < fields.length; i++) {
            q.append(fields[i]).append(":\"").append(phrase).append("\"^").append(phraseBoosts[i]).append(" OR ");
        }
        q.append('(');
        for (int t = 0; t < terms.size(); t++) {
            if (t > 0) {
                q.append(" AND ");
            }
            String term = escapeLucene(terms.get(t));
            q.append('(');
            for (int i = 0; i < fields.length; i++) {
                if (i > 0) {
                    q.append(" OR ");
                }
                q.append(fields[i]).append(':').append(term);
            }
            q.append(')');
        }
        return q.append("))").toString();
    }

    static String escapeLucene(String text) {
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (LUCENE_SPECIAL.indexOf(c) >= 0) {
                out.append('\\');
            }
            out.append(c);
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ response parsing

    /**
     * Converts a recording search response into songs. MusicBrainz often has several recordings
     * with the same title and artist (remasters, duplicates); these are merged into one result
     * in the position of the first, represented by the recording that appears on the most
     * releases (usually the original).
     */
    static List<Song> parseRecordingSearch(JsonObject body, int limit) {
        Map<String, JsonObject> groups = new LinkedHashMap<>();
        for (JsonElement element : array(body, "recordings")) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject recording = element.getAsJsonObject();
            String title = string(recording, "title");
            if (isBlank(string(recording, "id")) || isBlank(title)) {
                continue;
            }
            String key = normalize(title) + '\u0000' + normalize(artistCredit(recording));
            JsonObject current = groups.get(key);
            if (current == null || array(recording, "releases").size() > array(current, "releases").size()) {
                groups.put(key, recording); // replacing an existing key keeps its original position
            }
        }
        List<Song> songs = new ArrayList<>();
        for (JsonObject recording : groups.values()) {
            if (songs.size() >= limit) {
                break;
            }
            songs.add(toSong(recording));
        }
        return songs;
    }

    /** Converts a release-group search response into albums, keeping only Albums and EPs. */
    static List<Album> parseReleaseGroupSearch(JsonObject body, int limit) {
        List<Album> albums = new ArrayList<>();
        for (JsonElement element : array(body, "release-groups")) {
            if (albums.size() >= limit) {
                break;
            }
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject group = element.getAsJsonObject();
            String id = string(group, "id");
            String type = string(group, "primary-type");
            if (isBlank(id) || isBlank(string(group, "title"))
                    || !("Album".equalsIgnoreCase(type) || "EP".equalsIgnoreCase(type))) {
                continue;
            }
            albums.add(toAlbum(group, id));
        }
        return albums;
    }

    /** Builds a Song from a recording object (search result or lookup). */
    static Song toSong(JsonObject recording) {
        Song song = new Song();
        song.setExternalId(string(recording, "id"));
        song.setTitle(string(recording, "title"));
        song.setArtistName(orUnknown(artistCredit(recording)));

        JsonObject release = bestRelease(array(recording, "releases"));
        Integer year = parseYear(string(recording, "first-release-date"));
        if (year == null && release != null) {
            year = parseYear(string(release, "date"));
        }
        song.setReleaseYear(year);

        if (release != null) {
            JsonObject group = object(release, "release-group");
            String albumTitle = group == null ? null : string(group, "title");
            song.setAlbumTitle(isBlank(albumTitle) ? string(release, "title") : albumTitle);
            String groupId = group == null ? null : string(group, "id");
            song.setAlbumArtUrl(isBlank(groupId)
                    ? coverArtUrl("release", string(release, "id"))
                    : coverArtUrl("release-group", groupId));
        }
        return song;
    }

    private static Album toAlbum(JsonObject group, String releaseGroupId) {
        Album album = new Album();
        album.setExternalId(releaseGroupId);
        album.setTitle(string(group, "title"));
        album.setArtistName(orUnknown(artistCredit(group)));
        album.setReleaseYear(parseYear(string(group, "first-release-date")));
        album.setAlbumArtUrl(coverArtUrl("release-group", releaseGroupId));
        return album;
    }

    /**
     * Builds an Album (with track count) from a "browse releases by release group" response.
     *
     * @return null if the response has no releases
     */
    static Album parseAlbumBrowse(JsonObject body, String releaseGroupId) {
        List<JsonObject> releases = new ArrayList<>();
        for (JsonElement element : array(body, "releases")) {
            if (element.isJsonObject()) {
                releases.add(element.getAsJsonObject());
            }
        }
        if (releases.isEmpty()) {
            return null;
        }
        // The earliest official release is treated as the original edition.
        releases.sort(Comparator
                .comparingInt((JsonObject r) -> "Official".equalsIgnoreCase(string(r, "status")) ? 0 : 1)
                .thenComparing(MusicBrainzClient::dateSortKey));
        JsonObject chosen = releases.get(0);

        JsonObject group = null;
        for (JsonObject release : releases) {
            group = object(release, "release-group");
            if (group != null) {
                break;
            }
        }

        Album album = new Album();
        album.setExternalId(releaseGroupId);
        String title = group == null ? null : string(group, "title");
        album.setTitle(isBlank(title) ? string(chosen, "title") : title);
        String artist = group == null ? "" : artistCredit(group);
        album.setArtistName(orUnknown(artist.isEmpty() ? artistCredit(chosen) : artist));
        Integer year = group == null ? null : parseYear(string(group, "first-release-date"));
        album.setReleaseYear(year != null ? year : parseYear(string(chosen, "date")));
        album.setAlbumArtUrl(coverArtUrl("release-group", releaseGroupId));

        int tracks = 0;
        for (JsonElement medium : array(chosen, "media")) {
            if (medium.isJsonObject()) {
                JsonElement count = medium.getAsJsonObject().get("track-count");
                if (count != null && count.isJsonPrimitive() && count.getAsJsonPrimitive().isNumber()) {
                    tracks += count.getAsInt();
                }
            }
        }
        album.setTrackCount(tracks);
        if (isBlank(album.getTitle())) {
            return null;
        }
        return album;
    }

    /** Builds an Album from a release-group lookup (used only when the group has no releases). */
    static Album parseReleaseGroupLookup(JsonObject group, String releaseGroupId) {
        if (isBlank(string(group, "title"))) {
            return null;
        }
        Album album = toAlbum(group, releaseGroupId);
        album.setTrackCount(0);
        return album;
    }

    /**
     * Picks the release that best represents where a song comes from: official before
     * unofficial; studio albums, then other albums, EPs, singles, everything else; then earliest.
     */
    static JsonObject bestRelease(JsonArray releases) {
        JsonObject best = null;
        int bestRank = Integer.MAX_VALUE;
        String bestDate = null;
        for (JsonElement element : releases) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject release = element.getAsJsonObject();
            int rank = releaseRank(release);
            String date = dateSortKey(release);
            if (best == null || rank < bestRank || (rank == bestRank && date.compareTo(bestDate) < 0)) {
                best = release;
                bestRank = rank;
                bestDate = date;
            }
        }
        return best;
    }

    private static int releaseRank(JsonObject release) {
        boolean official = "Official".equalsIgnoreCase(string(release, "status"));
        JsonObject group = object(release, "release-group");
        String primary = group == null ? null : string(group, "primary-type");
        boolean hasSecondary = group != null && array(group, "secondary-types").size() > 0;
        int typeRank;
        if ("Album".equalsIgnoreCase(primary)) {
            typeRank = hasSecondary ? 1 : 0;
        } else if ("EP".equalsIgnoreCase(primary)) {
            typeRank = 2;
        } else if ("Single".equalsIgnoreCase(primary)) {
            typeRank = 3;
        } else {
            typeRank = 4;
        }
        return (official ? 0 : 5) + typeRank;
    }

    /** Sort key for release dates: real dates ascending, missing dates last. */
    private static String dateSortKey(JsonObject release) {
        String date = string(release, "date");
        return isBlank(date) ? "￿" : date;
    }

    /** Joins an artist credit, e.g. "Lemaitre & RebMoe". Returns "" if there is none. */
    static String artistCredit(JsonObject entity) {
        StringBuilder name = new StringBuilder();
        for (JsonElement element : array(entity, "artist-credit")) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject credit = element.getAsJsonObject();
            String creditName = string(credit, "name");
            if (isBlank(creditName)) {
                JsonObject artist = object(credit, "artist");
                creditName = artist == null ? null : string(artist, "name");
            }
            if (creditName != null) {
                name.append(creditName);
            }
            String join = string(credit, "joinphrase");
            if (join != null) {
                name.append(join);
            }
        }
        return name.toString().trim();
    }

    /** Cover Art Archive front image (250px) for a release group or release, or null. */
    static String coverArtUrl(String entity, String mbid) {
        if (mbid == null || !MBID.matcher(mbid).matches()) {
            return null;
        }
        return COVER_ART_BASE_URL + entity + "/" + mbid.toLowerCase(Locale.ROOT) + "/front-250";
    }

    /** Year from a MusicBrainz date ("1997", "1997-05", or "1997-05-21"), or null. */
    static Integer parseYear(String date) {
        if (date == null || date.length() < 4) {
            return null;
        }
        for (int i = 0; i < 4; i++) {
            if (!Character.isDigit(date.charAt(i))) {
                return null;
            }
        }
        int year = Integer.parseInt(date.substring(0, 4));
        return year > 0 ? year : null;
    }

    private static String orUnknown(String artist) {
        return isBlank(artist) ? "Unknown artist" : artist;
    }

    private static String normalize(String text) {
        return text == null ? "" : text.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    private static JsonObject object(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static JsonArray array(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : new JsonArray();
    }
}
