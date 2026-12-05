package com.melo.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.feed.FeedModels.FeedEvent;
import com.melo.feed.FeedModels.FeedPage;
import com.melo.feed.FeedRules.Paging;
import com.melo.social.ConnectionSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Feed queries and event writes against the melo_test database (skipped when MELO_DB_URL does not
 * point at it). Member 6 owns TC-35 to TC-38 and TC-53.
 */
class RankEventDAOTest {

    private final RankEventDAO dao = new RankEventDAO();
    private ConnectionSource source;
    private FeedService service;
    private long viewer;

    @BeforeEach
    void setUp() throws SQLException {
        source = FeedTestDb.source();
        FeedTestDb.reset(source);
        service = new FeedService(source, dao);
        viewer = FeedTestDb.user(source, "viewer", true);
    }

    private long record(RankEvent event) throws SQLException {
        try (Connection conn = source.get()) {
            return dao.insert(conn, event);
        }
    }

    private List<Long> ids(FeedPage page) {
        return page.events().stream().map(FeedEvent::eventId).collect(Collectors.toList());
    }

    private Paging firstPage() {
        return new Paging(null, null, 50);
    }

    @Test
    @DisplayName("the Following feed shows followed users' add, move, and remove events newest first")
    void followingFeedShowsFollowedUsersNewestFirst() throws SQLException {
        long alice = FeedTestDb.user(source, "alice", true);
        long song = FeedTestDb.item(source, "song", "Karma Police", "Radiohead");
        FeedTestDb.follow(source, viewer, alice);
        long added = record(RankEvent.added(alice, song, 3));
        long moved = record(RankEvent.moved(alice, song, 3, 1));
        long removed = record(RankEvent.removed(alice, song, 1));

        FeedPage page = service.following(viewer, firstPage());

        assertEquals(List.of(removed, moved, added), ids(page));
        FeedEvent move = page.events().get(1);
        assertEquals("move", move.type());
        assertEquals("alice", move.user().username());
        assertEquals("Karma Police", move.item().title());
        assertEquals("Radiohead", move.item().artist());
        assertEquals(3, move.oldRank());
        assertEquals(1, move.newRank());
        assertTrue(move.createdAt().endsWith("Z"), "timestamps are UTC instants");
    }

    @Test
    @DisplayName("a removed item shows no new rank but keeps its details")
    void removeEventHasNoNewRank() throws SQLException {
        long alice = FeedTestDb.user(source, "alice", true);
        long song = FeedTestDb.item(source, "song", "Paranoid Android", "Radiohead");
        FeedTestDb.follow(source, viewer, alice);
        record(RankEvent.removed(alice, song, 2));

        FeedEvent event = service.following(viewer, firstPage()).events().get(0);

        assertEquals("remove", event.type());
        assertEquals(2, event.oldRank());
        assertNull(event.newRank());
        assertEquals("Paranoid Android", event.item().title());
    }

    @Test
    @DisplayName("the Following feed leaves out users the viewer does not follow, and the viewer")
    void followingFeedExcludesOtherUsers() throws SQLException {
        long alice = FeedTestDb.user(source, "alice", true);
        long bob = FeedTestDb.user(source, "bob", true);
        long song = FeedTestDb.item(source, "song", "Song", "Artist");
        FeedTestDb.follow(source, viewer, alice);
        long fromAlice = record(RankEvent.added(alice, song, 1));
        record(RankEvent.added(bob, song, 1));
        record(RankEvent.added(viewer, song, 1));

        assertEquals(List.of(fromAlice), ids(service.following(viewer, firstPage())));
    }

    @Test
    @DisplayName("a feed with no activity is an empty page")
    void emptyFeed() throws SQLException {
        FeedPage page = service.following(viewer, firstPage());
        assertTrue(page.events().isEmpty());
        assertFalse(page.hasMore());
        assertTrue(service.forYou(viewer, firstPage()).events().isEmpty());
    }

    @Test
    @DisplayName("For You shows matched public users and hides matched followers-only users")
    void forYouAppliesVisibilityPolicy() throws SQLException {
        long publicUser = FeedTestDb.user(source, "pat", true);
        long privateUser = FeedTestDb.user(source, "quinn", false);
        long song = FeedTestDb.item(source, "song", "Song", "Artist");
        FeedTestDb.match(source, viewer, publicUser);
        FeedTestDb.match(source, viewer, privateUser);
        long visible = record(RankEvent.added(publicUser, song, 1));
        record(RankEvent.added(privateUser, song, 2));

        assertEquals(List.of(visible), ids(service.forYou(viewer, firstPage())));
    }

    @Test
    @DisplayName("a followers-only user's activity appears as soon as the viewer follows them")
    void followingAPrivateUserRevealsTheirActivity() throws SQLException {
        long privateUser = FeedTestDb.user(source, "quinn", false);
        long song = FeedTestDb.item(source, "song", "Song", "Artist");
        FeedTestDb.match(source, viewer, privateUser);
        long event = record(RankEvent.added(privateUser, song, 1));
        assertTrue(service.forYou(viewer, firstPage()).events().isEmpty());

        FeedTestDb.follow(source, viewer, privateUser);

        assertEquals(List.of(event), ids(service.forYou(viewer, firstPage())));
        assertEquals(List.of(event), ids(service.following(viewer, firstPage())));
    }

    @Test
    @DisplayName("For You only lists the viewer's own matches")
    void forYouOnlyUsesTheViewersMatches() throws SQLException {
        long pat = FeedTestDb.user(source, "pat", true);
        long sam = FeedTestDb.user(source, "sam", true);
        long song = FeedTestDb.item(source, "song", "Song", "Artist");
        FeedTestDb.match(source, sam, pat); // pat matches sam, not the viewer
        record(RankEvent.added(pat, song, 1));

        assertTrue(service.forYou(viewer, firstPage()).events().isEmpty());
    }

    @Test
    @DisplayName("an event rolled back with its ranking change never reaches a feed")
    void rolledBackEventIsNotVisible() throws SQLException {
        long alice = FeedTestDb.user(source, "alice", true);
        long song = FeedTestDb.item(source, "song", "Song", "Artist");
        FeedTestDb.follow(source, viewer, alice);
        try (Connection conn = source.get()) {
            conn.setAutoCommit(false);
            dao.insert(conn, RankEvent.added(alice, song, 1));
            conn.rollback();
        }

        assertTrue(service.following(viewer, firstPage()).events().isEmpty());
    }

    @Test
    @DisplayName("paging back with the cursor never repeats or skips an event")
    void olderPagesNeverRepeat() throws SQLException {
        long alice = FeedTestDb.user(source, "alice", true);
        long song = FeedTestDb.item(source, "song", "Song", "Artist");
        FeedTestDb.follow(source, viewer, alice);
        List<Long> all = new ArrayList<>();
        try (Connection conn = source.get()) {
            for (int i = 1; i <= 120; i++) {
                all.add(dao.insert(conn, RankEvent.added(alice, song, i)));
            }
        }

        List<Long> seen = new ArrayList<>();
        Long cursor = null;
        do {
            FeedPage page = service.following(viewer, new Paging(cursor, null, 50));
            assertTrue(page.events().size() <= 50);
            seen.addAll(ids(page));
            cursor = page.nextCursor();
        } while (cursor != null);

        List<Long> expected = new ArrayList<>(all);
        Collections.reverse(expected);
        assertEquals(expected, seen);
        assertEquals(120, new HashSet<>(seen).size());
    }

    @Test
    @DisplayName("polling returns only events newer than the cursor, and repeated polls never overlap")
    void pollingNeverRepeats() throws SQLException {
        long alice = FeedTestDb.user(source, "alice", true);
        long song = FeedTestDb.item(source, "song", "Song", "Artist");
        FeedTestDb.follow(source, viewer, alice);
        long first = record(RankEvent.added(alice, song, 1));

        assertTrue(service.following(viewer, new Paging(null, first, 50)).events().isEmpty());

        long second = record(RankEvent.moved(alice, song, 1, 2));
        long third = record(RankEvent.removed(alice, song, 2));
        FeedPage poll = service.following(viewer, new Paging(null, first, 50));
        assertEquals(List.of(third, second), ids(poll));

        // Polling again from the newest event seen returns nothing new.
        assertTrue(service.following(viewer, new Paging(null, third, 50)).events().isEmpty());
        Set<Long> overlap = new HashSet<>(ids(poll));
        overlap.retainAll(List.of(first));
        assertTrue(overlap.isEmpty());
    }

    @Test
    @DisplayName("the feed loads in under 2 seconds for a user following 100 accounts")
    void feedLoadsQuicklyForOneHundredFollowedAccounts() throws SQLException {
        long song = FeedTestDb.item(source, "song", "Song", "Artist");
        for (int i = 0; i < 100; i++) {
            long followed = FeedTestDb.user(source, "friend" + i, i % 2 == 0);
            FeedTestDb.follow(source, viewer, followed);
            try (Connection conn = source.get()) {
                conn.setAutoCommit(false);
                for (int p = 1; p <= 10; p++) {
                    dao.insert(conn, RankEvent.added(followed, song, p));
                }
                conn.commit();
            }
        }

        long started = System.nanoTime();
        FeedPage page = service.following(viewer, firstPage());
        long millis = (System.nanoTime() - started) / 1_000_000;

        assertEquals(50, page.events().size());
        assertTrue(page.hasMore());
        assertTrue(millis < 2000, "feed took " + millis + " ms");
    }
}
