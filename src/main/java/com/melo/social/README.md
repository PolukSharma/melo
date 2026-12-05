# Member 5: Profiles and Social Features

Review pair: Member 1. Owns TC-33, TC-34, TC-39, and the profile/edit checks.

## Files

| Path | Purpose |
|---|---|
| `src/main/java/com/melo/social/VisibilityPolicy.java` | The shared privacy rule (Java + SQL fragment) and the `visibilityChanged()` hook |
| `.../SocialRules.java` | Pure input rules (IDs, type, search, username, no self-actions) |
| `.../SocialService.java`, `SocialServlet.java` | Search, follow/unfollow, follower lists, Compare |
| `.../ProfileService.java`, `ProfileServlet.java` | Profile header, ranked lists, username edit, privacy |
| `.../FollowDAO.java` | SQL for `follows` |
| `.../ProfileDAO.java` | Temporary home for `users` reads and edits |
| `.../RankedEntryDAO.java` | Ranked-list and shared-item reads, including list visibility checks |
| `.../SocialHttp.java` | Session check, JSON envelope, body parsing for the two servlets |
| `.../ConnectionSource.java` | Where connections come from (one method to swap for Member 8's helper) |
| `.../SocialModels.java`, `SocialException.java` | JSON shapes and user-safe errors |
| `src/main/webapp/profile.html`, `friends.html` | Pages |
| `src/main/webapp/js/social-api.js`, `profile.js`, `friends.js` | Page scripts (`window.MeloSocial` helpers) |
| `src/main/webapp/css/social.css` | Styles, namespaced `.profile-*`, `.social-*`, `.friends-*` |
| `src/test/java/com/melo/social/*Test.java` | Unit tests + `melo_test` database tests |

## Decisions (confirm at kickoff)

- **Privacy** (with Member 1): `users.is_public = 1` means everyone signed in can see a user's
  ranked lists, follower lists, and Compare. `is_public = 0` is "Followers only": the owner and
  their followers can. Username, counts, and the Follow button are always visible so people can be
  found and followed. Members 6 and 7 use the same rule through `VisibilityPolicy.VISIBLE_OWNER_SQL`.
- **Reviews** (with Member 7): a "review" is a completed ranking, matching Member 7's README. No
  written reviews or review storage. If the team decides otherwise, Member 8 adds storage first.
- **Profile edits**: username (same 3–20 rule as registration) and privacy. The schema has no other
  profile fields; adding a bio would be a schema change through Member 8.
- **Duplicates**: following twice is `409 CONFLICT`; unfollowing someone you don't follow is `404`.
- **Ranks**: JSON `rank`, `myRank`, `theirRank` are 1-based places within that type's list,
  computed with `ROW_NUMBER()`, so they are right whether positions are numbered per type or
  across both types.

## Endpoints

All need a signed-in session (401 otherwise), return `application/json; charset=UTF-8`, the
`{ok, data}` / `{ok, error}` envelope, and `Cache-Control: no-store`. POST bodies are JSON.

```
GET  api/profile                          own profile
GET  api/profile?userId=3                 someone else's profile
GET  api/profile/rankings?userId=2&type=song|album   (userId optional: defaults to you)
POST api/profile/update       {"username": "alicia"}
POST api/profile/visibility   {"isPublic": false}
GET  api/social/search?q=jo
GET  api/social/followers?userId=1        (userId optional)
GET  api/social/following?userId=1        (userId optional)
GET  api/social/compare?userId=2
POST api/social/follow        {"userId": 2}
POST api/social/unfollow      {"userId": 2}
```

Examples (real responses from a local run):

```json
GET api/profile?userId=3
{"ok":true,"data":{"userId":3,"username":"cara","isPublic":false,"isSelf":false,"isFollowing":false,
 "followerCount":0,"followingCount":0,"canViewRankings":false}}

GET api/profile/rankings?userId=3&type=song          -> 403
{"ok":false,"error":{"code":"FORBIDDEN","message":"This user shares their rankings with followers only."}}

GET api/profile/rankings?userId=2&type=song
{"ok":true,"data":[{"rank":1,"itemId":2,"itemType":"song","title":"Karma Police","artist":"Radiohead",
 "releaseYear":1997,"albumArtUrl":null}]}

GET api/social/search?q=jo
{"ok":true,"data":[{"userId":2,"username":"john","isFollowing":false,"isSelf":false},
 {"userId":4,"username":"joanna","isFollowing":false,"isSelf":false}]}

POST api/social/follow {"userId":2}
{"ok":true,"data":{"userId":2,"isFollowing":true,"followerCount":1}}

POST api/social/follow {"userId":2}   (again)        -> 409
{"ok":false,"error":{"code":"CONFLICT","message":"You already follow this user."}}

POST api/social/follow {"userId":1}   (yourself)     -> 400
{"ok":false,"error":{"code":"BAD_REQUEST","message":"You cannot follow yourself."}}

GET api/social/compare?userId=2
{"ok":true,"data":{"otherUser":{"userId":2,"username":"john","isFollowing":true,"isSelf":false},
 "songs":[{"itemId":1,"itemType":"song","title":"Paranoid Android","artist":"Radiohead",
 "releaseYear":1997,"albumArtUrl":null,"myRank":1,"theirRank":3}],
 "albums":[{"itemId":4,"itemType":"album","title":"OK Computer","artist":"Radiohead",
 "releaseYear":1997,"albumArtUrl":null,"myRank":1,"theirRank":1}]}}

POST api/profile/update {"username":"john"}          -> 409
{"ok":false,"error":{"code":"CONFLICT","message":"That username is taken."}}
```

## Handoffs: one spot per teammate

Each item below is a small, local change. No other file of mine needs restructuring.

- **Member 1 (accounts)**
  - Session: the only session read is `SocialHttp.sessionUserId(...)`, which reads the `userId`
    session attribute (any `Number`). If you add a shared filter, replace that one method.
  - `UserDAO`: move these four methods from `ProfileDAO` as they are, then point the two services
    at `UserDAO`: `findUser(conn, userId)`, `searchUsers(conn, viewerId, query, limit)`,
    `updateUsername(conn, userId, username)` (returns false on duplicate),
    `setPublic(conn, userId, isPublic)`.
  - Keep `SocialRules.normalizeUsername` in step with registration validation.
  - Frontend: `social-api.js` `request()` already redirects to `login.html` on 401; swap it for
    your shared helper if you write one.
- **Member 3 (ranking)**: ranked-list and shared-item SQL now lives in `RankedEntryDAO`, with
  `VisibilityPolicy.VISIBLE_OWNER_SQL` applied to other users' data.
- **Member 4 (shared UI)**: nothing to do. `profile.html` and `friends.html` already use your
  branch's conventions: `css/shared.css`, `<div id="navigation">` with `js/navigation.js`, and the
  `.container`, `.panel`, `.btn btn-primary`, `.btn btn-secondary` classes. `social.css` only
  styles profile/social pieces with your `--primary`, `--text`, `--muted`, `--border`, `--surface`,
  `--surface-hover`, `--danger`, `--success` variables. One suggestion for `shared.css`: input
  borders (`--border` on `--background`) are about 1.6:1, under the 3:1 WCAG asks for field
  boundaries; `social.css` raises it only on its own inputs. (CLAUDE.md still names
  `css/melo.css`; worth updating it to `shared.css`.)
- **Member 6 (feed)**: `friends.html` has an empty `<div id="feed-root">` for the Following / For
  You feed. For privacy, join the event owner as `users u` and add
  `AND VisibilityPolicy.VISIBLE_OWNER_SQL`, binding the viewer ID twice.
- **Member 7 (charts)**: put `ChartCache.invalidateAll()` inside
  `VisibilityPolicy.visibilityChanged()`. It already runs after every follow, unfollow, and privacy
  change. Use `VISIBLE_OWNER_SQL` for the Friends/All scopes if you want the shared rule.
- **Member 8 (database)**: replace the body of `ConnectionSource.fromEnvironment()` with
  `Database::getConnection`. Note that under Tomcat the driver must be loaded explicitly
  (`Class.forName("com.mysql.cj.jdbc.Driver")`) or `DriverManager` reports "No suitable driver".
  Schema this code relies on (from the design doc):
  - `users(user_id, username UNIQUE, password_hash, is_public, created_at)`
  - `items(item_id, item_type, external_id, title, artist_name, release_year, album_art_url)`
  - `ranked_entries(entry_id, user_id, item_id, position, added_at)`
  - `follows(follower_id, followee_id, created_at)` with PK `(follower_id, followee_id)`,
    `CHECK (follower_id <> followee_id)` (TC-34), and an index on `followee_id` for follower counts.
  - The test fixtures in `TestDb.java` insert only these columns; add any new NOT NULL columns there.

## Tests

```bash
mvn test
```

Database tests run only when `MELO_DB_URL` points at `melo_test` (they skip otherwise, so they can
never touch `melo`):

```bash
export MELO_DB_URL="jdbc:mysql://localhost:3306/melo_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8"
export MELO_DB_USER="melo_app" MELO_DB_PASSWORD="<db-password>"
mvn test
```

| Test case | Where |
|---|---|
| TC-33 search "jo", follow/unfollow | `SocialServiceTest`, `ProfileDAOTest`, `FollowDAOTest` |
| TC-34 self-follow rejected; no Follow button on own profile | `FollowDAOTest`, `SocialServiceTest`, `ProfileServiceTest` (`isSelf`) |
| TC-39 private hidden immediately; Compare positions | `ProfileServiceTest`, `RankedEntryDAOTest`, `SocialServiceTest`, `VisibilityPolicyTest` |
| Profiles: edits persist, counts accurate | `ProfileServiceTest` |

## Open questions

1. **Follow approval:** "Followers only" lets anyone who follows you see your lists, and following
   needs no approval. If the team wants approval, that's a `follow_requests` table (Member 8) and
   a change to `follow()`.
2. **Ties:** if Member 3 stores ties as equal positions, should tied items show the same rank
   number? Today each row gets its own rank.
