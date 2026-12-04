# Member 2: Music search, item metadata, and item page

Review pair: Member 7. Owns `com.melo.model`, `com.melo.music`, `com.melo.search`, `item.html`.

## Files

| Path | Purpose |
|---|---|
| `com/melo/model/` `ItemType`, `Item`, `Song`, `Album` | One row of `items` |
| `com/melo/music/MusicBrainzClient.java` | MusicBrainz search/lookup, Cover Art Archive URLs |
| `com/melo/music/RateLimiter.java`, `MusicSource.java`, `MusicSourceException.java` | 1 request/second, provider interface, errors |
| `com/melo/search/SearchServlet.java` | Endpoints below |
| `com/melo/search/SearchService.java` | Saves results, falls back to the catalog, fills album track counts |
| `com/melo/search/ItemDAO.java` | `upsert`, `findById`, `searchLocal` (items table SQL) |
| `com/melo/search/ItemJson.java` | API shape of one item |
| `webapp/item.html`, `js/item.js`, `css/item.css` | Item page, embeds Member 7's stats and chart |
| `src/test/java/com/melo/{model,music,search}/` | 63 tests; 3 `ItemDAOTest` tests need `melo_test` |

## Endpoints

Both need a logged-in session (401 otherwise) and use the shared envelope.

```
GET api/search?q=ok+computer&type=song|album   -> up to 20 items, best match first
GET api/search/item?itemId=12                   -> one item
```

Every search result is saved to `items` first, so each one has an `itemId` ranking can use.
If MusicBrainz is busy or down, search returns matching items already in the catalog instead.

```json
GET api/search?q=creep&type=song
{"ok":true,"data":[{"itemId":7,"itemType":"song","title":"Creep","artist":"Radiohead",
 "album":"Pablo Honey","releaseYear":1992,
 "albumArtUrl":"https://coverartarchive.org/release-group/<mbid>/front-250","trackCount":null}]}

GET api/search/item?itemId=12
{"ok":true,"data":{"itemId":12,"itemType":"album","title":"OK Computer","artist":"Radiohead",
 "album":null,"releaseYear":1997,"albumArtUrl":"https://...","trackCount":12}}

GET api/search?q=&type=song           -> 400 {"code":"BAD_REQUEST","message":"Enter a song, album, or artist to search for."}
GET api/search?q=creep&type=artist    -> 400 "type must be song or album"
GET api/search/item?itemId=999999     -> 404 "Item not found."
MusicBrainz down, nothing cached      -> 500 "Music search is busy right now. Please try again in a moment."
```

Field names match Explore and profiles (`artist`, not `artistName`). Nulls are kept
(`serializeNulls`), as in Member 5's and Member 7's responses.

## Setup

- `MELO_DB_URL`, `MELO_DB_USER`, `MELO_DB_PASSWORD`: same as Member 5 (`ConnectionSource`).
- `MELO_MB_USER_AGENT`, for example `Melo/1.0 ( team-contact@example.com )`. MusicBrainz throttles
  clients with no contact.
- MySQL 8.0.19 or later (the upsert uses the `AS new` row alias).

## Handoffs

- **Member 8 (schema)**: `items` needs the design-doc columns plus two nullable ones and a unique
  key. The upsert depends on the unique key. Member 5's `TestDb` needs no change.
  ```sql
  CREATE TABLE items (
      item_id           BIGINT AUTO_INCREMENT PRIMARY KEY,
      item_type         ENUM('song', 'album') NOT NULL,
      external_id       VARCHAR(64) NOT NULL,
      title             VARCHAR(500) NOT NULL,
      artist_name       VARCHAR(500) NOT NULL,
      album_title       VARCHAR(500) NULL,
      release_year      SMALLINT NULL,
      album_art_url     VARCHAR(255) NULL,
      track_count       INT NULL,
      last_refreshed_at DATETIME NOT NULL,
      UNIQUE KEY uq_items_type_external (item_type, external_id)
  );
  ```
  When `com.melo.db.Database` merges, change the no-argument `SearchService()` constructor (one line),
  the same swap as `ExploreDAO` and `ConnectionSource.fromEnvironment()`.
- **Ranking page (`surpreet-ranking-playlist`)**: replace the `sampleMusic` filter in
  `searchMusic()` with the API. The result fields already match `displaySearchResults`. Search
  needs a type, so use the Songs/Albums filter. `releaseYear` can be null, so skip it in
  `details.textContent` when missing.
  ```javascript
  const response = await fetch("api/search?type=" + currentType + "&q=" + encodeURIComponent(query),
          { credentials: "same-origin" });
  if (response.status === 401) { window.location.href = "login.html"; return; }
  const body = await response.json();
  if (!body.ok) { message.textContent = body.error.message; return; }
  displaySearchResults(body.data);
  ```
- **Member 3 (ranking)**: items from search are already saved; `ranked_entries.item_id` can reference
  `items.item_id`. To show a pair, call `new ItemDAO().findById(conn, itemId)` with your own connection.
- **Member 7 (Explore)**: `item.html?itemId=N` exists and mounts `MeloCharts.mountItemStats` and
  `mountRatingChart`, and loads its data through `MeloCharts.fetchJson`. No overlap with
  `api/explore/item`: yours gives stats, mine gives metadata (album, track count).
- **Member 5 (profiles)**: optional: link ranked rows and Compare rows to `item.html?itemId=N`,
  as Explore does. `SearchService` reuses your `ConnectionSource` until Member 8's class merges.
- **Member 1 (auth)**: session attribute `userId` is read inline in `SearchServlet`; swap it for the
  shared filter when it exists.
- **Member 4 (shared UI)**: `item.html` uses `shared.css`, `navigation.js`, `.container`, `.panel`,
  and the attribution line. It is reached from links, so it needs no nav entry.

## Tests

`mvn test`. `ItemDAOTest` SQL tests run only when `MELO_DB_URL` names `melo_test`; they use random
external IDs and delete only their own rows.

## Open questions

1. TC-xx IDs for Member 2's tests (I do not have the test plan).
2. There is no 503 in the error-code list, so "MusicBrainz is down" is reported as `500 SERVER_ERROR`.
