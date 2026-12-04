package com.melo.explore;

import java.util.Map;

/**
 * Pure calculations for Explore and the charts (no DB, no servlet code) so they
 * can be unit tested directly. Covers TC-43 and TC-44.
 */
public final class ChartMath {

    /** Prior weight C from the design doc (section 3.4). */
    public static final double C = 10.0;

    /** Whole-number bands 0..10 inclusive (11 bars). */
    public static final int BAND_COUNT = 11;

    private ChartMath() {}

    /**
     * chart score = (n * avg + C * m) / (n + C).
     * With n = 0 this reduces to m, as TC-43 requires.
     */
    public static double chartScore(long n, double averageScore, double meanAll) {
        if (n <= 0) {
            return meanAll;
        }
        return (n * averageScore + C * meanAll) / (n + C);
    }

    /** Band for a score: FLOOR(score), with 10.0 landing in its own band 10. */
    public static int bandFor(double score) {
        int band = (int) Math.floor(score);
        return Math.max(0, Math.min(BAND_COUNT - 1, band));
    }

    /** Expand sparse {band -> count} rows into a dense array of 11 counts. */
    public static int[] toBands(Map<Integer, Integer> sparse) {
        int[] bands = new int[BAND_COUNT];
        for (Map.Entry<Integer, Integer> e : sparse.entrySet()) {
            bands[Math.max(0, Math.min(BAND_COUNT - 1, e.getKey()))] += e.getValue();
        }
        return bands;
    }

    /** Round to one decimal for display values sent to the browser. */
    public static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    /** Round to two decimals (chart scores). */
    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
