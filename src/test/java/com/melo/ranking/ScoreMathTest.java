package com.melo.ranking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ScoreMathTest {

    private static final double DELTA = 0.0001;

    @Test
    @DisplayName("TC-26: top and bottom of a Liked tier of 5 score 10.0 and 7.0")
    void likedTierTopAndBottomHitTheRangeEnds() {
        assertEquals(10.0, ScoreMath.score(RankingTier.LIKED, 0, 5), DELTA);
        assertEquals(7.0, ScoreMath.score(RankingTier.LIKED, 4, 5), DELTA);
    }

    @Test
    @DisplayName("TC-26: a single item in a tier scores the tier maximum")
    void singleItemScoresTierMaximum() {
        assertEquals(10.0, ScoreMath.score(RankingTier.LIKED, 0, 1), DELTA);
        assertEquals(6.9, ScoreMath.score(RankingTier.OKAY, 0, 1), DELTA);
        assertEquals(3.9, ScoreMath.score(RankingTier.DISLIKED, 0, 1), DELTA);
    }

    @Test
    @DisplayName("TC-26: middle ranks are spread evenly and rounded half up")
    void middleRanksAreEvenlySpread() {
        double[] expected = {10.0, 9.3, 8.5, 7.8, 7.0};
        for (int rank = 0; rank < expected.length; rank++) {
            assertEquals(expected[rank], ScoreMath.score(RankingTier.LIKED, rank, 5), DELTA);
        }
    }

    @Test
    @DisplayName("TC-27: every Okay and Disliked position in a tier of 10 stays inside its range")
    void okayAndDislikedScoresStayInsideTheirRanges() {
        double previousOkay = Double.MAX_VALUE;
        double previousDisliked = Double.MAX_VALUE;
        for (int rank = 0; rank < 10; rank++) {
            double okay = ScoreMath.score(RankingTier.OKAY, rank, 10);
            double disliked = ScoreMath.score(RankingTier.DISLIKED, rank, 10);
            assertTrue(okay >= 4.0 && okay <= 6.9, "Okay score out of range: " + okay);
            assertTrue(disliked >= 0.0 && disliked <= 3.9, "Disliked score out of range: " + disliked);
            assertTrue(okay <= previousOkay, "Okay scores must not increase down the list");
            assertTrue(disliked <= previousDisliked, "Disliked scores must not increase down the list");
            previousOkay = okay;
            previousDisliked = disliked;
        }
        assertEquals(6.9, ScoreMath.score(RankingTier.OKAY, 0, 10), DELTA);
        assertEquals(4.0, ScoreMath.score(RankingTier.OKAY, 9, 10), DELTA);
        assertEquals(3.9, ScoreMath.score(RankingTier.DISLIKED, 0, 10), DELTA);
        assertEquals(0.0, ScoreMath.score(RankingTier.DISLIKED, 9, 10), DELTA);
    }

    @Test
    @DisplayName("TC-28: items at the same rank level in a tier get the same score")
    void tiedItemsShareOneScore() {
        double first = ScoreMath.score(RankingTier.OKAY, 2, 6);
        double second = ScoreMath.score(RankingTier.OKAY, 2, 6);
        assertEquals(first, second, DELTA);
    }

    @Test
    @DisplayName("Invalid input is rejected")
    void invalidInputIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> ScoreMath.score(null, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> ScoreMath.score(RankingTier.LIKED, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> ScoreMath.score(RankingTier.LIKED, -1, 3));
        assertThrows(IllegalArgumentException.class, () -> ScoreMath.score(RankingTier.LIKED, 3, 3));
    }
}
