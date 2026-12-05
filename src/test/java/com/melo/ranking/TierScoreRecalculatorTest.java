package com.melo.ranking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TierScoreRecalculatorTest {

    @Test
    @DisplayName("TC-26 to TC-28: recalculates ordered tier levels and gives ties equal scores")
    void recalculatesScoresForOrderedTieGroups() {
        List<TierScoreRecalculator.EntryScore<String>> scores =
                TierScoreRecalculator.recalculate(RankingTier.LIKED,
                        List.of(List.of("first"), List.of("tied-a", "tied-b"), List.of("last")));

        assertEquals(List.of("first", "tied-a", "tied-b", "last"),
                scores.stream().map(TierScoreRecalculator.EntryScore::entry).toList());
        assertEquals(List.of(new BigDecimal("10.0"), new BigDecimal("8.5"),
                        new BigDecimal("8.5"), new BigDecimal("7.0")),
                scores.stream().map(TierScoreRecalculator.EntryScore::score).toList());
    }

    @Test
    @DisplayName("Tier score recalculation: an empty tier has no entries to score")
    void emptyTierReturnsNoScores() {
        assertEquals(List.of(), TierScoreRecalculator.recalculate(RankingTier.OKAY, List.of()));
    }

    @Test
    @DisplayName("Tier score recalculation: rejects missing tiers and invalid groups")
    void rejectsInvalidGroups() {
        assertThrows(IllegalArgumentException.class,
                () -> TierScoreRecalculator.recalculate(null, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> TierScoreRecalculator.recalculate(RankingTier.OKAY, null));
        assertThrows(IllegalArgumentException.class,
                () -> TierScoreRecalculator.recalculate(RankingTier.OKAY, List.of(List.of())));
        assertThrows(IllegalArgumentException.class,
                () -> TierScoreRecalculator.recalculate(RankingTier.OKAY,
                        java.util.Arrays.asList((List<String>) null)));
        assertThrows(IllegalArgumentException.class,
                () -> TierScoreRecalculator.recalculate(RankingTier.OKAY,
                        List.of(java.util.Arrays.asList("item", null))));
    }
}
