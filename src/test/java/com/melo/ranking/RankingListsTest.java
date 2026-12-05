package com.melo.ranking;

import com.melo.ranking.RankingLists.Row;
import com.melo.search.ItemJson;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RankingListsTest {
    static Row row(long id, RankingTier tier, Long tie) {
        return new Row(id, new ItemJson(id, "song", "Song " + id, "Artist", null, 2000, null, null, true), tier, tie, null);
    }
    private static List<Long> ids(List<Row> rows) { return rows.stream().map(Row::id).toList(); }

    @Test void insertionKeepsTiersInOrderAndLeavesUnratedRowsUnrated() {
        var rows = RankingLists.insert(List.of(row(1, RankingTier.LIKED, null), row(2, RankingTier.OKAY, null),
                row(3, RankingTier.DISLIKED, null), row(4, null, null)), row(5, RankingTier.OKAY, null), 1, null);
        assertEquals(List.of(1L, 2L, 5L, 3L, 4L), ids(rows));
        assertEquals(6.9, rows.get(1).score().doubleValue());
        assertEquals(4.0, rows.get(2).score().doubleValue());
        assertNull(rows.get(4).score());
    }

    @Test void aTieJoinsTheWholeGroupAndSharesItsScore() {
        var rows = RankingLists.insert(List.of(row(1, RankingTier.LIKED, 90L), row(2, RankingTier.LIKED, 90L),
                row(3, RankingTier.LIKED, null)), row(4, RankingTier.LIKED, null), 1, 1L);
        assertEquals(List.of(1L, 2L, 4L, 3L), ids(rows));
        assertEquals(rows.get(0).score(), rows.get(2).score());
        assertEquals(10.0, rows.get(0).score().doubleValue());
        assertEquals(7.0, rows.get(3).score().doubleValue());
    }

    @Test void rerankingOneTiedItemDoesNotMoveItsFormerPartnersToTheNewTier() {
        var rows = RankingLists.insert(List.of(row(1, RankingTier.LIKED, 90L), row(2, RankingTier.LIKED, 90L)),
                row(1, RankingTier.OKAY, null), 0, null);
        assertEquals(List.of(2L, 1L), ids(rows));
        assertEquals(RankingTier.LIKED, rows.get(0).tier());
        assertNull(rows.get(0).tieGroup());
        assertEquals(RankingTier.OKAY, rows.get(1).tier());
    }

    @Test void movingAnItemCannotSplitAnotherTieGroup() {
        var rows = RankingLists.move(List.of(row(1, RankingTier.LIKED, null), row(2, RankingTier.LIKED, 90L),
                row(3, RankingTier.LIKED, 90L), row(4, RankingTier.LIKED, null)), 1, 3);
        assertEquals(List.of(2L, 3L, 1L, 4L), ids(rows));
        assertEquals(rows.get(0).score(), rows.get(1).score());
    }

    @Test void movingAcrossTiersRequiresReranking() {
        assertThrows(IllegalArgumentException.class, () -> RankingLists.move(
                List.of(row(1, RankingTier.LIKED, null), row(2, RankingTier.OKAY, null)), 1, 2));
    }

    @Test void removingATiePartnerCleansUpTheSingleton() {
        var rows = RankingLists.rescore(RankingLists.without(
                List.of(row(1, RankingTier.LIKED, 90L), row(2, RankingTier.LIKED, 90L)), 1));
        assertNull(rows.get(0).tieGroup());
        assertEquals(10.0, rows.get(0).score().doubleValue());
    }

    @Test void everyInsertionBoundaryWorksWithTheJavaComparisonAlgorithm() {
        for (int size = 0; size <= 40; size++) {
            final int count = size;
            List<Row> original = java.util.stream.IntStream.range(0, count)
                    .mapToObj(i -> row(i + 1, RankingTier.LIKED, null)).toList();
            for (int target = 0; target <= size; target++) {
                RankingSession session = new RankingSession(1000, false, ids(original));
                var step = session.nextPair();
                while (!step.isFinished()) {
                    int other = RankingLists.indexOf(original, step.getOtherItemId());
                    step = session.answer(target <= other ? RankingSession.Choice.NEW : RankingSession.Choice.OTHER);
                }
                var result = RankingLists.insert(original, row(1000, RankingTier.LIKED, null), step.getInsertIndex(), null);
                assertEquals(target, RankingLists.indexOf(result, 1000));
            }
        }
    }
}
