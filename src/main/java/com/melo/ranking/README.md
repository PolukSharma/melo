# Ranking integration

RankingServlet exposes authenticated JSON under api/ranking. Every mutation verifies the existing
session CSRF token through AuthContext. The shared api.js client supplies it. The acting user always
comes from the session; no request-supplied userId is used.

## Endpoints

- GET api/ranking: {version, songs: [...], albums: [...]} for the signed-in user.
- POST api/ranking/start: {itemId, tier, rerank}. Tier accepts liked/okay/disliked (case insensitive).
- POST api/ranking/answer: {sessionId, step, choice}, with NEW / OTHER / TIE.
- POST api/ranking/skip: {sessionId, step}.
- POST api/ranking/cancel: {sessionId}.
- POST api/ranking/move: {itemId, position, version}. Position is 1-based within the item's type.
- POST api/ranking/remove: {itemId, version}.
- GET api/playlist: the first 50 songs from the same persisted list, through PlaylistService.

Responses use the existing {ok,data}/{ok,error} envelope. A comparison response includes sessionId,
step, finished, item, otherItem (when unfinished), comparisons and estimatedComparisons.
Unfinished comparisons are held in the HTTP session, expire after 15 minutes and are abandoned on
session loss/server restart. Starting another flow supersedes an abandoned one. No data is changed
until a flow finishes. The browser sends choices; the Java RankingSession determines insertion.

## DAO and transactions

RankedEntryDAO keeps the existing read queries and adds bound-parameter reads/writes for ranking
versions, complete type lists, positions, tiers, scores and tie tokens. RankingService owns the JDBC
connection and transaction. All connections come from Database directly; no pool or adapter is used.

On completion/move/remove the service locks the user's row, checks ranking_version, writes the
list and recalculated scores, inserts the RankEvent on the SAME connection, increments the version
and commits once. Failure rolls back. Chart caches are invalidated after commit. A stale flow or
reorder returns 409 instead of overwriting a different tab's update. Steps and flow IDs reject stale
or repeated comparison submissions. Events describe the explicitly edited item; shifted neighbors
do not create additional feed entries. Re-ranking creates a move event even when its position stays
the same, because its tier/score may change.

## Draft storage choices

Positions remain sequential and separate for songs/albums. Contiguous tied items share a nullable
tie_group_id token within that list. The token is not a foreign key; a representative item may be
removed without destroying a surviving tie. A comparison uses one representative per tie group.
Scores are recalculated across preference levels in each tier; every member of a tie gets the same
score. Moving an item breaks its own tie and snaps outside another tie group rather than splitting
that group. Cross-tier changes use Re-rank. Singleton tie tokens are cleaned up during scoring.

Tier enum names are stored uppercase; API display tiers are lowercase to match Surpreet's CSS.
Re-ranking refreshes added_at for the chart window. Plain reordering preserves it. These are draft
choices that can be revised together with the ranking author. Existing NULL-tier rows remain unrated
and can be re-ranked or removed; their ratings are not invented by a migration. New completions always
write a tier and score. TODO: backfill remaining legacy rows before making both columns NOT NULL.

## UI and tests

Surpreet's markup/renderers are retained. Search, comparison, reorder, remove and playlist loads use
real endpoints; sample IDs and localStorage persistence are removed. ranking.html?add=N supports the
existing item/search handoff. The shared menu is present on every signed-in page and uses the existing
auth client for logout. No frontend framework or build step is added.

RankingListsTest covers insertion boundaries, ties, tier boundaries, reranking and score updates.
RankingServiceTest covers ownership of the transaction, event failures, abandonment, stale versions,
repeated answers and removal. RankingDatabaseTest runs on the exact melo_test database and verifies
real SQL persistence, ties, version conflicts and rollback when event storage fails.
