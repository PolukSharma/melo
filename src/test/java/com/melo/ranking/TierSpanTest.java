package com.melo.ranking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TierSpanTest {

    @Test
    @DisplayName("Tier ranges: existing tiers map to their insertion boundaries")
    void findsExistingTierSpan() {
        List<RankingTier> tiers = List.of(RankingTier.LIKED, RankingTier.LIKED,
                RankingTier.OKAY, RankingTier.DISLIKED, RankingTier.DISLIKED);

        assertEquals(new TierSpan.Range(0, 2), TierSpan.forTier(tiers, RankingTier.LIKED));
        assertEquals(new TierSpan.Range(2, 3), TierSpan.forTier(tiers, RankingTier.OKAY));
        assertEquals(new TierSpan.Range(3, 5), TierSpan.forTier(tiers, RankingTier.DISLIKED));
    }

    @Test
    @DisplayName("Tier ranges: an empty tier returns its ordered insertion point")
    void findsInsertionPointForEmptyTier() {
        List<RankingTier> tiers = List.of(RankingTier.LIKED, RankingTier.DISLIKED);

        assertEquals(new TierSpan.Range(1, 1), TierSpan.forTier(tiers, RankingTier.OKAY));
        assertEquals(new TierSpan.Range(0, 1), TierSpan.forTier(tiers, RankingTier.LIKED));
        assertEquals(new TierSpan.Range(1, 2), TierSpan.forTier(tiers, RankingTier.DISLIKED));
        assertEquals(new TierSpan.Range(0, 0), TierSpan.forTier(List.of(), RankingTier.OKAY));
    }

    @Test
    @DisplayName("Tier ranges: rejects null and non-contiguous tier order")
    void rejectsInvalidTierLists() {
        assertThrows(IllegalArgumentException.class,
                () -> TierSpan.forTier(null, RankingTier.OKAY));
        assertThrows(IllegalArgumentException.class,
                () -> TierSpan.forTier(List.of(RankingTier.LIKED), null));
        assertThrows(IllegalArgumentException.class,
                () -> TierSpan.forTier(java.util.Arrays.asList(RankingTier.LIKED, null),
                        RankingTier.OKAY));
        assertThrows(IllegalArgumentException.class,
                () -> TierSpan.forTier(List.of(RankingTier.OKAY, RankingTier.LIKED),
                        RankingTier.OKAY));
    }
}
