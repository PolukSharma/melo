package com.melo.explore;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for TC-43 (chart score) and TC-44 (bar chart bands). */
class ChartMathTest {

    // ---- TC-43 ---------------------------------------------------------

    @Test
    void singleRatingIsPulledTowardTheMean() {
        // n=1, average 10, mean 5 -> 60/11
        assertEquals(60.0 / 11.0, ChartMath.chartScore(1, 10.0, 5.0), 1e-9);
        assertEquals(5.45, ChartMath.round2(ChartMath.chartScore(1, 10.0, 5.0)), 1e-9);
    }

    @Test
    void zeroRatingsReturnsTheMean() {
        assertEquals(5.0, ChartMath.chartScore(0, 0.0, 5.0), 1e-9);
    }

    @Test
    void wellRatedItemWithManyRatingsBeatsSingleHighRating() {
        double many = ChartMath.chartScore(50, 8.5, 5.0);
        double one = ChartMath.chartScore(1, 10.0, 5.0);
        assertTrue(many > one);
    }

    @Test
    void rankSortsByWeightedScoreNotRawAverage() {
        ExploreItem single = new ExploreItem(1, "song", "Single", "A", 2020, null, 1, null, 10.0, null);
        ExploreItem popular = new ExploreItem(2, "song", "Popular", "B", 2021, null, 50, null, 8.5, null);
        ExploreItem filler = new ExploreItem(3, "song", "Filler", "C", 2019, null, 20, null, 3.0, null);

        List<ExploreItem> ranked = ExploreService.rank(List.of(single, popular, filler));

        assertEquals(2, ranked.get(0).itemId());
        assertEquals(1, ranked.get(1).itemId());
        assertEquals(3, ranked.get(2).itemId());
    }

    // ---- TC-44 ---------------------------------------------------------

    @Test
    void bandsIncludeTenPointZeroBoundary() {
        assertEquals(9, ChartMath.bandFor(9.9));
        assertEquals(10, ChartMath.bandFor(10.0));
        assertEquals(7, ChartMath.bandFor(7.0));
        assertEquals(0, ChartMath.bandFor(0.0));
        assertEquals(3, ChartMath.bandFor(3.9));
        assertEquals(4, ChartMath.bandFor(4.0));
    }

    @Test
    void scoresNineNineTenSevenSevenGiveExpectedBars() {
        Map<Integer, Integer> sparse = new HashMap<>();
        for (double s : new double[] {9.9, 10.0, 7.0, 7.0}) {
            sparse.merge(ChartMath.bandFor(s), 1, Integer::sum);
        }
        int[] bands = ChartMath.toBands(sparse);
        assertEquals(ChartMath.BAND_COUNT, bands.length);
        assertArrayEquals(new int[] {0, 0, 0, 0, 0, 0, 0, 2, 0, 1, 1}, bands);
    }

    // ---- input validation ---------------------------------------------

    @Test
    void invalidFiltersAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> Scope.parse("everyone"));
        assertThrows(IllegalArgumentException.class, () -> ExploreService.normalizeType("playlist"));
        assertEquals(Scope.ALL, Scope.parse(null));
        assertEquals("song", ExploreService.normalizeType(null));
    }
}
