# Member 2: Music search and metadata

Owner: Daniela Banda (Member 2). Review pair: Member 7. Design doc: Task 2, the Task 6 item page,
Music Data Acquisition, sections 3.6, 5, and 7. Owns TC-11 to TC-14 and TC-47 to TC-51.

## Files

| Path | Purpose |
|---|---|
| `com/melo/model/` `ItemType`, `Item`, `Song`, `Album` | One row of `items` |
| `com/melo/music/MusicSource.java`, `MusicBrainzClient.java` | MusicBrainz search/lookup, Cover Art Archive URLs |
| `com/melo/music/RateLimiter.java`, `MusicSourceException.java` | 1 request/second for all of Melo; busy vs. down |
| `com/melo/search/SearchService.java` | Search with fallback, "Already ranked", item details |
| `com/melo/search/SearchServlet.java`, `ItemServlet.java`, `SearchHttp.java` | Endpoints below, shared envelope |
| `com/melo/search/ItemDAO.java` | Items table SQL |
| `com/melo/ranking/RankedEntryDAO.java` | Read-only ranked-entry lookup for "Already ranked" marks |
| `com/melo/search/ItemJson.java` | API shape of one item |
| `com/melo/search/MetadataRefreshJob.java` | Refreshes items older than 30 days every 6 hours |
| `webapp/js/melo-search.js`, `css/search.css` | Search component that Member 4 embeds |
| `webapp/item.html`, `js/item.js`, `css/item.css` | Item page |

## Endpoints

Both need a session (401 otherwise) and use the shared envelope.

```
GET api/search?q=ok+computer              -> up to 10 songs, then up to 10 albums
GET api/search?q=ok+computer&type=album   -> one type only
GET api/item?itemId=12                    -> one item
```

```json
GET api/search?q=creep
{"ok":true,"data":{"fromCache":false,"message":null,"items":[
 {"itemId":7,"itemType":"song","title":"Creep","artist":"Radiohead","album":"Pablo Honey",
  "releaseYear":1992,"albumArtUrl":"https://coverartarchive.org/release-group/<mbid>/front-250",
  "trackCount":null,"alreadyRanked":true}]}}

MusicBrainz down, saved matches exist:
{"ok":true,"data":{"fromCache":true,"message":"Music search is unavailable right now, so these are saved results.","items":[...]}}

MusicBrainz down, nothing saved:
{"ok":true,"data":{"fromCache":true,"message":"Music search is unavailable right now and no saved results match. Please try again later.","items":[]}}

GET api/item?itemId=12
{"ok":true,"data":{"itemId":12,"itemType":"album","title":"OK Computer","artist":"Radiohead",
 "album":null,"releaseYear":1997,"albumArtUrl":"https://...","trackCount":12,"alreadyRanked":false}}

GET api/search?q=          -> 400 "Enter a song, album, or artist to search for."
GET api/search?q=x&type=y  -> 400 "type must be song or album"
GET api/item?itemId=999999 -> 404 "Item not found."
```

Every live result is saved to `items` first, so it has an `itemId`, and searching it again reuses
the row (TC-14). An empty live result has no message; the component shows "No results found. Check
your spelling." (TC-13).

## For Member 4: search component and "Add to my list"

```html
<link rel="stylesheet" href="css/search.css">
<div id="music-search"></div>
<script src="js/melo-search.js"></script>
<script src="js/ranking.js"></script>
```

```javascript
const search = MeloSearch.mount(document.getElementById("music-search"), {
    onAdd: function (item) { startRanking(item, false); }   // your comparison flow
});
// After the ranking is saved:
search.markRanked(item.itemId);
```

The component handles the loading, empty, cached, and error states, the "Already ranked" marks, and
attribution. `item` has the fields shown above, which `ranking.js` already reads.

**Item page hand-off (agreed in Session 1):** "Add to my list" on `item.html` links to
`ranking.html?add={itemId}`. Please read that parameter on load, fetch the item with
`api/item?itemId=`, and start the add flow. If the user has already ranked it, the item page shows
"Already ranked" instead of the button.

## For Member 8: schema and job

- `items` as in the design (section 4, including `UNIQUE (item_type, external_id)`, which the upsert
  needs), plus two nullable columns for the class design's `Song` album title and `Album` track count:
  ```sql
  album_title VARCHAR(500) NULL,
  track_count INT NULL
  ```
  Member 5's `TestDb` needs no change. MySQL 8.0.19 or later (the upsert uses an `AS new` alias).
- Lifecycle listener: `MetadataRefreshJob.start()` on startup and `MetadataRefreshJob.stop()` on
  shutdown, next to `ChartRefreshJob`. First run 5 minutes after startup, then every 6 hours. It
  writes only to `items` and leaves every other MusicBrainz slot free for searches.
- When `com.melo.db.Database` merges, change the no-argument constructors of `SearchService` and
  `MetadataRefreshJob` (one line each). They use Member 5's `ConnectionSource` until then.
- Environment: `MELO_DB_URL`, `MELO_DB_USER`, `MELO_DB_PASSWORD`, `MELO_MB_USER_AGENT` (Deployment Step 5).

## Other handoffs

- **Member 3**: items from search are saved before a user adds them, so `startAdd` can take the
  `itemId`. Call `new ItemDAO().findById(conn, itemId)` to show a pair. `RankedEntryDAO` owns the
  read-only ranked-entry lookup used for "Already ranked" marks.
- **Member 7**: `item.html?itemId=N` mounts `MeloCharts.mountItemStats` (average position) and
  `mountRatingChart`. Explore and Community Chart links already point there.
- **Member 5 (optional)**: link profile and Compare rows to `item.html?itemId=N`.
- **Member 1**: `SearchHttp.sessionUserId` reads the `userId` session attribute; swap it for the
  shared filter when it exists.

## Tests

`mvn test`. Database tests run only when `MELO_DB_URL` names `melo_test` (Deployment Section 5); they
use random external IDs and delete only their own rows.

| Test case | Where |
|---|---|
| TC-11, TC-12, TC-13, TC-14, TC-48 | `SearchServiceTest` (TC-14 also in `ItemDAOTest`) |
| TC-47 | `RateLimiterTest` |
| TC-49 | `MetadataRefreshJobTest` (logic), `ItemDAOTest` (30-day SQL) |
| TC-50 attribution | Manual: `item.html` and the search component show it |
| TC-51 refresh while ranking | Stress test once Member 3's `RankingService` exists: pairs are in-memory and the job writes only `items` |

## Not verified yet

The SQL has not run against MySQL, and the pages have not been opened in a browser: there is no
`melo_test` database or Tomcat on this machine yet. `shared.css` and `navigation.js` exist only on
Member 4's branch, so the item page is unstyled until that merges.
