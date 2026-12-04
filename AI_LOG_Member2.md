# AI Log: Member 2 (Music search and metadata)

Member: Daniela Banda-Hernandez (Member 2)
Tool: Claude Code (VS Code extension). Team rules for the AI are in `CLAUDE.md`.
Scope: only Member 2 files (`com.melo.model`, `com.melo.music`, and later `com.melo.search`).

---

## Session 1: 2026-12-02 to 2026-12-03

**Prompts:** not saved. Claude Code keeps no record between sessions, so this entry was
reconstructed in Session 2 from the files left on disk (last modified 2026-12-03 00:24 to 00:27).
Add the original prompts here if the course requires them.

**What the AI produced:**

| File | Purpose |
|---|---|
| `src/main/java/com/melo/model/ItemType.java` | `SONG` / `ALBUM` with DB and JSON value |
| `src/main/java/com/melo/model/Item.java` | Base class for a catalog item |
| `src/main/java/com/melo/model/Song.java` | Adds album title |
| `src/main/java/com/melo/model/Album.java` | Adds track count |
| `src/main/java/com/melo/music/MusicSource.java` | Interface for the music provider |
| `src/main/java/com/melo/music/MusicBrainzClient.java` | MusicBrainz search and lookup, Cover Art Archive URLs |
| `src/main/java/com/melo/music/RateLimiter.java` | Keeps Melo at 1 request per second to MusicBrainz |
| `src/main/java/com/melo/music/MusicSourceException.java` | Rate-limited vs. unavailable errors |

**Verification:** none recorded in Session 1. Session 2 compiled these files and tested them (below).

**Member 2 review notes:** _to be filled in by Daniela._

---

## Session 2: 2026-12-04

**Model:** Claude Opus 5.5

**Prompt (summary):** After merging `main` into my branch: continue the Member 2 work, scan the repo
for what teammates have built (acting only as Member 2), create this AI log, list what is needed to
continue, and explain why the credit balance is low.

**What the AI did:**

1. Read everything on `main` (Member 3's ranking logic, `pom.xml`, `CLAUDE.md`, Member 7's README)
   and the unmerged `surpreet-ranking-playlist` branch (ranking and playlist pages). Found that the
   ranking UI and Member 7 both expect item JSON fields named `artist` and `album`.
2. Wrote unit tests for the Session 1 code:
   - `src/test/java/com/melo/model/ItemTypeTest.java` (4 tests)
   - `src/test/java/com/melo/music/RateLimiterTest.java` (6 tests)
   - `src/test/java/com/melo/music/MusicBrainzClientTest.java` (34 tests; HTTP tests use a local
     fake server, so no test calls the real MusicBrainz)
3. Corrected a comment in `Item.java` that assumed ranking sessions store whole items
   (Member 3's `RankingSession` stores only item IDs).
4. Wrote `src/main/java/com/melo/music/README.md`: proposed endpoints, item JSON, a proposed
   `items` table for Member 8, and open questions for teammates.
5. Created this log.

**Verification:** Maven is not installed on this machine, so `mvn test` was not run. Instead the AI
compiled all main and test sources with `javac --release 17` against Gson 2.11.0 and ran them with
the JUnit 5.11.4 console launcher: **64 of 64 tests passed** (44 new Member 2 tests and Member 3's
20 tests).

**Not done (blocked):** `ItemDAO`, `SearchService`, `SearchServlet`, and the item page. They need
Member 8's `com.melo.db.Database` class and `items` table, which are not in the repo yet.

**Member 2 review notes:** _to be filled in by Daniela._

---

## Session 3: 2026-12-04

**Model:** Claude Opus 5.5

**Prompt (summary):** "I merged main again. Look for merge conflicts, and integrate my portion with
the teammates it belongs to."

**What the AI found:** no git conflicts (no conflict markers; Member 2 files were not yet committed).
Main now has Member 5 (profiles, follows, privacy) and Member 7 (Explore, charts). `CLAUDE.md` and
the root README were deleted on main. Overlaps with Member 2:
- Members 5 and 7 already query `items` with the design-doc columns, which match Member 2's names.
- Member 5's `ConnectionSource` is the team's stand-in for Member 8's database class, and Member 7
  uses it too. That removed the blocker from Session 2.
- Member 7's Explore page links to `item.html?itemId=N` and documents how to embed its charts there.
- Everyone's JSON uses `artist`, and the unmerged ranking page's search still uses sample data.

**What the AI did (only Member 2 files changed):**
1. Added `com.melo.search`: `ItemDAO` (upsert, find by ID, catalog search with escaped LIKE),
   `SearchService` (saves results so each has an `itemId`, falls back to the catalog when
   MusicBrainz is down, fetches a missing album track count once), `ItemJson` (API shape with
   teammates' field names), and `SearchServlet` (`GET api/search`, `GET api/search/item`, same
   envelope and 401 check as Member 7's servlet).
2. Added the item page: `item.html`, `js/item.js`, `css/item.css`. It uses Member 7's
   `MeloCharts.fetchJson`, `mountItemStats`, and `mountRatingChart`, plus Member 4's `shared.css`.
3. Tests: `SearchServiceTest` (12, with in-memory fakes), `ItemJsonTest` (3), `ItemDAOTest`
   (1 pure test, plus 3 SQL tests that run only against `melo_test`).
4. Moved the README to `src/main/java/com/melo/search/README.md`, with per-member handoffs:
   schema for Member 8, a search snippet for the ranking page, and notes for Members 1, 3, 4, 5, and 7.
   Teammates' files were not edited.

**Verification:** compiled the whole repo (all members) with `javac --release 17` against Gson 2.11.0
and the Jakarta Servlet 6.0 API, and ran every test with the JUnit 5.11.4 console launcher:
**108 passed, 0 failed, 35 skipped**. The skipped tests are database tests (32 of Member 5's and 3 of
`ItemDAOTest`) because no `melo_test` database was configured. The SQL and the item page have
not been run against a real database or in a browser yet.

**Member 2 review notes:** _to be filled in by Daniela._
