package com.melo.ranking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.ranking.RankingSession.Choice;
import com.melo.ranking.RankingSession.Step;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Reference group: {@code mvn test -Dgroups=reference}. Needs no database. */
@Tag("reference")
class RankingSessionTest {

    private static final long NEW_ITEM_ID = 1000L;

    /** Item IDs 1..size, best first. The ID at index i is i + 1. */
    private static List<Long> ids(int size) {
        List<Long> list = new ArrayList<>();
        for (long id = 1; id <= size; id++) {
            list.add(id);
        }
        return list;
    }

    @Test
    @DisplayName("TC-15: adding to an empty list needs no comparisons and lands at index 0")
    void emptyListFinishesWithoutComparisons() {
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, new ArrayList<>());

        Step step = session.nextPair();

        assertTrue(step.isFinished());
        assertEquals(0, step.getInsertIndex());
        assertEquals(0, session.getComparisonsMade());
    }

    @Test
    @DisplayName("TC-16: every insertion point in lists of 0 to 100 ends correctly within the bound")
    void everyInsertionPointFinishesWithinTheLogBound() {
        for (int size = 0; size <= 100; size++) {
            List<Long> list = ids(size);
            // ceil(log2(size + 1)) equals the bit length of size.
            int bound = 32 - Integer.numberOfLeadingZeros(size);
            for (int target = 0; target <= size; target++) {
                RankingSession session = new RankingSession(NEW_ITEM_ID, false, list);
                int comparisons = 0;
                Step step = session.nextPair();
                while (!step.isFinished()) {
                    int otherIndex = list.indexOf(step.getOtherItemId());
                    Choice choice = target <= otherIndex ? Choice.NEW : Choice.OTHER;
                    step = session.answer(choice);
                    comparisons++;
                }
                assertEquals(target, step.getInsertIndex(), "size " + size + " target " + target);
                assertTrue(comparisons <= bound,
                        "size " + size + " target " + target + " used " + comparisons);
            }
        }
    }

    @Test
    @DisplayName("TC-17: progress estimate never drops below comparisons already made")
    void progressEstimateCoversComparisonsMade() {
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, ids(7));
        session.nextPair();
        assertEquals(3, session.getEstimatedTotalComparisons());

        session.answer(Choice.OTHER);

        assertEquals(1, session.getComparisonsMade());
        assertTrue(session.getEstimatedTotalComparisons() >= session.getComparisonsMade());
        assertTrue(session.getEstimatedTotalComparisons() <= 3);
    }

    @Test
    @DisplayName("TC-18: a skipped item does not appear again in the session")
    void skippedItemIsNeverShownAgain() {
        List<Long> list = ids(8);
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, list);
        long skipped = session.nextPair().getOtherItemId();

        Step step = session.skip();
        int target = 3;
        while (!step.isFinished()) {
            assertTrue(step.getOtherItemId() != skipped, "Skipped item was shown again");
            int otherIndex = list.indexOf(step.getOtherItemId());
            step = session.answer(target <= otherIndex ? Choice.NEW : Choice.OTHER);
        }
        assertTrue(session.getSkippedItemIds().contains(skipped));
    }

    @Test
    @DisplayName("TC-18: skipping does not count as a comparison")
    void skipsAreNotCountedAsComparisons() {
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, ids(8));
        session.nextPair();

        session.skip();

        assertEquals(0, session.getComparisonsMade());
    }

    @Test
    @DisplayName("TC-20: skipping every candidate finishes at the lower bound without error")
    void skippingEverythingFinishesAtLowerBound() {
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, ids(6));
        Step step = session.nextPair();
        Set<Long> shown = new HashSet<>();

        while (!step.isFinished()) {
            assertTrue(shown.add(step.getOtherItemId()), "Same item shown twice");
            step = session.skip();
        }

        assertEquals(0, step.getInsertIndex());
        assertEquals(session.getLow(), step.getInsertIndex());
        assertEquals(6, shown.size());
    }

    @Test
    @DisplayName("TC-20: skipping everything in a restricted range settles at that range's low end")
    void skippingEverythingInRestrictedRangeUsesItsLowerBound() {
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, ids(8));
        session.restrictRange(2, 5);
        Step step = session.nextPair();

        while (!step.isFinished()) {
            step = session.skip();
        }

        assertEquals(2, step.getInsertIndex());
    }

    @Test
    @DisplayName("TC-21: a re-rank session only compares against the other items")
    void rerankSessionNeverShowsTheItemBeingRanked() {
        List<Long> others = ids(9);
        RankingSession session = new RankingSession(NEW_ITEM_ID, true, others);
        assertTrue(session.isRerank());

        Step step = session.nextPair();
        while (!step.isFinished()) {
            assertTrue(step.getOtherItemId() != NEW_ITEM_ID);
            step = session.answer(Choice.NEW);
        }

        assertEquals(0, step.getInsertIndex());
    }

    @Test
    @DisplayName("TC-24: an abandoned session leaves the caller's list unchanged")
    void abandonedSessionDoesNotTouchTheList() {
        List<Long> list = ids(10);
        List<Long> before = new ArrayList<>(list);
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, list);

        session.nextPair();
        session.answer(Choice.OTHER);
        session.nextPair();
        session.skip();

        assertFalse(session.isFinished());
        assertEquals(before, list);
    }

    @Test
    @DisplayName("Changing the caller's list after construction does not affect the session")
    void sessionKeepsItsOwnCopyOfTheList() {
        List<Long> list = ids(4);
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, list);
        list.clear();

        Step step = session.nextPair();

        assertFalse(step.isFinished());
    }

    @Test
    @DisplayName("TC-28: a tie ends the search directly below the tied item")
    void tieFinishesBelowTheTiedItem() {
        List<Long> list = ids(5);
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, list);
        long shown = session.nextPair().getOtherItemId();
        int shownIndex = list.indexOf(shown);

        Step step = session.answer(Choice.TIE);

        assertTrue(step.isFinished());
        assertEquals(shownIndex + 1, step.getInsertIndex());
        assertEquals(shown, session.getTiedWithItemId().getAsLong());
    }

    @Test
    @DisplayName("A restricted range only compares inside that range")
    void restrictedRangeKeepsComparisonsInsideTheRange() {
        List<Long> list = ids(10);

        RankingSession allNew = new RankingSession(NEW_ITEM_ID, false, list);
        allNew.restrictRange(4, 6);
        assertEquals(4, runAlways(allNew, Choice.NEW, 4, 6, list));

        RankingSession allOther = new RankingSession(NEW_ITEM_ID, false, list);
        allOther.restrictRange(4, 6);
        assertEquals(6, runAlways(allOther, Choice.OTHER, 4, 6, list));
    }

    @Test
    @DisplayName("Invalid input: item already in list, bad range, and out-of-order calls")
    void invalidUsageIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new RankingSession(3L, false, ids(5)));
        assertThrows(IllegalArgumentException.class,
                () -> new RankingSession(NEW_ITEM_ID, false, null));

        RankingSession session = new RankingSession(NEW_ITEM_ID, false, ids(5));
        assertThrows(IllegalArgumentException.class, () -> session.restrictRange(-1, 3));
        assertThrows(IllegalArgumentException.class, () -> session.restrictRange(3, 2));
        assertThrows(IllegalArgumentException.class, () -> session.restrictRange(0, 6));
        assertThrows(IllegalStateException.class, () -> session.answer(Choice.NEW));
        assertThrows(IllegalStateException.class, session::skip);

        session.nextPair();
        assertThrows(IllegalArgumentException.class, () -> session.answer(null));
        assertThrows(IllegalStateException.class, () -> session.restrictRange(0, 3));
    }

    @Test
    @DisplayName("Answering or skipping after the ranking finished is rejected")
    void finishedSessionRejectsFurtherAnswers() {
        RankingSession session = new RankingSession(NEW_ITEM_ID, false, new ArrayList<>());
        Step step = session.nextPair();

        assertTrue(step.isFinished());
        assertThrows(IllegalStateException.class, () -> session.answer(Choice.NEW));
        assertThrows(IllegalStateException.class, session::skip);
        assertThrows(IllegalStateException.class, step::getOtherItemId);
    }

    /** Answers every pair with the same choice and checks each shown item is inside the range. */
    private static int runAlways(RankingSession session, Choice choice, int low, int high,
            List<Long> list) {
        Step step = session.nextPair();
        while (!step.isFinished()) {
            int otherIndex = list.indexOf(step.getOtherItemId());
            assertTrue(otherIndex >= low && otherIndex < high, "Shown index outside range");
            step = session.answer(choice);
        }
        return step.getInsertIndex();
    }
}
