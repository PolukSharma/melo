-- Melo: schema inferred from the uploaded melo-main.zip
-- Target: MySQL 8.0.19+ (the existing ItemDAO upsert uses VALUES (...) AS new).
-- This is a bootstrap for a fresh database, not a migration of existing tables.
-- No existing data is deleted. Existing table names cause CREATE TABLE to fail.
--
-- Evidence labels:
--   REQUIRED: directly named/required by executable queries or fixtures.
--   INFERRED: follows from model validation, joins, or feature semantics.
--   TODO: an unknown policy or provisional physical-storage choice.
--
-- Source map (paths relative to the project root):
--   docs/accounts.md; src/main/java/com/melo/auth/{UserDAO,AuthService}.java
--   src/main/java/com/melo/social/{ProfileDAO,FollowDAO,VisibilityPolicy}.java
--   src/main/java/com/melo/social/README.md
--   src/main/java/com/melo/search/{ItemDAO.java,README.md}
--   src/main/java/com/melo/model/{Item,Song,Album,ItemType}.java
--   src/main/java/com/melo/ranking/{RankedEntry,RankingTier,RankingSession}.java
--   src/main/java/com/melo/ranking/README.md
--   src/main/java/com/melo/explore/{ExploreDAO.java,README.md}
--   src/test/java/com/melo/social/TestDb.java
--   src/test/java/com/melo/search/ItemDAOTest.java
--
-- MySQL syntax references:
-- https://dev.mysql.com/doc/refman/8.0/en/create-table-check-constraints.html
-- https://dev.mysql.com/doc/refman/8.0/en/insert-on-duplicate.html
-- https://dev.mysql.com/doc/refman/8.0/en/create-table-foreign-keys.html

-- TODO(DB-01): confirm the deployment database name. For the existing integration
-- tests, replace BOTH active occurrences of `melo` below with `melo_test` and use
-- that database in MELO_DB_URL. The test fixture clears its tables on each setup.
CREATE DATABASE IF NOT EXISTS `melo_test`
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE `melo_test`;

SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET time_zone = '+00:00';

-- TODO(DB-02): the character set, collations, InnoDB engine, signed BIGINT IDs,
-- and TIMESTAMP(3) representation are implementation choices, not supplied DDL.
-- utf8mb4 supports the Unicode/emoji usernames accepted by Java's validation.
-- Signed BIGINT matches Java long; IDs are generated automatically. Java expects
-- positive IDs. Do not add CHECK(id > 0) to AUTO_INCREMENT columns: MySQL forbids it.
-- TIMESTAMP(3) retains milliseconds (FollowDAO uses UTC_TIMESTAMP(3)).
-- TODO: confirm timestamp range/precision requirements before historical imports.
--
-- UTC is required for EVERY application connection, not just this setup session.
-- AccountsBootstrap already forces the MySQL session time zone to UTC; the shared
-- social/search/explore ConnectionSource does not. Use the equivalent Connector/J
-- connectionTimeZone=UTC and forceConnectionTimeZoneToSession=true there as well.
-- Keep strict SQL mode enabled. Existing username-search SQL assumes normal
-- backslash escaping, so NO_BACKSLASH_ESCAPES needs a matching DAO SQL change.


-- ============================================================================
-- 1. users: one registered account per row
-- ============================================================================
-- REQUIRED: UserDAO.create() inserts ONLY username and password_hash, retrieves a
-- generated user_id, and immediately reads is_public and created_at. Therefore
-- the ID must generate itself, and privacy/time need meaningful non-NULL defaults.
CREATE TABLE `users` (
    `user_id` BIGINT NOT NULL AUTO_INCREMENT,

    -- INFERRED: 3-20 Unicode code points, from AuthService and SocialRules.
    -- TODO(DB-03): confirm case/accent equivalence for usernames. The chosen
    -- collation makes BOTH login and unique-name checks case/accent insensitive.
    -- It also defines username-search ordering. NFC normalization remains Java's job.
    `username` VARCHAR(20) NOT NULL,

    -- REQUIRED: a hash, never a plaintext password. AuthService currently uses bcrypt.
    -- TODO(DB-04): VARCHAR(255) is a capacity choice; existing bcrypt hashes fit in 60.
    `password_hash` VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,

    -- REQUIRED semantics: 1 = public to signed-in users, 0 = followers and owner.
    -- TODO(DB-05): the initial privacy value is unspecified. Public (1) is provisional.
    `is_public` TINYINT NOT NULL DEFAULT 1,
    `created_at` TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

    PRIMARY KEY (`user_id`),
    -- REQUIRED: registration and profile edits translate duplicate-name SQL errors.
    UNIQUE KEY `uq_users_username` (`username`),
    CONSTRAINT `chk_users_username_length`
        CHECK (CHAR_LENGTH(`username`) BETWEEN 3 AND 20),
    CONSTRAINT `chk_users_is_public`
        CHECK (`is_public` IN (0, 1))
) ENGINE = InnoDB
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;


-- ============================================================================
-- 2. items: shared song/album metadata, including unranked search results
-- ============================================================================
-- REQUIRED: search results are upserted here before a user ranks them; title or
-- artist is NOT a unique identity. Identity is (item_type, external_id).
-- A Song and an Album share this table; there are no separate subtype tables.
CREATE TABLE `items` (
    `item_id` BIGINT NOT NULL AUTO_INCREMENT,

    -- REQUIRED values are lowercase 'song' and 'album'. VARCHAR+CHECK is a
    -- provisional encoding; no existing query requires ENUM specifically.
    `item_type` VARCHAR(5) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,

    -- MusicBrainz recording ID for songs; release-group ID for albums.
    -- TODO(DB-06): confirm length/encoding. VARCHAR(255) also accepts the non-UUID
    -- IDs made by TestDb.item(); CHAR(36) plus UUID validation would break fixtures.
    -- Binary collation keeps external identity independent of human-text searches.
    `external_id` VARCHAR(255) COLLATE utf8mb4_bin NOT NULL,

    -- TODO(DB-07): title/artist maximum lengths and NOT NULL policy are not stated.
    -- The live client filters blank titles and substitutes an unknown artist.
    -- 500 is a provisional capacity, not a proven upstream limit.
    `title` VARCHAR(500) NOT NULL,
    `artist_name` VARCHAR(500) NOT NULL,

    -- REQUIRED by search/README.md: album_title VARCHAR(500) NULL.
    -- Song metadata only. It is text, NOT a foreign key to a locally saved album.
    `album_title` VARCHAR(500) NULL DEFAULT NULL,

    -- REQUIRED nullable integer: the source may omit a date. INT matches Java's
    -- Integer and avoids MySQL YEAR's narrower domain. No year range is supplied.
    `release_year` INT NULL DEFAULT NULL,

    -- REQUIRED nullable image URL, not image bytes. TODO(DB-08): confirm a URL
    -- length limit; TEXT avoids asserting an unsupported VARCHAR(2048) limit.
    `album_art_url` TEXT NULL,

    -- REQUIRED by search/README.md: track_count INT NULL.
    -- Album only: NULL = not fetched, 0 = fetched but no track list, >0 = count.
    `track_count` INT NULL DEFAULT NULL,

    -- REQUIRED by upsert, local fallback ordering, and stale-metadata queries.
    -- Existing writes supply UTC_TIMESTAMP(); the default is a fallback choice.
    -- No ON UPDATE: refreshing metadata is an explicit ItemDAO operation.
    `last_refreshed_at` TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

    PRIMARY KEY (`item_id`),
    UNIQUE KEY `uq_items_type_external` (`item_type`, `external_id`),
    -- INFERRED performance indexes for findStale() and searchLocal() ordering.
    KEY `idx_items_refreshed` (`last_refreshed_at`, `item_id`),
    KEY `idx_items_type_refreshed` (`item_type`, `last_refreshed_at`, `item_id`),
    CONSTRAINT `chk_items_type`
        CHECK (`item_type` IN ('song', 'album')),
    CONSTRAINT `chk_items_track_count`
        CHECK (`track_count` IS NULL OR `track_count` >= 0),
    -- INFERRED from ItemDAO's subtype writes: the other subtype's field is NULL.
    CONSTRAINT `chk_items_song_has_no_track_count`
        CHECK (`item_type` <> 'song' OR `track_count` IS NULL),
    CONSTRAINT `chk_items_album_has_no_album_title`
        CHECK (`item_type` <> 'album' OR `album_title` IS NULL)
) ENGINE = InnoDB
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- Local metadata search is documented as case-insensitive and has no LOWER()
-- in its SQL, so human-text columns need a case-insensitive collation.
-- TODO(DB-09): accent sensitivity is not specified; _ai_ci is provisional.
-- Leading-wildcard LIKE '%word%' across three columns will still scan candidates.
-- FULLTEXT would change matching semantics; no unsupported search index is added.
-- Artist names, album titles, and artwork URLs are denormalized metadata. Nothing
-- in the code establishes artist entities, album membership, or stored audio.


-- ============================================================================
-- 3. ranked_entries: current state of a user's ranking of an item
-- ============================================================================
-- REQUIRED columns: entry_id, user_id, item_id, position, added_at from DAO SQL;
-- score DECIMAL(3,1) plus (item_id, score) index explicitly requested by Explore.
-- INFERRED: one CURRENT entry per user/item, not one row per comparison or event.
CREATE TABLE `ranked_entries` (
    `entry_id` BIGINT NOT NULL AUTO_INCREMENT,
    `user_id` BIGINT NOT NULL,
    `item_id` BIGINT NOT NULL,
    `position` INT NOT NULL,

    -- TODO(DB-10): choose the persisted tier encoding with the ranking author.
    -- Uppercase Java enum names are provisional; no tier SQL exists to settle it.
    -- TODO(DB-11): tier and score SHOULD be mandatory for completed rankings per
    -- RankedEntry.java, but TestDb.rank() supplies NEITHER. Transitional NULLs keep
    -- those fixtures compatible without inventing a user's tier or rating.
    -- After fixtures/writes are updated and existing rows backfilled, make both
    -- NOT NULL. A row with missing values cannot construct the Java RankedEntry.
    `tier` VARCHAR(8) CHARACTER SET ascii COLLATE ascii_bin NULL DEFAULT NULL,
    `score` DECIMAL(3,1) NULL DEFAULT NULL,

    -- TODO(DB-12): Explore's README says re-ranking must refresh added_at, while
    -- ranking/README.md still calls that undecided. This file defaults insertion
    -- time only; no ON UPDATE or trigger assumes an answer. Consider separate
    -- created_at / last_ranked_at columns and update queries if both are needed.
    `added_at` TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

    PRIMARY KEY (`entry_id`),
    UNIQUE KEY `uq_ranked_entries_user_item` (`user_id`, `item_id`),
    KEY `idx_ranked_entries_user_position` (`user_id`, `position`, `entry_id`),
    KEY `idx_ranked_entries_item_score` (`item_id`, `score`),
    -- INFERRED: helps chart/explore queries restrict the 30-day window.
    KEY `idx_ranked_entries_added` (`added_at`, `item_id`, `user_id`),
    CONSTRAINT `fk_ranked_entries_user`
        FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`),
    CONSTRAINT `fk_ranked_entries_item`
        FOREIGN KEY (`item_id`) REFERENCES `items` (`item_id`),
    CONSTRAINT `chk_ranked_entries_position`
        CHECK (`position` >= 1),
    CONSTRAINT `chk_ranked_entries_tier`
        CHECK (`tier` IS NULL OR `tier` IN ('LIKED', 'OKAY', 'DISLIKED')),
    CONSTRAINT `chk_ranked_entries_score`
        CHECK (`score` IS NULL OR `score` BETWEEN 0.0 AND 10.0),
    -- INFERRED from RankedEntry.java / RankingTier.java; checks known values
    -- without assigning unknown ones in the incomplete ranking fixtures.
    CONSTRAINT `chk_ranked_entries_tier_score`
        CHECK (
            `tier` IS NULL OR `score` IS NULL
            OR (`tier` = 'LIKED' AND `score` BETWEEN 7.0 AND 10.0)
            OR (`tier` = 'OKAY' AND `score` BETWEEN 4.0 AND 6.9)
            OR (`tier` = 'DISLIKED' AND `score` BETWEEN 0.0 AND 3.9)
        )
) ENGINE = InnoDB
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- TODO(DB-13): finalize tie groups and list-position scope BEFORE ranking writes.
-- Songs and albums are separate logical lists, but existing reads derive type
-- from items and support positions numbered globally OR separately by type.
-- No duplicated item_type or UNIQUE(user_id, position) is assumed here.
-- RankingSession records tiedWithItemId in memory; TierScoreRecalculator expects
-- ordered tie groups. Neither defines their persistent representation. Decide
-- whether to store a group key, a separate group table, or shared positions.
-- Equal scores alone cannot identify ties: rounding can give distinct groups
-- the same one-decimal score. Current ROW_NUMBER() reads always number items
-- separately, and Explore orders by position without an entry_id tie-breaker.
-- Update reads if tied entries should share displayed ranks or positions.
-- Contiguous positions, cross-row tier ordering, and equal tie-group scores
-- require transactional ranking logic; row CHECKs cannot establish those facts.
-- DECIMAL(3,1) stores one decimal but can ROUND finer inputs, unlike RankedEntry's
-- rejection of 9.25. Keep Java's precision validation before persisting scores.
-- NULL score rows are excluded from chartInputs()/distribution(), but can still
-- count toward topItems()/itemStats(): fix fixtures rather than defaulting to 0.


-- ============================================================================
-- 4. follows: a directed relationship between two accounts
-- ============================================================================
-- REQUIRED: composite PK, anti-self-follow CHECK, and followee index are stated
-- in social/README.md; FollowDAOTest expects duplicate/self-follow rejection.
CREATE TABLE `follows` (
    `follower_id` BIGINT NOT NULL,
    `followee_id` BIGINT NOT NULL,
    `created_at` TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),

    PRIMARY KEY (`follower_id`, `followee_id`),
    -- Leading followee_id supports follower counts; timestamp helps list ordering.
    KEY `idx_follows_followee_created` (`followee_id`, `created_at`),
    KEY `idx_follows_follower_created` (`follower_id`, `created_at`),
    CONSTRAINT `fk_follows_follower`
        FOREIGN KEY (`follower_id`) REFERENCES `users` (`user_id`),
    CONSTRAINT `fk_follows_followee`
        FOREIGN KEY (`followee_id`) REFERENCES `users` (`user_id`),
    CONSTRAINT `chk_follows_not_self`
        CHECK (`follower_id` <> `followee_id`)
) ENGINE = InnoDB
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- TODO(DB-14): account/item deletion policy is unspecified. FKs use the default
-- restrictive behavior; parent deletion requires explicit child cleanup first.
-- No cascade/soft-delete/archive policy has been invented. MySQL restricts
-- referential-action clauses on columns involved in CHECK constraints (notably
-- follows' anti-self-follow CHECK); consider that when designing cleanup.
-- Follows currently need no approval; a private list means "followers only".
-- TODO(DB-15): add follow_requests ONLY if approval is actually required. No
-- current query provides request states, keys, timestamps, or approval rules.


-- ============================================================================
-- Remaining unknown tables and integration work: intentionally not fabricated
-- ============================================================================
-- TODO(DB-16): rank_events
--   Its name appears in TestDb.reset(), which ignores missing-table errors.
--   Ranking's README plans add/move/remove events via a future RankEventDAO in
--   the SAME transaction as list changes. No event columns, PK, payload, event
--   labels, retention, or deletion behavior are specified. Owner visibility is
--   expected by the social/feed handoff, but the owner's column name is unknown.
--   Define the feed contract before adding executable CREATE TABLE here.
--
-- TODO(DB-17): taste_matches
--   Only its name is present, in optional test cleanup. No schema or application
--   queries exist. Pair directionality, uniqueness, scores, and refresh policy
--   are unknowable from this archive. No empty placeholder table is created.
--
-- No SQL evidence establishes persistent sessions, comparison sessions, search
-- query caches, chart caches, written reviews, or extra profile fields. HTTP
-- sessions and chart caches are currently in Java memory; "review" currently
-- means a completed ranking. Do not infer extra tables from UI names alone.
--
-- TODO(DB-18): finish shared connection pooling/lifecycle and ranking writes.
--   The archive still has AccountsBootstrap's connection factory and a separate
--   ConnectionSource. There is no com.melo.db.Database implementation or ranking
--   write service. Schema creation does not implement those missing pieces.
--   Rank/save/reorder/delete plus score recalculation and future feed events
--   need a transaction and a per-user/list concurrency strategy.
--   MetadataRefreshJob and ChartRefreshJob exist but their lifecycle methods
--   are not called. They are Java jobs, not MySQL EVENT objects.
--
-- TODO(DB-19): resolve username-rule mismatch. AuthService does NFC normalization,
--   Unicode strip(), and rejects control characters; SocialRules' edit path uses
--   trim() without NFC/control checks. Database length/uniqueness alone cannot
--   reconcile them. No normalization trigger is invented here.
--
-- TODO(DB-20): wire ChartCache.invalidateAll() into visibilityChanged(). The
--   current hook is empty despite ChartCache's integration comment. Privacy and
--   follow changes can leave cached charts stale for up to the 15-minute TTL.
--   Also decide invalidation after future ranking writes. These are Java fixes.
--
-- TODO(DB-21): tune inferred indexes using actual EXPLAIN plans and data volumes.
--   Only uniqueness constraints, the followee-leading index, and (item_id, score)
--   are explicitly requested by the code/docs; other indexes are query-driven.
--
-- TODO(DB-22): provision the app DB account/host/password and grants separately.
--   MELO_DB_URL, MELO_DB_USER, and MELO_DB_PASSWORD are environment settings;
--   the archive supplies no credentials or deployment host policy to encode here.
--
-- Validation note: checked against the archive's query/fixture column usage and
-- locally exercised translated constraints. MySQL server execution is not
-- verified in this environment; run this file against a fresh melo_test first.
