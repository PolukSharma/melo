package com.melo.ranking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RankedEntryTest {

    @Test
    @DisplayName("Ranked entry: accepts a valid one-based position and tier score")
    void acceptsValidEntry() {
        RankedEntry entry = new RankedEntry(1, 2, 3, 1, RankingTier.LIKED,
                new BigDecimal("10.0"), Instant.EPOCH);

        assertEquals(1, entry.position());
        assertEquals(new BigDecimal("10.0"), entry.score());
    }

    @Test
    @DisplayName("Ranked entry: rejects invalid IDs, positions, and tier scores")
    void rejectsInvalidValues() {
        Instant addedAt = Instant.EPOCH;
        assertThrows(IllegalArgumentException.class, () -> new RankedEntry(0, 2, 3, 1,
                RankingTier.LIKED, new BigDecimal("10.0"), addedAt));
        assertThrows(IllegalArgumentException.class, () -> new RankedEntry(1, 2, 3, 0,
                RankingTier.LIKED, new BigDecimal("10.0"), addedAt));
        assertThrows(IllegalArgumentException.class, () -> new RankedEntry(1, 2, 3, 1,
                RankingTier.OKAY, new BigDecimal("7.0"), addedAt));
        assertThrows(IllegalArgumentException.class, () -> new RankedEntry(1, 2, 3, 1,
                RankingTier.LIKED, new BigDecimal("9.25"), addedAt));
    }
}
