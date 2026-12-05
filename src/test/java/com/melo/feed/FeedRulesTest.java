package com.melo.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.melo.feed.FeedRules.Paging;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Member 6 owns TC-35 to TC-38 and TC-53; these are the paging rules behind them. */
class FeedRulesTest {

    @Test
    @DisplayName("no parameters means the first page of 50")
    void defaultsToFirstPageOfFifty() throws FeedException {
        Paging paging = FeedRules.paging(null, null, null);
        assertNull(paging.before());
        assertNull(paging.after());
        assertEquals(50, paging.limit());
    }

    @Test
    void blankParametersAreTreatedAsMissing() throws FeedException {
        Paging paging = FeedRules.paging(" ", "", " ");
        assertNull(paging.before());
        assertNull(paging.after());
        assertEquals(50, paging.limit());
    }

    @Test
    @DisplayName("a page never has more than 50 events")
    void limitAboveFiftyIsClamped() throws FeedException {
        assertEquals(50, FeedRules.paging(null, null, "500").limit());
        assertEquals(10, FeedRules.paging(null, null, "10").limit());
        assertEquals(1, FeedRules.paging(null, null, "1").limit());
    }

    @Test
    void invalidLimitIsRejected() {
        for (String bad : new String[] {"0", "-5", "abc", "2.5"}) {
            FeedException e = assertThrows(FeedException.class,
                    () -> FeedRules.paging(null, null, bad));
            assertEquals(400, e.getStatus());
            assertEquals("BAD_REQUEST", e.getCode());
        }
    }

    @Test
    @DisplayName("event-ID cursors parse as positive numbers")
    void cursorsParse() throws FeedException {
        assertEquals(123L, FeedRules.paging("123", null, null).before());
        assertEquals(456L, FeedRules.paging(null, "456", null).after());
    }

    @Test
    void invalidCursorIsRejected() {
        for (String bad : new String[] {"0", "-1", "abc", "1e3", "99999999999999999999"}) {
            assertThrows(FeedException.class, () -> FeedRules.paging(bad, null, null));
            assertThrows(FeedException.class, () -> FeedRules.paging(null, bad, null));
        }
    }

    @Test
    void askingForOlderAndNewerAtOnceIsRejected() {
        FeedException e = assertThrows(FeedException.class,
                () -> FeedRules.paging("10", "20", null));
        assertEquals(400, e.getStatus());
    }
}
