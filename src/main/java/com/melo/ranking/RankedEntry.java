package com.melo.ranking;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

/**
 * Persisted ranking data for one user-item pair. Positions are 1-based, as in the database.
 *
 * <p>Durable ties use ranked_entries.tie_group_id. RankingService exposes tie groups in its list DTO.
 */
public record RankedEntry(long entryId, long userId, long itemId, int position,
        RankingTier tier, BigDecimal score, Instant addedAt) {

    public RankedEntry {
        if (entryId <= 0 || userId <= 0 || itemId <= 0) {
            throw new IllegalArgumentException("Entry, user, and item IDs must be positive.");
        }
        if (position < 1) {
            throw new IllegalArgumentException("Database positions are 1-based.");
        }
        if (tier == null || score == null || addedAt == null) {
            throw new IllegalArgumentException("Tier, score, and addedAt are required.");
        }
        try {
            score = score.setScale(1, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException("Scores must have at most one decimal place.", e);
        }
        if (score.compareTo(BigDecimal.valueOf(tier.getMinScore())) < 0
                || score.compareTo(BigDecimal.valueOf(tier.getMaxScore())) > 0) {
            throw new IllegalArgumentException("Score must be inside the selected tier's range.");
        }
    }
}
