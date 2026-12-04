package com.melo.ranking;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure score math for ranked entries (no DB, no servlet types).
 *
 * <p>A tier's items are spread evenly from the tier maximum (top rank) to the tier minimum
 * (bottom rank). Tied items occupy one rank level, so they get the same score.
 */
public final class ScoreMath {

    private static final int SCORE_SCALE = 1;
    private static final int DIVISION_SCALE = 10;

    private ScoreMath() {
    }

    /**
     * Returns the score for one rank level inside a tier.
     *
     * @param tier       tier the item belongs to
     * @param rankInTier 0-based rank level inside the tier, 0 being the best
     * @param tierSize   number of distinct rank levels in the tier (tied items count once)
     * @return score rounded half-up to one decimal, inside the tier's range
     */
    public static double score(RankingTier tier, int rankInTier, int tierSize) {
        if (tier == null) {
            throw new IllegalArgumentException("Tier is required.");
        }
        if (tierSize < 1) {
            throw new IllegalArgumentException("Tier size must be at least 1.");
        }
        if (rankInTier < 0 || rankInTier >= tierSize) {
            throw new IllegalArgumentException("Rank must be between 0 and tierSize - 1.");
        }
        // BigDecimal avoids binary rounding surprises such as 9.25 becoming 9.2.
        BigDecimal max = BigDecimal.valueOf(tier.getMaxScore());
        if (tierSize == 1) {
            return max.doubleValue();
        }
        BigDecimal min = BigDecimal.valueOf(tier.getMinScore());
        BigDecimal drop = max.subtract(min)
                .multiply(BigDecimal.valueOf(rankInTier))
                .divide(BigDecimal.valueOf(tierSize - 1L), DIVISION_SCALE, RoundingMode.HALF_UP);
        return max.subtract(drop).setScale(SCORE_SCALE, RoundingMode.HALF_UP).doubleValue();
    }
}
