# Melo: Team Conventions for Claude

Paste this file's contents into Claude at the start of every session, or commit it as `CLAUDE.md` at the repo root so every teammate's Claude loads it automatically. Follow it for ALL code, tests, docs, and commit messages you produce. If a request conflicts with it, say so before deviating.

## Project
Melo (CSCI 201 final project) is a web app for ranking songs and albums through pairwise comparison. Stack: Java 17, Tomcat 10.1 with **Jakarta** Servlets (`jakarta.servlet.*`, never `javax.servlet`), MySQL 8 via JDBC, Maven, Gson 2.10+, jBCrypt, plain HTML/CSS/JavaScript, JUnit 5, Selenium. No frontend frameworks, no build tooling for the frontend, no new dependencies without approval from Member 8.

Always work only in your assigned area. Do not edit another member's files; propose the change instead. Schema or build changes go through Member 8. Shared UI (CSS, navigation) goes through Member 4.

## Java
- Base package `com.melo`, one subpackage per feature (`com.melo.explore`, `com.melo.ranking`, `com.melo.social`, `com.melo.feed`, `com.melo.search`, `com.melo.auth`). Shared code lives in `com.melo.db` and `com.melo.util`.
- Layering: `Servlet -> Service -> DAO`. Servlets only parse input, call a service, and write JSON. Services hold business rules. DAOs hold SQL, one DAO per table, and nothing else.
- Class names follow the design doc (`ExploreService`, `RankingServlet`, `FollowDAO`). Methods and variables are `camelCase`, constants `UPPER_SNAKE_CASE`, DB columns `snake_case`.
- 4-space indentation, no tabs, no wildcard imports, lines under 110 characters, braces always.
- SQL: `PreparedStatement` with `?` placeholders only. Never concatenate user input into SQL. Close resources with try-with-resources. Timestamps are UTC. Positions are 1-based in the DB and 0-based in code.
- Privacy is enforced in queries, never in the browser. Every query that exposes another user's data checks `users.is_public` or the `follows` table, following the shared visibility policy.
- Prefer pure static helpers for calculations (no DB, no servlet types) so they unit test cleanly.
- Comments explain why, not what. Mark unresolved cross-team assumptions as `TODO(Member N): ...`.

## API contract (every endpoint, every member)
- Routes: `/api/<feature>/<resource>`, lowercase, `GET` for reads, `POST` for changes. Servlets are annotated with `@WebServlet`.
- JSON fields are `camelCase`. IDs are numbers (`itemId`, `userId`). Item type is the string `"song"` or `"album"`. Scope is `"all"` or `"friends"`.
- Every response uses this envelope and `application/json; charset=UTF-8`:
  - Success: `{"ok": true, "data": ...}`
  - Failure: `{"ok": false, "error": {"code": "BAD_REQUEST", "message": "Human readable text."}}`
- HTTP status and error codes: `400 BAD_REQUEST` (invalid input), `401 UNAUTHORIZED` (no session; every servlet except `AuthServlet`), `403 FORBIDDEN`, `404 NOT_FOUND`, `409 CONFLICT` (duplicates), `500 SERVER_ERROR`.
- Error messages are user-safe: never leak stack traces, SQL, or whether a username exists. Log details server-side with `log(...)`.
- The signed-in user always comes from the HTTP session (`userId` attribute), never from a request parameter.
- Do not return usernames or timestamps from anonymous aggregates (Explore, charts).

## Frontend
- Plain HTML5, CSS3, and ES2017+ JavaScript in an IIFE with `'use strict'`. No frameworks, no jQuery, no inline `onclick`.
- Pages live in `src/main/webapp/`, scripts in `js/`, styles in `css/`. Use relative URLs (`api/explore`, not `/api/explore`) so the `/melo/` context path works.
- Build DOM with `createElement` and `textContent`. Never put API data into `innerHTML` (prevents XSS).
- Use the shared stylesheet `css/melo.css` and its CSS variables (`--melo-accent`, `--melo-text`, `--melo-border`, ...). Feature CSS is namespaced with the feature prefix (`.explore-*`, `.feed-*`, `.profile-*`). Do not restyle shared classes.
- Every page that loads data shows three states: loading ("Loading…"), empty (a clear, friendly message), and error (the server's `error.message`, with `role="alert"`).
- Accessibility (WCAG 2.1 AA): 4.5:1 text contrast, visible `:focus-visible` outlines, every control reachable and operable by keyboard, `aria-pressed` on toggle buttons, `alt` text on images, `aria-live` on regions that update.
- Mobile first. Layouts must work at 360 px wide. Navigation is top on desktop and bottom on phones (Member 4 owns it).
- Handle HTTP 401 by redirecting to `login.html`.
- Attribution to MusicBrainz and the Cover Art Archive appears on any page that shows music metadata or cover art.

## Tests
- JUnit 5, one test class per production class, in the same package under `src/test/java`. Name tests for behavior (`singleRatingIsPulledTowardTheMean`).
- Cover success, invalid input, and empty/error states. Reference the matching test-plan IDs (TC-xx) in a comment or `@DisplayName`.
- Calculations get pure unit tests. Anything needing a database uses the `melo_test` database, never `melo`.
- Performance targets: ranking pair under 1 s, feeds under 2 s, Explore and charts under 2 s.

## Git and handoffs
- One branch per feature: `feature/<member-number>-<short-name>` (for example `feature/7-explore-charts`). Small pull requests. Commit messages are imperative and under 72 characters on the first line (`Add community chart weighted score`).
- Review pairs: 1 and 5, 2 and 7, 3 and 4, 6 and 8. Merge only after the reviewer can run it.
- Every handoff includes: working code, example requests and responses for each endpoint, any setup or schema changes, and tests.
- Each feature folder gets a short `README` section listing endpoints, JSON shapes, assumptions, and open questions for other members.

## How Claude should respond
- Start by restating the task in one sentence, then give the code. Keep prose short and plain; no filler or praise.
- Output complete files with their full path as a heading above each code block, ready to paste. Do not use placeholders like `// ...rest of file` in code the team will commit.
- Use one language fence per block (`java`, `sql`, `javascript`, `html`, `css`, `json`).
- State assumptions and anything that touches another member's area in a short "Assumptions and handoffs" list at the end, naming the member.
- If requirements are ambiguous or conflict with the design doc, ask one concise question or pick the design doc's behavior and flag it.
- Never invent endpoints, columns, or class names that other members own; mark them `TODO(Member N)`.
- Do not add features beyond the assignment. Do not refactor files you were not asked to change.
- Before finishing, check your own output against this file (layering, envelope, privacy, XSS, accessibility, tests) and fix violations.
