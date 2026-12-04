# Member 7: Explore and Charts

Branch: `feature/7-explore-charts`. Review pair: Member 2. Owns TC-40 through TC-44 and TC-54.

## Files

| Path | Purpose |
|---|---|
| `src/main/java/com/melo/explore/ExploreServlet.java` | JSON endpoints below |
| `.../ExploreService.java` | `topItems`, `itemDetails`, `distribution`, `communityChart` |
| `.../ExploreDAO.java` | Aggregation SQL (privacy enforced in queries) |
| `.../ChartMath.java` | Chart score and band math (pure, unit tested) |
| `.../ChartCache.java` | 15-minute chart cache with `invalidateAll()` |
| `.../ChartRefreshJob.java` | 15-minute refresh job (`start()` / `stop()`) |
| `.../Scope.java`, `ExploreItem.java` | `all`/`friends` scope and the JSON item shape |
| `src/main/webapp/explore.html`, `community-chart.html` | Pages (use `css/shared.css` and `js/navigation.js`) |
| `src/main/webapp/js/melo-charts.js` | Reusable rating chart and item stats (`window.MeloCharts`) |
| `src/main/webapp/js/explore.js`, `community-chart.js` | Page scripts |
| `src/main/webapp/css/explore.css` | Styles, namespaced `.explore-*`, `.chart-*`, `.rating-chart__*` |
| `src/test/java/com/melo/explore/ChartMathTest.java` | TC-43, TC-44 |

## Endpoints

All need a signed-in session (401 otherwise), return `application/json; charset=UTF-8`, the
`{ok, data}` / `{ok, error}` envelope, and `Cache-Control: no-store`. All are `GET`.

```
GET api/explore?type=song|album&sort=users|average
GET api/explore/item?itemId=12
GET api/charts/distribution?itemId=12&scope=all|friends
GET api/charts/community?type=song|album&scope=all|friends
```

```json
GET api/charts/distribution?itemId=12&scope=all
{"ok":true,"data":{"itemId":12,"scope":"all","bands":[0,0,0,0,0,0,0,2,0,1,1],"total":4}}

GET api/charts/community?type=song&scope=all
{"ok":true,"data":[{"itemId":7,"itemType":"song","title":"Example","artist":"Artist",
 "releaseYear":2020,"albumArtUrl":null,"rankCount":42,"averagePosition":null,
 "averageScore":8.4,"chartScore":7.91}]}

GET api/explore?type=song&sort=users
{"ok":true,"data":[{"itemId":7,"itemType":"song","title":"Example","artist":"Artist",
 "releaseYear":2020,"albumArtUrl":null,"rankCount":42,"averagePosition":3.2,
 "averageScore":null,"chartScore":null}]}

GET api/charts/distribution?scope=nobody          -> 400
{"ok":false,"error":{"code":"BAD_REQUEST","message":"itemId is required and must be a number"}}
```

## Embedding for Member 2 (item page)

```html
<link rel="stylesheet" href="css/explore.css">
<div id="item-stats"></div>
<div id="rating-chart"></div>
<script src="js/melo-charts.js"></script>
<script>
    MeloCharts.mountItemStats(document.getElementById('item-stats'), itemId);
    MeloCharts.mountRatingChart(document.getElementById('rating-chart'), itemId);
</script>
```

## Semantics (confirm at kickoff)

- **30-day window:** `ranked_entries.added_at >= now - 30 days` (UTC).
- **Average position:** the 1-based place in each user's list for that item type, via
  `ROW_NUMBER()`, so it is right whether positions are numbered per type or across both types.
- **Explore:** public users only; sort by distinct users, or by average position (lowest first);
  max 50; songs and albums separate. No usernames or timestamps in any response.
- **Rating bars:** 11 bands via `FLOOR(score)`; 10.0 is its own band; not limited to 30 days.
- **Community Chart:** `(n * avg + 10 * m) / (n + 10)`, where `m` is the mean of all ratings in the
  same scope and window. `n = 0` returns `m`. Public charts refresh every 15 minutes.
- **Scopes (design doc 3.2):** `all` = users with `is_public = 1`. `friends` = users the viewer
  follows, including private ones, because a follower may see a private list. This matches
  `VisibilityPolicy`'s outcome for followers. Aggregates do not use `VISIBLE_OWNER_SQL`, so the
  shared "All" chart is the same for every viewer and can be cached.
- **Reviews:** a review is a completed ranking, so each ranking counts as one rating (agreed
  with Member 5).

## Handoffs

- **Member 5:** in `VisibilityPolicy.visibilityChanged()`, replace the TODO with
  `com.melo.explore.ChartCache.invalidateAll();`. It already runs after every follow, unfollow,
  and privacy change.
- **Member 8:**
  - Add `ranked_entries.score DECIMAL(3,1)` and an index on `(item_id, score)`.
  - Call `ChartRefreshJob.start()` on startup and `ChartRefreshJob.stop()` on shutdown.
  - `ExploreDAO` uses `com.melo.social.ConnectionSource` for now. When `com.melo.db.Database`
    is merged, change the no-argument constructor in `ExploreDAO` (one line).
  - Add `TestDb` fixtures for scores if DB tests for the charts are wanted.
- **Member 3:** scores must be written with each entry, and re-ranking must refresh `added_at`
  so the 30-day window counts it.
- **Member 2:** embed the chart and stats on the item page with the snippet above. Explore links
  to `item.html?itemId=N`; tell me if the page name differs.
- **Member 4:** `navigation.js` already links Explore to `explore.html`. The Community Chart is
  reached from a link on the Explore page; add it to the navigation only if you want it there.
- **Member 1:** session attribute `userId` is read inline in `ExploreServlet` (same as
  `SocialHttp`). Swap it when the shared filter exists.

## Tests

```bash
mvn test
```

`ChartMathTest` covers TC-43 (chart score, ranking order) and TC-44 (bands, 10.0 boundary).
SQL tests against `melo_test` and the TC-54 timing test are still to do once the schema merges.
