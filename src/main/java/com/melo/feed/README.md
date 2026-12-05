# Member 6: Live Feed and Taste Matching

Review pair: Member 8. Owns TC-35 to TC-38 and TC-53.

## Files

| Path | Purpose |
|---|---|
| `src/main/java/com/melo/feed/RankEvent.java`, `RankEventType.java` | One ranking change to record (add, move, remove) with its position rules |
| `.../RankEventDAO.java` | `insert` for the ranking transaction; the Following / For You feed reads |
| `.../FeedService.java`, `FeedServlet.java` | Paging logic and the `api/feed/*` endpoints |
| `.../FeedRules.java` | Pure rules for `limit`, `before`, `after` |
| `.../FeedModels.java` | JSON shapes |
| `.../FeedHttp.java`, `FeedException.java` | Session check, JSON envelope, user-safe errors |
| `.../TasteMatchDAO.java`, `TasteMatchJob.java` | The match calculation and the 6-hour job |
| `src/main/webapp/js/feed.js`, `css/feed.css` | Tabs, list, banner, polling (mounts into `#feed-root`) |
| `docs/feed-schema-proposal.sql` | `rank_events` and `taste_matches` tables and indexes for Member 8 |
| `src/test/java/com/melo/feed/*Test.java` | Unit tests plus `melo_test` database tests |

## Endpoints

All need a signed-in session (401 otherwise), are read-only `GET`s, return
`application/json; charset=UTF-8` in the `{ok, data}` / `{ok, error}` envelope, and send
`Cache-Control: no-store`.

```
GET api/feed/following?limit=50&before=123    older events (limit and before optional)
GET api/feed/following?after=456              events newer than 456 (polling)
GET api/feed/foryou?limit=50&before=123       same, for users with similar taste
```

- Newest first, at most 50 per page (`limit` above 50 is clamped; below 1 is `400`).
- `before` and `after` are event IDs. Giving both is `400`. A page of older events carries
  `nextCursor` (pass it as `before`) until the end, then `null`.
- A poll (`after`) returns the **oldest** events above the cursor, so it never leaves a gap.
  `hasMore` says more newer events are waiting; the script keeps polling from the newest it has.

```json
GET api/feed/following?limit=2
{"ok":true,"data":{"events":[
  {"eventId":12,"type":"remove","createdAt":"2026-12-04T19:22:00.000Z",
   "user":{"userId":2,"username":"john"},
   "item":{"itemId":5,"itemType":"song","title":"Karma Police","artist":"Radiohead",
           "releaseYear":1997,"albumArtUrl":null},
   "oldRank":3,"newRank":null},
  {"eventId":11,"type":"move","createdAt":"2026-12-04T19:21:00.000Z",
   "user":{"userId":2,"username":"john"},
   "item":{"itemId":5,"itemType":"song","title":"Karma Police","artist":"Radiohead",
           "releaseYear":1997,"albumArtUrl":null},
   "oldRank":4,"newRank":3}],
 "nextCursor":11,"hasMore":true}}

GET api/feed/following?after=12          nothing new
{"ok":true,"data":{"events":[],"nextCursor":null,"hasMore":false}}

GET api/feed/following?before=abc        -> 400
{"ok":false,"error":{"code":"BAD_REQUEST","message":"before must be a positive event ID."}}

GET api/feed/following?before=5&after=9  -> 400
{"ok":false,"error":{"code":"BAD_REQUEST","message":"Use either before or after, not both."}}
```

`oldRank` and `newRank` are 1-based places within the item's type list. An add has no `oldRank`;
a **remove has no `newRank`** (the feed never invents one). `item` is `null` only if the catalog
row is gone; the page then says "an item that is no longer available".

## Privacy

Both feeds join the event owner as `users u` and apply `VisibilityPolicy.VISIBLE_OWNER_SQL`
(Member 5's shared rule), so a followers-only user's activity reaches only the owner and their
followers. A taste match only says "similar taste"; it never widens who can see someone's events.
Your own events are not in your feeds.

## Taste matches

`TasteMatchJob` runs every 6 hours (first run 1 minute after startup). In one transaction it
deletes all rows in `taste_matches` and rebuilds them: two users match when they both put **at
least three of the same items** in the Liked tier. Songs and albums count together. Each match is
stored once per direction. A failed run rolls back and leaves the old matches in place.

## Handoffs: one spot per teammate

- **Member 3 (ranking)**: write the event in the same transaction as the list change:
  ```java
  RankEventDAO events = new RankEventDAO();
  events.insert(conn, RankEvent.added(userId, itemId, newPlace));
  events.insert(conn, RankEvent.moved(userId, itemId, oldPlace, newPlace));
  events.insert(conn, RankEvent.removed(userId, itemId, oldPlace));
  ```
  Places are the 1-based place within that type's list, as a profile shows it. `insert` throws
  `IllegalArgumentException` for an impossible event (for example a remove with a new place).
  Replace the `TODO(Member 6)` in `RankedEntryDAO` once the writes exist.
- **Member 5 (social)**: `friends.html` now loads `css/feed.css` and `js/feed.js` (three lines,
  where your `TODO(Member 6)` pointed). `feed.js` uses `window.MeloSocial` from `social-api.js`
  (`get`, `el`, `showStatus`, `coverImage`, `profileLink`), so keep those names.
- **Member 8 (database)**
  - Merge `docs/feed-schema-proposal.sql` into `schema.sql`, matching the id column types, and add
    `ranked_entries (item_id, tier, user_id)`. The feed query relies on
    `rank_events (user_id, event_id)` to load fast for 100 followed accounts.
  - `TasteMatchDAO` assumes `ranked_entries.tier` holds `LIKED`, `OKAY`, or `DISLIKED`.
  - Startup wiring: `TasteMatchJob.start()` on startup, `TasteMatchJob.stop()` on shutdown.
  - `FeedServlet.init()` and `TasteMatchJob()` use `ConnectionSource.fromEnvironment()`; switch both
    to the shared helper. The `FeedHttp` envelope writers can move to `com.melo.util` too.
  - `FeedTestDb` inserts `ranked_entries.tier` and `score`; adjust if `schema.sql` differs.
- **Member 1 (accounts)**: `FeedHttp.sessionUserId` reads the `userId` session attribute; swap it
  for the shared auth helper if you add one.
- **Member 4 (shared UI)**: `feed.css` uses `--primary`, `--surface`, `--surface-hover`, `--text`,
  `--muted`, `--border` with the same fallbacks as `social.css`. Nothing in `shared.css` changes.

## Tests

```bash
mvn test
```

Database tests run only when `MELO_DB_URL` points at `melo_test` (they skip otherwise, so they can
never touch `melo`); see `src/main/java/com/melo/social/README.md` for the variables.

| Behavior | Where |
|---|---|
| Event shapes and position rules (add / move / remove) | `RankEventTest` |
| Limit clamped to 50, cursor validation, `before` + `after` rejected | `FeedRulesTest` |
| Page size, cursor paging without repeats, poll without gaps, empty feed | `FeedServiceTest` |
| JSON fields, null `newRank` on remove, null `item`, empty page | `FeedJsonTest` |
| Following / For You results, visibility, rollback, no repeats, 100 followed accounts under 2 s | `RankEventDAOTest` (database) |
| Three-shared-Liked threshold, Liked tier only, replace on refresh | `TasteMatchDAOTest` (database) |

The test plan pages (TC-35 to TC-38, TC-53) were not available when these were written, so the
tests are named for behavior. Map them to TC IDs once the plan is at hand.

## Assumptions and open questions

1. **Schema (Member 8):** table and column names follow `docs/feed-schema-proposal.sql`; there is
   no `schema.sql` in the repository yet.
2. **Liked** means `ranked_entries.tier = 'LIKED'`, songs and albums together toward the three.
3. **For You** is the viewer's taste matches, including users they already follow. Say if the
   team wants followed users left out.
4. **Polling:** 30 s, paused while the tab is hidden, with an immediate poll when it returns. New
   events wait behind a banner and are inserted only when it is clicked; the page does not scroll.
5. **Attribution:** the feed shows its own MusicBrainz / Cover Art Archive line, because it shows
   cover art on a page that does not otherwise credit them.
