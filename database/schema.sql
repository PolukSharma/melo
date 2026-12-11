-- Melo schema for MySQL 8.0.19+.
-- Run once on a fresh, empty database, naming the target on the command line:
--   mysql -u melo_app -p melo      < database/schema.sql
--   mysql -u melo_app -p melo_test < database/schema.sql   (isolated test database)
-- Create the database first (see the deployment document, Step 3).
SET NAMES utf8mb4;

SET time_zone = '+00:00';

-- Accounts. New accounts are public by default.
CREATE TABLE users (
    user_id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(20) NOT NULL,
    ranking_version BIGINT NOT NULL DEFAULT 0,
    password_hash VARCHAR(255) NOT NULL,
    is_public TINYINT NOT NULL DEFAULT 1,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id),
    UNIQUE KEY uq_users_username (username),
    CONSTRAINT chk_users_username_length
        CHECK (CHAR_LENGTH(username) BETWEEN 3 AND 20),
    CONSTRAINT chk_users_is_public
        CHECK (is_public IN (0, 1))
);

-- Shared song and album metadata.
CREATE TABLE items (
    item_id BIGINT NOT NULL AUTO_INCREMENT,
    item_type VARCHAR(5) NOT NULL,
    external_id VARCHAR(255) NOT NULL,
    title VARCHAR(500) NOT NULL,
    artist_name VARCHAR(500) NOT NULL,
    album_title VARCHAR(500) NULL DEFAULT NULL,
    release_year INT NULL DEFAULT NULL,
    album_art_url TEXT NULL,
    track_count INT NULL DEFAULT NULL,
    last_refreshed_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (item_id),
    UNIQUE KEY uq_items_type_external (item_type, external_id),
    KEY idx_items_refreshed (last_refreshed_at, item_id),
    KEY idx_items_type_refreshed (item_type, last_refreshed_at, item_id),
    CONSTRAINT chk_items_type
        CHECK (item_type IN ('song', 'album')),
    CONSTRAINT chk_items_track_count
        CHECK (track_count IS NULL OR track_count >= 0),
    CONSTRAINT chk_items_song_has_no_track_count
        CHECK (item_type <> 'song' OR track_count IS NULL),
    CONSTRAINT chk_items_album_has_no_album_title
        CHECK (item_type <> 'album' OR album_title IS NULL)
);

-- A user can rank each item once. Positions are 1-based.
-- Positions are sequential within songs or albums; contiguous ties share tie_group_id.
-- Re-ranking refreshes added_at. Reordering preserves it. Group IDs are local tokens, not foreign keys.
-- TODO: make tier and score NOT NULL after updating the ranking writes and fixtures.
CREATE TABLE ranked_entries (
    entry_id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL,
    position INT NOT NULL,
    tie_group_id BIGINT NULL DEFAULT NULL,
    tier VARCHAR(8) NULL DEFAULT NULL,
    score DECIMAL(3,1) NULL DEFAULT NULL,
    added_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (entry_id),
    UNIQUE KEY uq_ranked_entries_user_item (user_id, item_id),
    KEY idx_ranked_entries_user_position (user_id, position, entry_id),
    KEY idx_ranked_entries_item_score (item_id, score),
    KEY idx_ranked_entries_added (added_at, item_id, user_id),
    CONSTRAINT fk_ranked_entries_user
        FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_ranked_entries_item
        FOREIGN KEY (item_id) REFERENCES items (item_id),
    CONSTRAINT chk_ranked_entries_position
        CHECK (position >= 1),
    CONSTRAINT chk_ranked_entries_tier
        CHECK (tier IS NULL OR tier IN ('LIKED', 'OKAY', 'DISLIKED')),
    CONSTRAINT chk_ranked_entries_score
        CHECK (score IS NULL OR score BETWEEN 0.0 AND 10.0),
    CONSTRAINT chk_ranked_entries_tier_score
        CHECK (
            tier IS NULL OR score IS NULL
            OR (tier = 'LIKED' AND score BETWEEN 7.0 AND 10.0)
            OR (tier = 'OKAY' AND score BETWEEN 4.0 AND 6.9)
            OR (tier = 'DISLIKED' AND score BETWEEN 0.0 AND 3.9)
        )
);

-- Directed follows; duplicates and self-follows are rejected.
CREATE TABLE follows (
    follower_id BIGINT NOT NULL,
    followee_id BIGINT NOT NULL,
    created_at TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (follower_id, followee_id),
    KEY idx_follows_followee_created (followee_id, created_at),
    KEY idx_follows_follower_created (follower_id, created_at),
    CONSTRAINT fk_follows_follower
        FOREIGN KEY (follower_id) REFERENCES users (user_id),
    CONSTRAINT fk_follows_followee
        FOREIGN KEY (followee_id) REFERENCES users (user_id),
    CONSTRAINT chk_follows_not_self
        CHECK (follower_id <> followee_id)
);

CREATE TABLE rank_events (
    event_id     BIGINT      NOT NULL AUTO_INCREMENT,
    user_id      BIGINT      NOT NULL,
    item_id      BIGINT      NOT NULL,
    event_type   ENUM('add', 'move', 'remove') NOT NULL,
    -- 1-based place within the item's type list (songs and albums are separate lists).
    -- add: new_position only. move: both. remove: old_position only (a removed item has no new rank).
    old_position INT         NULL,
    new_position INT         NULL,
    created_at   DATETIME(3) NOT NULL,                      -- UTC
    PRIMARY KEY (event_id),
    -- Feed queries filter by owner and order by event_id; this serves the 100-followed-accounts case.
    KEY idx_rank_events_user_event (user_id, event_id),
    CONSTRAINT fk_rank_events_user FOREIGN KEY (user_id) REFERENCES users (user_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_rank_events_item FOREIGN KEY (item_id) REFERENCES items (item_id),
    CONSTRAINT chk_rank_events_shape CHECK (
        (event_type = 'add'    AND old_position IS NULL AND new_position IS NOT NULL AND new_position >= 1) OR
        (event_type = 'move'   AND old_position IS NOT NULL AND old_position >= 1 AND new_position IS NOT NULL AND new_position >= 1) OR
        (event_type = 'remove' AND old_position IS NOT NULL AND old_position >= 1 AND new_position IS NULL))
);

-- One row per direction of a match, rebuilt every 6 hours by TasteMatchJob.
CREATE TABLE taste_matches (
    user_id            BIGINT      NOT NULL,
    matched_user_id    BIGINT      NOT NULL,
    shared_liked_count INT         NOT NULL,
    computed_at        DATETIME(3) NOT NULL,                -- UTC
    PRIMARY KEY (user_id, matched_user_id),
    KEY idx_taste_matches_matched (matched_user_id, user_id),
    CONSTRAINT fk_taste_matches_user FOREIGN KEY (user_id) REFERENCES users (user_id),
    CONSTRAINT fk_taste_matches_matched FOREIGN KEY (matched_user_id) REFERENCES users (user_id),
    CONSTRAINT chk_taste_matches_distinct CHECK (user_id <> matched_user_id),
    CONSTRAINT chk_taste_matches_threshold CHECK (shared_liked_count >= 3)
);


CREATE INDEX idx_ranked_entries_item_tier ON ranked_entries (item_id, tier, user_id);
