# Member 7: Explore and Charts

Branch: `feature/7-explore-charts`. Review pair: Member 2.

## Files

| Path | Purpose |
|---|---|
| `src/main/java/com/melo/explore/ExploreServlet.java` | JSON endpoints below |
| `.../ExploreService.java` | `topItems`, `itemDetails`, `distribution`, `communityChart` |
| `.../ExploreDAO.java` | Aggregation SQL (privacy enforced in queries) |
| `.../ChartMath.java` | Chart score and band math (pure, unit tested) |
| `.../ChartCache.java` | 15-minute chart cache with `invalidateAll()` |
| `.../ChartRefreshJob.java` | 15-minute refresh job (`start()` / `stop()`) |
| `src/main/webapp/explore.html`, `community-chart.html` | Pages |
| `src/main/webapp/js/melo-charts.js` | Reusable rating chart and item stats |
| `src/main/webapp/js/explore.js`, `community-chart.js` | Page scripts |
| `src/main/webapp/css/explore.css` | Styles (uses Member 4's `css/melo.css` tokens) |
| `src/test/java/com/melo/explore/ChartMathTest.java` | TC-43, TC-44 |

## Endpoints

All require a logged-in session (401 otherwise) and use the `{ok, data}` / `{ok, error}` envelope.

```
GET api/explore?type=song|album&sort=users|average
GET api/explore/item?itemId=12
GET api/charts/distribution?itemId=12&scope=all|friends
GET api/charts/community?type=song|album&scope=all|friends
```

Example: `GET api/charts/distribution?itemId=12&scope=all`

```json
{"ok":true,"data":{"itemId":12,"scope":"all","bands":[0,0,0,0,0,0,0,2,0,1,1],"total":4}}
```

Example: `GET api/charts/community?type=song&scope=all`

```json
{"ok":true,"data":[{"itemId":7,"itemType":"song","title":"Example","artist":"Artist","releaseYear":2020,
 "albumArtUrl":"https://...","rankCount":42,"averageScore":8.4,"chartScore":7.91}]}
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

## Hooks for other members

- **Member 8**: call `ChartRefreshJob.start()` on startup and `ChartRefreshJob.stop()` on shutdown. Add `ranked_entries.score DECIMAL(3,1)` and an index on `(item_id, score)`. Confirm `com.melo.db.Database.getConnection()`.
- **Member 5**: call `ChartCache.invalidateAll()` after any privacy toggle, follow, or unfollow, so cached charts respect visibility immediately.
- **Member 1**: confirm session attribute name `userId`; swap the inline check for the shared filter.
- **Member 3**: re-ranking must refresh `ranked_entries.added_at` so the 30-day window counts it, and scores must be written with the entry.

## Semantics (agree at kickoff)

- 30-day window: `ranked_entries.added_at >= now - 30 days` (UTC).
- Explore: public users only; sorts by distinct users, or average position (ascending); max 50; songs and albums separate.
- Rating bars: 11 bands via `FLOOR(score)`; 10.0 is its own band; not limited to 30 days.
- Community chart: `(n * avg + 10 * m) / (n + 10)`, where `m` is the mean of all ratings in the same scope and window. `n = 0` returns `m`.
- Scope `all`: `users.is_public = 1`. Scope `friends`: users the viewer follows (own ratings excluded).
- Open question for Members 5 and 7: "reviews" currently means completed rankings, so each ranking counts as one rating.
