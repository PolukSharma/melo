package com.melo.ranking;

/**
 * Starting tier a user picks when they begin rating an item.
 * Score ranges come from Design Document section 3.1.
 */
public enum RankingTier {
    LIKED(7.0, 10.0),
    OKAY(4.0, 6.9),
    DISLIKED(0.0, 3.9);

    private final double minScore;
    private final double maxScore;

    RankingTier(double minScore, double maxScore) {
        this.minScore = minScore;
        this.maxScore = maxScore;
    }

    public double getMinScore() {
        return minScore;
    }

    public double getMaxScore() {
        return maxScore;
    }
}
