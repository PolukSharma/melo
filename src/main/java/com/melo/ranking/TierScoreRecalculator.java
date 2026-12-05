package com.melo.ranking;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Recalculates scores for ordered tie groups within one tier.
 *
 * <p>Each inner list represents one rank level. Persisted tie-group representation is deliberately
 * left to the database contract; callers provide groups in best-to-worst order.
 */
public final class TierScoreRecalculator {

    private TierScoreRecalculator() {
    }

    /**
     * Returns one score per entry, preserving group and entry order.
     *
     * @throws IllegalArgumentException if the tier or group structure is invalid
     */
    public static <T> List<EntryScore<T>> recalculate(RankingTier tier,
            List<? extends List<T>> orderedTieGroups) {
        if (tier == null || orderedTieGroups == null) {
            throw new IllegalArgumentException("Tier and ordered tie groups are required.");
        }
        if (orderedTieGroups.isEmpty()) {
            return List.of();
        }

        List<EntryScore<T>> result = new ArrayList<>();
        for (int rank = 0; rank < orderedTieGroups.size(); rank++) {
            List<T> group = orderedTieGroups.get(rank);
            if (group == null || group.isEmpty() || group.stream().anyMatch(entry -> entry == null)) {
                throw new IllegalArgumentException("Tie groups must contain at least one entry.");
            }
            BigDecimal score = BigDecimal.valueOf(
                    ScoreMath.score(tier, rank, orderedTieGroups.size()));
            for (T entry : group) {
                result.add(new EntryScore<>(entry, score));
            }
        }
        return List.copyOf(result);
    }

    /** An entry and its recalculated one-decimal score. */
    public record EntryScore<T>(T entry, BigDecimal score) {
    }
}
