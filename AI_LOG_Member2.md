# AI Log: Member 2 (Music search and metadata)

Member: Daniela Banda-Hernandez (Member 2)
Tool: Claude Code (VS Code extension), model Claude Opus 5.5 in every session.
Scope: only Member 2 files (`com.melo.model`, `com.melo.music`, `com.melo.search`, item and search UI).

Prompts are quoted from the saved Claude Code transcripts. The review notes record what was checked
in each session; Claude wrote them at Daniela's request on 2026-12-04.

---

## Session 1: 2026-12-02 (8:26 PM Pacific) to 2026-12-03

**Prompt (verbatim):**

> I need you to do the following: 1. See the Code Responsibilites Page and Look for my name 'Daniela
> Banda' and do that portion ONLY. It's the Music search and metadata row. Operate as if the other
> sections are already completed by my teamates. You are in your own branch for this and the repo
> currently DOES NOT have anything in it. ONLY create NECESSARY files, do NOT create any files that
> are redundant, or conflict with my teammates portions. 2. ive attached a pdf with the entire details
> and scope of the project, READ THROUGH ALL of it for context on what needs to be accomplished for
> this project in terms of my portion. 3. DO NOT push code to the branch, I will do that. 4. IF you
> are confused or not sure on how to proceed on certain portions, and a decision needs to be made,
> ASK ME. DO NOT guess or assume my answer or preference.

The session was long, so it was compacted once with `/compact`.

**Decisions Daniela made when Claude asked:**

| Question | Answer |
|---|---|
| How to reference teammates' shared code that didn't exist yet | Use proposed names (`com.melo.db.Database`, session `userId`), listed for later renaming |
| Searching songs and albums needs 2 MusicBrainz calls at 1 request/second | Wait for the 2nd call; if no slot, that half falls back to saved results with a message |
| Song album title and Album track count have no columns in the design's `items` table | Ask Member 8 to add both columns |
| How the "Add" buttons hand off to ranking (Members 3 and 4) | Search component calls an `onAdd(item)` callback; item page links to `ranking.html?add={itemId}` |
| How to mark "Already ranked" (Member 3's table) | Member 2's own read-only query on `ranked_entries` |
| Which release-group types count as albums | Albums and EPs |
| Where the item page gets average position and the chart | Empty slots filled by Member 7's script |
| How to test without Maven | Live MusicBrainz searches only, from a probe script kept outside the repo |

**What the AI produced:** `ItemType`, `Item`, `Song`, `Album` (`com.melo.model`) and `MusicSource`,
`MusicBrainzClient`, `RateLimiter`, `MusicSourceException` (`com.melo.music`).

**Review notes:** Session 1 tested parsing with live MusicBrainz searches, as Daniela chose. In
Session 2 all eight files compiled with `javac --release 17` against Gson 2.11.0, and 44 new unit
tests passed. One comment in `Item.java` assumed ranking sessions store whole items; Member 3's code
stores only IDs, so it was corrected in Session 2. The session did not write an AI log, so this
entry was added on 2026-12-04 from the transcript.

---

## Session 2: 2026-12-04

**Prompt (verbatim):** "I merged main into my branch, can u continue where u left off, AND scan
through the entire repo for the things my teammates have implemented? again, u are ONLY Member 2.
Additionally create an AI_LOG for THIS portion (Member 2) 3. what do u need to continue? I see
credit balance is low, why would that be?"

**What the AI did:** read `main` (Member 3's ranking logic, `pom.xml`, `CLAUDE.md`) and the unmerged
`surpreet-ranking-playlist` branch; wrote `ItemTypeTest` (4), `RateLimiterTest` (6), and
`MusicBrainzClientTest` (34, HTTP tested against a local fake server); corrected the `Item.java`
comment; drafted a README with a proposed `items` table; created this log.

**Review notes:** 64 of 64 tests passed (44 new, 20 of Member 3's). Found that the ranking page and
Member 7 both expect the JSON field `artist`, so the API uses that name. A one-time 17-second test
delay was investigated and did not reproduce (0.6 s on rerun). The chat reply first miscounted the
new tests as 37 and was corrected to 44.

---

## Session 3: 2026-12-04

**Prompt (verbatim):** "okay i merged the main again, look through again for merge conflicts, and
integrate my portion to the teammates it belongs to!"

**What the AI did:** confirmed there were no merge conflicts; found that Members 5 and 7 use the
design's `items` columns and Member 5's `ConnectionSource`; added `ItemDAO`, `SearchService`,
`ItemJson`, `SearchServlet`, and the item page (`item.html`, `item.js`, `item.css`) using Member 7's
`MeloCharts`; wrote `SearchServiceTest`, `ItemJsonTest`, and `ItemDAOTest`; wrote per-member handoffs.
Teammates' files were not edited.

**Review notes:** the whole repo compiled; 108 tests passed, 0 failed, 35 database tests skipped
(no `melo_test`). Checked against `CLAUDE.md`: Servlet, then Service, then DAO layering;
`PreparedStatement` only; LIKE wildcards escaped; `textContent` only; 401 without a session. Follow-up
prompts in this session: "write me a sumarry commit" (Claude started to stage files, Daniela stopped
it: "no just give me the MESSAGE. ie. text") and "is there ANYTHING else that is part of my portion of
the project that is left to do? (member 2)".

---

## Session 4: 2026-12-04

**Prompt (verbatim):** "complete it. I have attached the full scope of our project (like all the
details) are in the pdf attached. ONLY complete member2 tasks, and things that member2 needs to have
for the other teammates to build their things." Follow-up: "Also do this urself, look through the
chat for these notes: AI log. Add your Session 1 prompts and fill in the 'review notes' lines in
AI_LOG_Member2.md."

**What the AI did (gaps found by comparing the code with the PDF's Member 2 section):**
1. Search returns songs and albums together by default (TC-11), marks results "Already ranked"
   (TC-12, read-only query approved in Session 1), and falls back to saved results with a message
   instead of an error (TC-48). The response is now `{items, fromCache, message}`.
2. `ItemServlet` (`GET api/item`), one of the design's eight servlets, plus a shared `SearchHttp`
   helper.
3. `MetadataRefreshJob`: refreshes items older than 30 days every 6 hours, writes only to `items`,
   and pauses between lookups (TC-49, TC-51). `ItemDAO` gained `findStale` and `markRefreshed`.
4. Search component `js/melo-search.js` and `css/search.css` for Member 4 to embed, with the
   `onAdd(item)` callback and `markRanked(itemId)`.
5. Item page "Add to my list" button linking to `ranking.html?add={itemId}`, or "Already ranked".
6. Tests named with their TC IDs: `SearchServiceTest`, `MetadataRefreshJobTest`, the TC-47 test in
   `RateLimiterTest`, and TC-14/TC-49 SQL tests in `ItemDAOTest`; shared fakes in `SearchFakes`.
7. Rewrote `search/README.md` for the final contract; completed this log from the Session 1
   transcript.

**Review notes:** the whole repo compiled; 116 tests passed, 0 failed, 36 database tests skipped
(no `melo_test`). Every new decision came from the PDF or a Session 1 answer, so no new questions
were needed. Not yet verified: the SQL against MySQL, the pages in a browser, and the TC-51 stress
test, which needs Member 3's `RankingService`.
