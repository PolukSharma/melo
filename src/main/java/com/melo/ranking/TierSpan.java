package com.melo.ranking;

import java.util.List;

/**
 * Finds the insertion range occupied by a tier in a list ordered Liked, Okay, Disliked.
 */
public final class TierSpan {

    private TierSpan() {
    }

    /**
     * Returns the lower and upper insertion boundaries for {@code selectedTier}.
     *
     * <p>The upper boundary is exclusive for entries in the tier, but both boundaries are valid
     * insertion indexes. If the selected tier is empty, both boundaries point to where it belongs.
     *
     * @throws IllegalArgumentException if the tier list or selected tier is null, contains null,
     *         or is not in tier order
     */
    public static Range forTier(List<RankingTier> orderedTiers, RankingTier selectedTier) {
        if (orderedTiers == null || selectedTier == null) {
            throw new IllegalArgumentException("The ordered tiers and selected tier are required.");
        }

        int previousOrdinal = -1;
        int first = -1;
        int afterLast = -1;
        for (int i = 0; i < orderedTiers.size(); i++) {
            RankingTier tier = orderedTiers.get(i);
            if (tier == null) {
                throw new IllegalArgumentException("The ordered tiers cannot contain null.");
            }
            int ordinal = tier.ordinal();
            if (ordinal < previousOrdinal) {
                throw new IllegalArgumentException("Tiers must be ordered Liked, Okay, Disliked.");
            }
            previousOrdinal = ordinal;
            if (tier == selectedTier) {
                if (first < 0) {
                    first = i;
                }
                afterLast = i + 1;
            }
        }
        if (first >= 0) {
            return new Range(first, afterLast);
        }

        for (int i = 0; i < orderedTiers.size(); i++) {
            if (orderedTiers.get(i).ordinal() > selectedTier.ordinal()) {
                return new Range(i, i);
            }
        }
        return new Range(orderedTiers.size(), orderedTiers.size());
    }

    /** Insertion boundaries for one tier in a zero-based list. */
    public record Range(int low, int high) {
        public Range {
            if (low < 0 || high < low) {
                throw new IllegalArgumentException("Range must satisfy 0 <= low <= high.");
            }
        }
    }
}
