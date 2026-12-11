# Database setup and Keith feed integration

The existing Tomcat environment configuration is unchanged. Production uses MELO_DB_URL,
MELO_DB_USER and MELO_DB_PASSWORD through com.melo.db.Database. Java does not read a .env file.

Database is a concrete JDBC configuration class. Database.getConnection() and new Database().connect()
both use that environment and open a fresh connection. Explicit settings use
Database.getConnection(url, user, password) or new Database(url, user, password).connect().
Every caller closes its connection with try-with-resources. There is no pool or connection adapter.
Services and tests accept Database directly. Driver loading and UTC properties are centralized here.

## Existing database upgrades

Stop Tomcat and back up the database. Run this migration ONCE on each existing database:

```bash
mysql -u YOUR_USER -p melo < database/migrations/001_feed.sql
mysql -u YOUR_USER -p melo_test < database/migrations/001_feed.sql
```

Replace YOUR_USER with a MySQL account allowed to create tables and indexes. The second command
is only for an existing test database. This migration adds rank_events, taste_matches and the
(item_id, tier, user_id) ranking index. It preserves the four existing tables and their data.
MySQL DDL commits as it runs: if it fails halfway, inspect what succeeded before rerunning it.

If Keith's tables already exist, do not rerun 001. Apply the NEW ranking migration once:

```bash
mysql -u YOUR_USER -p melo < database/migrations/002_ranking.sql
mysql -u YOUR_USER -p melo_test < database/migrations/002_ranking.sql
```

002 adds users.ranking_version and ranked_entries.tie_group_id without changing existing ratings.
Apply 001 then 002 if starting from the old four-table draft. A new install uses only the full schema.

## Fresh installation

Use these instead of the migration for a new installation:

```bash
mysql -u YOUR_USER -p melo < database/schema.sql
mysql -u YOUR_USER -p melo_test < database/schema.sql
```

Create the empty `melo` and `melo_test` databases first (deployment document, Step 3). The schema
script creates all six tables in whichever database you name. `database/schema_test.sql` is the
older self-contained variant that creates and selects `melo_test` itself; it still works. They require MySQL 8.0.19+
(the metadata upsert uses a row alias). They are fresh-install scripts, not rerunnable migrations.
The self-contained test script differs from schema.sql only in its CREATE DATABASE and USE statements.

## Persisted values

- items.item_type: song / album.
- ranked_entries.tier: LIKED / OKAY / DISLIKED.
- rank_events.event_type: add / move / remove.
- Event positions are 1-based within songs or albums. Add requires new_position; move requires
  both positions; remove requires old_position. Missing positions are explicitly rejected.
- Taste matching counts at least three distinct shared LIKED items, including songs and albums,
  and stores both directions. Matches never bypass the feed visibility query.
- taste_matches omits cascading foreign-key actions because its distinct-user CHECK refers to
  the same columns. A future account-deletion transaction must delete its match rows explicitly.
- Existing unrated rankings retain NULL tier/score; no user's rating is invented. They do not
  count as shared LIKED items. Completed test ranking fixtures supply a tier and score.
- Draft tie storage uses a nullable tie_group_id token on contiguous entries; positions stay sequential
  within songs/albums. Scores count tie groups as preference levels. Re-ranking refreshes added_at;
  reordering preserves it. See the ranking README. TODO: backfill old unrated rows before making tier
  and score NOT NULL.

## Background jobs

JobsBootstrap is discovered by Tomcat through the Jakarta @WebListener annotation. It starts
all schedules once, stops all three on shutdown/undeployment and cleans up partial startup failures.
Create/apply the schema before starting Tomcat.

| Job | Schedule |
| --- | --- |
| Public chart refresh | Immediately, then every 15 minutes |
| Music metadata refresh | First after 5 minutes, then 6 hours after each pass finishes |
| Taste matching | First after 1 minute, then 6 hours after each pass finishes |

VisibilityPolicy invalidates chart caches after privacy/follow changes. Taste matching rebuilds
its table in one transaction; failure rolls back and the next scheduled pass retries.

## Ranking and feed events

RankingService and RankedEntryDAO now persist add/re-rank/move/remove and their recalculated scores.
The same connection and transaction writes the RankEvent and increments the ranking version. Caches
are invalidated after commit. Unfinished/cancelled comparisons write nothing. The browser uses these
endpoints; it does not create events itself. Existing rows do not become invented historical events.
Taste matches still refresh on their normal schedule, so For You is not recalculated on every click.

## Verification on your machine

Run mvn test, then mvn package. Database tests require MELO_DB_URL to name exactly melo_test;
otherwise they skip. Point a separate terminal/test launch at melo_test; leave the working Tomcat
launch pointed at melo. Test fixtures delete rows in the test database.

After restarting Tomcat, log in and open friends.html. GET api/feed/following and api/feed/foryou
should return successful JSON (possibly empty). After the first minute, check the taste matching
job log. Follow/unfollow and visibility tests should continue to work.
