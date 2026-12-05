package com.melo.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.feed.TasteMatchDAO.TasteMatch;
import com.melo.social.ConnectionSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The taste-match calculation against the melo_test database (skipped when MELO_DB_URL does not
 * point at it). Member 6 owns TC-35 to TC-38 and TC-53.
 */
class TasteMatchDAOTest {

    private final TasteMatchDAO dao = new TasteMatchDAO();
    private ConnectionSource source;
    private TasteMatchJob job;
    private long ann;
    private long ben;

    @BeforeEach
    void setUp() throws SQLException {
        source = FeedTestDb.source();
        FeedTestDb.reset(source);
        job = new TasteMatchJob(source, dao);
        ann = FeedTestDb.user(source, "ann", true);
        ben = FeedTestDb.user(source, "ben", true);
    }

    private long song(String title) throws SQLException {
        return FeedTestDb.item(source, "song", title, "Artist");
    }

    private void bothRank(long itemId, int position, String annTier, String benTier)
            throws SQLException {
        FeedTestDb.rank(source, ann, itemId, position, annTier);
        FeedTestDb.rank(source, ben, itemId, position, benTier);
    }

    private List<TasteMatch> matchesFor(long userId) throws SQLException {
        try (Connection conn = source.get()) {
            return dao.findForUser(conn, userId);
        }
    }

    @Test
    @DisplayName("three shared Liked items make a match, stored in both directions")
    void threeSharedLikedItemsMatch() throws SQLException {
        for (int i = 1; i <= 3; i++) {
            bothRank(song("s" + i), i, "LIKED", "LIKED");
        }

        assertEquals(2, job.refreshOnce());

        assertEquals(List.of(new TasteMatch(ann, ben, 3)), matchesFor(ann));
        assertEquals(List.of(new TasteMatch(ben, ann, 3)), matchesFor(ben));
    }

    @Test
    @DisplayName("two shared Liked items are below the threshold and make no match")
    void twoSharedLikedItemsDoNotMatch() throws SQLException {
        for (int i = 1; i <= 2; i++) {
            bothRank(song("s" + i), i, "LIKED", "LIKED");
        }

        assertEquals(0, job.refreshOnce());
        assertTrue(matchesFor(ann).isEmpty());
    }

    @Test
    @DisplayName("only Liked items count: shared Okay and Disliked items do not")
    void onlyLikedItemsCount() throws SQLException {
        bothRank(song("a"), 1, "LIKED", "LIKED");
        bothRank(song("b"), 2, "LIKED", "LIKED");
        bothRank(song("c"), 3, "OKAY", "OKAY");
        bothRank(song("d"), 4, "DISLIKED", "DISLIKED");
        // Liked by one user and Okay for the other is not a shared Liked item.
        bothRank(song("e"), 5, "LIKED", "OKAY");

        assertEquals(0, job.refreshOnce());
    }

    @Test
    @DisplayName("songs and albums both count toward the three shared items")
    void songsAndAlbumsCountTogether() throws SQLException {
        bothRank(song("a"), 1, "LIKED", "LIKED");
        bothRank(song("b"), 2, "LIKED", "LIKED");
        bothRank(FeedTestDb.item(source, "album", "c", "Artist"), 1, "LIKED", "LIKED");

        assertEquals(2, job.refreshOnce());
    }

    @Test
    @DisplayName("a match needs the same items: unshared Liked items do not add up")
    void unsharedLikedItemsDoNotCount() throws SQLException {
        bothRank(song("a"), 1, "LIKED", "LIKED");
        bothRank(song("b"), 2, "LIKED", "LIKED");
        FeedTestDb.rank(source, ann, song("only-ann"), 3, "LIKED");
        FeedTestDb.rank(source, ben, song("only-ben"), 3, "LIKED");

        assertEquals(0, job.refreshOnce());
    }

    @Test
    @DisplayName("nobody is matched with themselves")
    void nobodyMatchesThemselves() throws SQLException {
        for (int i = 1; i <= 5; i++) {
            FeedTestDb.rank(source, ann, song("s" + i), i, "LIKED");
        }

        assertEquals(0, job.refreshOnce());
    }

    @Test
    @DisplayName("each refresh replaces the previous matches, dropping pairs that no longer qualify")
    void refreshReplacesStaleMatches() throws SQLException {
        long dropped = 0;
        for (int i = 1; i <= 3; i++) {
            long itemId = song("s" + i);
            dropped = itemId;
            bothRank(itemId, i, "LIKED", "LIKED");
        }
        job.refreshOnce();
        assertEquals(1, matchesFor(ann).size());

        try (Connection conn = source.get();
                PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM ranked_entries WHERE user_id = ? AND item_id = ?")) {
            ps.setLong(1, ben);
            ps.setLong(2, dropped);
            ps.executeUpdate();
        }
        job.refreshOnce();

        assertTrue(matchesFor(ann).isEmpty());
        assertTrue(matchesFor(ben).isEmpty());
    }

    @Test
    @DisplayName("an invalid threshold is rejected before any existing match is deleted")
    void invalidThresholdLeavesMatchesInPlace() throws SQLException {
        for (int i = 1; i <= 3; i++) {
            bothRank(song("s" + i), i, "LIKED", "LIKED");
        }
        job.refreshOnce();

        try (Connection conn = source.get()) {
            assertThrows(IllegalArgumentException.class, () -> dao.replaceAll(conn, 0));
        }

        assertEquals(1, matchesFor(ann).size());
    }
}
