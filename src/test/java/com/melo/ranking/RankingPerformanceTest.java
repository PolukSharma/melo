package com.melo.ranking;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * TC-52 (in-memory part): every comparison pair must be produced in under 1 second. The ranking
 * session does no database work between answers, so this measures the real per-answer cost.
 */
@Tag("reference")
class RankingPerformanceTest {

    @Test
    @DisplayName("TC-52: 1,000 answers across ranking sessions each take under 1 second")
    void everyPairIsFast() {
        List<Long> list = new ArrayList<>();
        for (long id = 1; id <= 100; id++) {
            list.add(id);
        }
        long slowest = 0;
        int answers = 0;
        while (answers < 1000) {
            RankingSession session = new RankingSession(1000L, false, list);
            long start = System.nanoTime();
            RankingSession.Step step = session.nextPair();
            slowest = Math.max(slowest, System.nanoTime() - start);
            while (!step.isFinished() && answers < 1000) {
                start = System.nanoTime();
                step = session.answer(answers % 2 == 0
                        ? RankingSession.Choice.NEW : RankingSession.Choice.OTHER);
                slowest = Math.max(slowest, System.nanoTime() - start);
                answers++;
            }
        }
        assertTrue(slowest < 1_000_000_000L, "Slowest pair took " + slowest / 1_000_000 + " ms");
    }
}
