package com.melo.social;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.social.SocialModels.RankedItem;
import com.melo.social.SocialModels.SharedItem;
import com.melo.social.SocialModels.UserSummary;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProfileDAOTest {

    private final ProfileDAO dao = new ProfileDAO();
    private ConnectionSource db;
    private long alice;
    private long bob;

    @BeforeEach
    void setUp() throws SQLException {
        db = TestDb.source();
        TestDb.reset(db);
        alice = TestDb.user(db, "alice", true);
        bob = TestDb.user(db, "bob", true);
    }

    @Test
    @DisplayName("TC-33: searching \"jo\" finds john and majo, excludes the viewer")
    void searchFindsContainingUsernames() throws SQLException {
        TestDb.user(db, "john", true);
        TestDb.user(db, "majo", false);
        long jo = TestDb.user(db, "jo_fan", true);
        try (Connection conn = db.get()) {
            List<String> names = names(dao.searchUsers(conn, jo, "jo", 20));
            // Prefix matches come before contains-only matches; the viewer is excluded.
            assertEquals(List.of("john", "majo"), names);
        }
    }

    @Test
    void searchTreatsWildcardsLiterally() throws SQLException {
        TestDb.user(db, "a_b", true);
        TestDb.user(db, "axb", true);
        try (Connection conn = db.get()) {
            assertEquals(List.of("a_b"), names(dao.searchUsers(conn, alice, "a_b", 20)));
            assertTrue(dao.searchUsers(conn, alice, "%", 20).isEmpty());
        }
    }

    @Test
    void searchMarksUsersTheViewerFollows() throws SQLException {
        TestDb.follow(db, alice, bob);
        try (Connection conn = db.get()) {
            UserSummary result = dao.searchUsers(conn, alice, "bob", 20).get(0);
            assertTrue(result.isFollowing());
            assertFalse(result.isSelf());
        }
    }

    @Test
    void duplicateUsernameUpdateReturnsFalse() throws SQLException {
        try (Connection conn = db.get()) {
            assertFalse(dao.updateUsername(conn, alice, "bob"));
            assertTrue(dao.updateUsername(conn, alice, "alicia"));
            assertEquals("alicia", dao.findUser(conn, alice).orElseThrow().username());
        }
    }

    @Test
    @DisplayName("TC-29 shape: ranks are 1..N per type even when positions share one sequence")
    void rankedListNumbersEachTypeFromOne() throws SQLException {
        long song1 = TestDb.item(db, "song", "One", "A");
        long album1 = TestDb.item(db, "album", "Two", "B");
        long song2 = TestDb.item(db, "song", "Three", "C");
        TestDb.rank(db, alice, song1, 1);
        TestDb.rank(db, alice, album1, 2);
        TestDb.rank(db, alice, song2, 3);
        try (Connection conn = db.get()) {
            List<RankedItem> songs = dao.rankedList(conn, bob, alice, "song");
            assertEquals(2, songs.size());
            assertEquals(1, songs.get(0).rank());
            assertEquals("One", songs.get(0).title());
            assertEquals(2, songs.get(1).rank());
            assertEquals("Three", songs.get(1).title());
            assertEquals(Integer.valueOf(2000), songs.get(0).releaseYear());

            List<RankedItem> albums = dao.rankedList(conn, bob, alice, "album");
            assertEquals(1, albums.size());
            assertEquals(1, albums.get(0).rank());
        }
    }

    @Test
    @DisplayName("TC-39: a followers-only list returns no rows to a non-follower")
    void rankedListHidesPrivateListInQuery() throws SQLException {
        long song = TestDb.item(db, "song", "One", "A");
        TestDb.rank(db, alice, song, 1);
        try (Connection conn = db.get()) {
            dao.setPublic(conn, alice, false);
            assertTrue(dao.rankedList(conn, bob, alice, "song").isEmpty());
            assertEquals(1, dao.rankedList(conn, alice, alice, "song").size());
        }
    }

    @Test
    @DisplayName("TC-39: Compare lists only shared items with each user's rank")
    void sharedItemsIntersectsBothLists() throws SQLException {
        long a = TestDb.item(db, "song", "A", "X");
        long b = TestDb.item(db, "song", "B", "X");
        long c = TestDb.item(db, "song", "C", "X");
        long album = TestDb.item(db, "album", "D", "X");
        TestDb.rank(db, alice, a, 1);
        TestDb.rank(db, alice, b, 2);
        TestDb.rank(db, alice, album, 1);
        TestDb.rank(db, bob, c, 1);
        TestDb.rank(db, bob, b, 2);
        TestDb.rank(db, bob, album, 1);
        try (Connection conn = db.get()) {
            List<SharedItem> shared = dao.sharedItems(conn, alice, bob);

            assertEquals(2, shared.size());
            // Cross-type order depends on the item_type column type, so look rows up by type.
            SharedItem albumRow = ofType(shared, "album");
            assertEquals("D", albumRow.title());
            assertEquals(1, albumRow.myRank());
            assertEquals(1, albumRow.theirRank());
            SharedItem songRow = ofType(shared, "song");
            assertEquals("B", songRow.title());
            assertEquals(2, songRow.myRank());
            assertEquals(2, songRow.theirRank());
        }
    }

    @Test
    void sharedItemsIsEmptyWhenOtherListIsHidden() throws SQLException {
        long a = TestDb.item(db, "song", "A", "X");
        TestDb.rank(db, alice, a, 1);
        TestDb.rank(db, bob, a, 1);
        try (Connection conn = db.get()) {
            dao.setPublic(conn, bob, false);
            assertTrue(dao.sharedItems(conn, alice, bob).isEmpty());
        }
    }

    private static SharedItem ofType(List<SharedItem> items, String type) {
        return items.stream().filter(i -> type.equals(i.itemType())).findFirst().orElseThrow();
    }

    private static List<String> names(List<UserSummary> users) {
        return users.stream().map(UserSummary::username).collect(Collectors.toList());
    }
}
