package com.melo.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Member 6 owns TC-35 to TC-38 and TC-53; the event shapes here are what those feeds render. */
class RankEventTest {

    @Test
    @DisplayName("an add event carries only a new position")
    void addCarriesOnlyNewPosition() {
        RankEvent event = RankEvent.added(1, 2, 3);
        assertEquals(RankEventType.ADD, event.type());
        assertNull(event.oldPosition());
        assertEquals(3, event.newPosition());
    }

    @Test
    @DisplayName("a move event carries both positions")
    void moveCarriesBothPositions() {
        RankEvent event = RankEvent.moved(1, 2, 5, 2);
        assertEquals(5, event.oldPosition());
        assertEquals(2, event.newPosition());
    }

    @Test
    @DisplayName("a remove event has no new position, so no new rank is invented")
    void removeHasNoNewPosition() {
        RankEvent event = RankEvent.removed(1, 2, 4);
        assertEquals(4, event.oldPosition());
        assertNull(event.newPosition());
    }

    @Test
    void addWithAnOldPositionIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new RankEvent(1, 2, RankEventType.ADD, 1, 2));
    }

    @Test
    void removeWithANewPositionIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new RankEvent(1, 2, RankEventType.REMOVE, 1, 2));
    }

    @Test
    void moveMissingAPositionIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new RankEvent(1, 2, RankEventType.MOVE, null, 2));
        assertThrows(IllegalArgumentException.class,
                () -> new RankEvent(1, 2, RankEventType.MOVE, 2, null));
    }

    @Test
    void positionsAreOneBased() {
        assertThrows(IllegalArgumentException.class, () -> RankEvent.added(1, 2, 0));
        assertThrows(IllegalArgumentException.class, () -> RankEvent.moved(1, 2, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> RankEvent.removed(1, 2, -1));
    }

    @Test
    void idsMustBePositive() {
        assertThrows(IllegalArgumentException.class, () -> RankEvent.added(0, 2, 1));
        assertThrows(IllegalArgumentException.class, () -> RankEvent.added(1, 0, 1));
    }

    @Test
    void missingTypeIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new RankEvent(1, 2, null, null, 1));
    }

    @Test
    void typeParsesFromItsStoredValueInAnyCase() {
        assertEquals(RankEventType.MOVE, RankEventType.fromDbValue("MOVE"));
        assertEquals("remove", RankEventType.REMOVE.dbValue());
        assertThrows(IllegalArgumentException.class, () -> RankEventType.fromDbValue("rename"));
        assertThrows(IllegalArgumentException.class, () -> RankEventType.fromDbValue(null));
    }
}
