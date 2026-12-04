package com.melo.ranking;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;

/**
 * In-memory state of one add or re-rank, using binary insertion (Design Document section 3.1).
 *
 * <p>Pure logic: no database and no servlet types. The service loads the user's ordered item IDs
 * for one item type once, builds a session, and writes to the database only when the session
 * finishes. An abandoned session therefore changes nothing.
 *
 * <p>Indexes are 0-based here. The service adds 1 when it writes positions to the database.
 * For a re-rank, the list passed in must not contain the item being re-ranked.
 *
 * <p>Methods are synchronized because the session lives in the HTTP session, where two
 * requests (for example two tabs) can arrive at the same time.
 */
public class RankingSession {

    /** The user's answer to one comparison. */
    public enum Choice {
        /** The new item is preferred, so it goes above the shown item. */
        NEW,
        /** The shown item is preferred, so the new item goes below it. */
        OTHER,
        /** The two items are tied. */
        TIE
    }

    /** Either the next item to compare against or the final insertion index. */
    public static final class Step {
        private final boolean finished;
        private final long otherItemId;
        private final int insertIndex;

        private Step(boolean finished, long otherItemId, int insertIndex) {
            this.finished = finished;
            this.otherItemId = otherItemId;
            this.insertIndex = insertIndex;
        }

        static Step compare(long otherItemId) {
            return new Step(false, otherItemId, -1);
        }

        static Step finish(int insertIndex) {
            return new Step(true, -1L, insertIndex);
        }

        public boolean isFinished() {
            return finished;
        }

        /** Item the new item is compared against. Only valid while not finished. */
        public long getOtherItemId() {
            if (finished) {
                throw new IllegalStateException("Ranking is finished; there is no pair.");
            }
            return otherItemId;
        }

        /** 0-based index where the new item belongs. Only valid once finished. */
        public int getInsertIndex() {
            if (!finished) {
                throw new IllegalStateException("Ranking is not finished yet.");
            }
            return insertIndex;
        }
    }

    private final long newItemId;
    private final boolean rerank;
    private final List<Long> orderedList;
    private final Set<Long> skippedItemIds = new HashSet<>();
    private int low;
    private int high;
    private int pendingIndex = -1;
    private int comparisonsMade;
    private boolean finished;
    private int insertIndex = -1;
    private Long tiedWithItemId;

    /**
     * @param newItemId   item being added or re-ranked
     * @param rerank      true when the item is being re-ranked
     * @param orderedList item IDs of one type, best first, without the item being ranked
     */
    public RankingSession(long newItemId, boolean rerank, List<Long> orderedList) {
        if (orderedList == null) {
            throw new IllegalArgumentException("The ordered list is required.");
        }
        if (orderedList.contains(newItemId)) {
            throw new IllegalArgumentException("The item is already in the list being searched.");
        }
        this.newItemId = newItemId;
        this.rerank = rerank;
        // Copy so later changes by the caller cannot corrupt an in-progress search.
        this.orderedList = Collections.unmodifiableList(new ArrayList<>(orderedList));
        this.low = 0;
        this.high = this.orderedList.size();
    }

    /**
     * Limits the search to positions {@code [low, high]}, for example to the span of the tier the
     * user chose. Must be called before the first comparison.
     */
    public synchronized void restrictRange(int newLow, int newHigh) {
        if (finished || pendingIndex >= 0 || comparisonsMade > 0 || !skippedItemIds.isEmpty()) {
            throw new IllegalStateException("The range can only be set before ranking starts.");
        }
        if (newLow < 0 || newHigh < newLow || newHigh > orderedList.size()) {
            throw new IllegalArgumentException("Range must satisfy 0 <= low <= high <= list size.");
        }
        this.low = newLow;
        this.high = newHigh;
    }

    /** Returns the next pair to show, or the final position when no pair is left. */
    public synchronized Step nextPair() {
        if (finished) {
            return Step.finish(insertIndex);
        }
        if (low < high) {
            int mid = (low + high) / 2;
            int candidate = nearestUnskipped(mid);
            if (candidate >= 0) {
                pendingIndex = candidate;
                return Step.compare(orderedList.get(candidate));
            }
        }
        // Range is empty, or every candidate in it was skipped: settle at the lower bound.
        return finish(low);
    }

    /** Applies the user's answer to the pair returned by the last {@link #nextPair()}. */
    public synchronized Step answer(Choice choice) {
        if (choice == null) {
            throw new IllegalArgumentException("A choice is required.");
        }
        requirePendingComparison();
        int answeredIndex = pendingIndex;
        pendingIndex = -1;
        comparisonsMade++;
        if (choice == Choice.NEW) {
            high = answeredIndex;
        } else if (choice == Choice.OTHER) {
            low = answeredIndex + 1;
        } else {
            // A tie ends the search: the new item sits directly below the item it tied with.
            tiedWithItemId = orderedList.get(answeredIndex);
            return finish(answeredIndex + 1);
        }
        return nextPair();
    }

    /** Skips the pending pair. The shown item is excluded for the rest of this session. */
    public synchronized Step skip() {
        requirePendingComparison();
        skippedItemIds.add(orderedList.get(pendingIndex));
        pendingIndex = -1;
        return nextPair();
    }

    public synchronized long getNewItemId() {
        return newItemId;
    }

    public synchronized boolean isRerank() {
        return rerank;
    }

    public synchronized boolean isFinished() {
        return finished;
    }

    public synchronized int getLow() {
        return low;
    }

    public synchronized int getHigh() {
        return high;
    }

    public synchronized int getPendingIndex() {
        return pendingIndex;
    }

    public synchronized Set<Long> getSkippedItemIds() {
        return Collections.unmodifiableSet(new HashSet<>(skippedItemIds));
    }

    /** Item the new item tied with, if the user chose a tie. */
    public synchronized OptionalLong getTiedWithItemId() {
        return tiedWithItemId == null ? OptionalLong.empty() : OptionalLong.of(tiedWithItemId);
    }

    /** Number of answered comparisons (skips are not counted). */
    public synchronized int getComparisonsMade() {
        return comparisonsMade;
    }

    /** Answered comparisons plus the worst case still needed, for "Step 2 of about 4" text. */
    public synchronized int getEstimatedTotalComparisons() {
        if (finished) {
            return comparisonsMade;
        }
        int remainingRange = high - low;
        return comparisonsMade + (32 - Integer.numberOfLeadingZeros(remainingRange));
    }

    private void requirePendingComparison() {
        if (finished || pendingIndex < 0) {
            throw new IllegalStateException("No comparison is pending.");
        }
    }

    private Step finish(int index) {
        finished = true;
        insertIndex = index;
        pendingIndex = -1;
        return Step.finish(index);
    }

    /** Nearest index to {@code mid} inside {@code [low, high)} that is not skipped, or -1. */
    private int nearestUnskipped(int mid) {
        for (int offset = 0; mid - offset >= low || mid + offset < high; offset++) {
            int below = mid - offset;
            if (below >= low && !isSkipped(below)) {
                return below;
            }
            int above = mid + offset;
            if (offset > 0 && above < high && !isSkipped(above)) {
                return above;
            }
        }
        return -1;
    }

    private boolean isSkipped(int index) {
        return skippedItemIds.contains(orderedList.get(index));
    }
}
