-- PROPOSAL from Member 6 (feed) for Member 8 to merge into database/schema.sql.
-- The repository has no schema.sql yet, so these names are the ones the feed code uses.
-- Match the id column types to users.user_id and items.item_id when merging.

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
        (event_type = 'add'    AND old_position IS NULL     AND new_position >= 1) OR
        (event_type = 'move'   AND old_position >= 1        AND new_position >= 1) OR
        (event_type = 'remove' AND old_position >= 1        AND new_position IS NULL))
);

-- One row per direction of a match, rebuilt every 6 hours by TasteMatchJob.
CREATE TABLE taste_matches (
    user_id            BIGINT      NOT NULL,
    matched_user_id    BIGINT      NOT NULL,
    shared_liked_count INT         NOT NULL,
    computed_at        DATETIME(3) NOT NULL,                -- UTC
    PRIMARY KEY (user_id, matched_user_id),
    KEY idx_taste_matches_matched (matched_user_id, user_id),
    CONSTRAINT fk_taste_matches_user FOREIGN KEY (user_id) REFERENCES users (user_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_taste_matches_matched FOREIGN KEY (matched_user_id) REFERENCES users (user_id)
        ON DELETE CASCADE,
    CONSTRAINT chk_taste_matches_distinct CHECK (user_id <> matched_user_id),
    CONSTRAINT chk_taste_matches_threshold CHECK (shared_liked_count >= 3)
);

-- Needed by TasteMatchJob (assumes ranked_entries.tier stores LIKED / OKAY / DISLIKED):
-- CREATE INDEX idx_ranked_entries_item_tier ON ranked_entries (item_id, tier, user_id);
