package com.melo.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.feed.FeedModels.FeedEvent;
import com.melo.feed.FeedModels.FeedPage;
import com.melo.feed.FeedModels.FeedUser;
import com.melo.feed.FeedRules.Paging;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Paging behavior of {@link FeedService} against a fake DAO that holds events 1..N, so no database
 * is needed. Member 6 owns TC-35 to TC-38 and TC-53.
 */
class FeedServiceTest {

    /** A fake event store with IDs 1..count that honors the DAO's ordering contract. */
    private static final class FakeDao extends RankEventDAO {
        private final int count;
        FeedScope lastScope;
        long lastViewer;

        FakeDao(int count) {
            this.count = count;
        }

        @Override
        public List<FeedEvent> findOlder(Connection conn, FeedScope scope, long viewerId,
                long beforeId, int limit) {
            lastScope = scope;
            lastViewer = viewerId;
            List<FeedEvent> events = new ArrayList<>();
            for (long id = Math.min(count, beforeId - 1); id >= 1 && events.size() < limit; id--) {
                events.add(event(id));
            }
            return events;
        }

        @Override
        public List<FeedEvent> findNewer(Connection conn, FeedScope scope, long viewerId,
                long afterId, int limit) {
            lastScope = scope;
            lastViewer = viewerId;
            List<FeedEvent> events = new ArrayList<>();
            for (long id = afterId + 1; id <= count && events.size() < limit; id++) {
                events.add(event(id));
            }
            return events;
        }
    }

    private static FeedEvent event(long id) {
        return new FeedEvent(id, "add", "2026-12-04T00:00:00Z", new FeedUser(7, "ada"), null,
                null, 1);
    }

    private static FeedService service(FakeDao dao) {
        Connection noop = (Connection) Proxy.newProxyInstance(
                FeedServiceTest.class.getClassLoader(), new Class<?>[] {Connection.class},
                (proxy, method, args) -> null);
        return new FeedService(new com.melo.db.Database() { @Override public Connection connect() { return noop; } }, dao);
    }

    private static List<Long> ids(FeedPage page) {
        return page.events().stream().map(FeedEvent::eventId).collect(Collectors.toList());
    }

    @Test
    @DisplayName("first page is newest first and carries a cursor when more remain")
    void firstPageIsNewestFirstWithCursor() throws Exception {
        FeedPage page = service(new FakeDao(120)).following(1, new Paging(null, null, 50));
        assertEquals(50, page.events().size());
        assertEquals(120L, page.events().get(0).eventId());
        assertEquals(71L, page.events().get(49).eventId());
        assertTrue(page.hasMore());
        assertEquals(71L, page.nextCursor());
    }

    @Test
    @DisplayName("paging by cursor never repeats an event and ends with no cursor")
    void pagingByCursorNeverRepeats() throws Exception {
        FeedService service = service(new FakeDao(120));
        List<Long> seen = new ArrayList<>();
        Long cursor = null;
        int pages = 0;
        do {
            FeedPage page = service.following(1, new Paging(cursor, null, 50));
            seen.addAll(ids(page));
            cursor = page.nextCursor();
            pages++;
        } while (cursor != null);
        assertEquals(3, pages);
        assertEquals(120, seen.size());
        assertEquals(120, seen.stream().distinct().count());
        assertEquals(1L, seen.get(seen.size() - 1));
    }

    @Test
    @DisplayName("a page that is exactly full has no next cursor")
    void exactlyFullLastPageHasNoCursor() throws Exception {
        FeedPage page = service(new FakeDao(50)).following(1, new Paging(null, null, 50));
        assertEquals(50, page.events().size());
        assertFalse(page.hasMore());
        assertNull(page.nextCursor());
    }

    @Test
    @DisplayName("an empty feed is an empty page, not an error")
    void emptyFeedIsEmptyPage() throws Exception {
        FeedPage page = service(new FakeDao(0)).forYou(1, new Paging(null, null, 50));
        assertTrue(page.events().isEmpty());
        assertFalse(page.hasMore());
        assertNull(page.nextCursor());
    }

    @Test
    @DisplayName("polling returns only newer events, newest first, without repeating the cursor")
    void pollingReturnsOnlyNewerEvents() throws Exception {
        FeedPage page = service(new FakeDao(53)).following(1, new Paging(null, 50L, 50));
        assertEquals(List.of(53L, 52L, 51L), ids(page));
        assertFalse(page.hasMore());
        assertNull(page.nextCursor());
    }

    @Test
    @DisplayName("polling with nothing new returns an empty page")
    void pollingWithNothingNewIsEmpty() throws Exception {
        FeedPage page = service(new FakeDao(50)).following(1, new Paging(null, 50L, 50));
        assertTrue(page.events().isEmpty());
        assertFalse(page.hasMore());
    }

    @Test
    @DisplayName("a poll with a backlog returns the oldest unseen events, so polls leave no gap")
    void pollingBacklogHasNoGap() throws Exception {
        FeedService service = service(new FakeDao(160));
        FeedPage first = service.following(1, new Paging(null, 10L, 50));
        assertTrue(first.hasMore());
        assertEquals(60L, first.events().get(0).eventId());
        assertEquals(11L, first.events().get(49).eventId());

        // The next poll continues from the newest event of the first one: nothing skipped.
        FeedPage second = service.following(1, new Paging(null, 60L, 50));
        assertEquals(110L, second.events().get(0).eventId());
        assertEquals(61L, second.events().get(49).eventId());
        assertTrue(second.hasMore());
    }

    @Test
    @DisplayName("each tab reads its own scope for the signed-in user")
    void tabsUseTheirOwnScope() throws Exception {
        FakeDao dao = new FakeDao(1);
        FeedService service = service(dao);
        service.following(9, new Paging(null, null, 50));
        assertEquals(FeedScope.FOLLOWING, dao.lastScope);
        assertEquals(9L, dao.lastViewer);
        service.forYou(4, new Paging(null, null, 50));
        assertEquals(FeedScope.FOR_YOU, dao.lastScope);
        assertEquals(4L, dao.lastViewer);
    }
}
