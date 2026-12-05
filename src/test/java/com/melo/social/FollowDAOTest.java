package com.melo.social;

import com.melo.db.Database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.social.SocialModels.UserSummary;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FollowDAOTest {

    private final FollowDAO dao = new FollowDAO();
    private Database db;
    private long alice;
    private long bob;
    private long cara;

    @BeforeEach
    void setUp() throws SQLException {
        db = TestDb.source();
        TestDb.reset(db);
        alice = TestDb.user(db, "alice", true);
        bob = TestDb.user(db, "bob", true);
        cara = TestDb.user(db, "cara", false);
    }

    @Test
    @DisplayName("TC-34: the database rejects a self-follow row")
    void databaseRejectsSelfFollow() throws SQLException {
        try (Connection conn = db.connect()) {
            assertThrows(SQLException.class, () -> dao.insert(conn, alice, alice));
        }
        assertEquals(0, TestDb.countFollows(db, alice, alice));
    }

    @Test
    @DisplayName("Following: a duplicate follow is reported and no second row appears")
    void duplicateFollowReturnsFalse() throws SQLException {
        try (Connection conn = db.connect()) {
            assertTrue(dao.insert(conn, alice, bob));
            assertFalse(dao.insert(conn, alice, bob));
        }
        assertEquals(1, TestDb.countFollows(db, alice, bob));
    }

    @Test
    @DisplayName("TC-33: follow then unfollow updates the follows table and counts")
    void followAndUnfollowUpdateCounts() throws SQLException {
        try (Connection conn = db.connect()) {
            dao.insert(conn, alice, bob);
            dao.insert(conn, cara, bob);
            assertTrue(dao.exists(conn, alice, bob));
            assertEquals(2, dao.countFollowers(conn, bob));
            assertEquals(1, dao.countFollowing(conn, alice));

            assertTrue(dao.delete(conn, alice, bob));
            assertFalse(dao.delete(conn, alice, bob));
            assertFalse(dao.exists(conn, alice, bob));
            assertEquals(1, dao.countFollowers(conn, bob));
            assertEquals(0, dao.countFollowing(conn, alice));
        }
    }

    @Test
    void followerListMarksViewerAndWhoTheViewerFollows() throws SQLException {
        TestDb.follow(db, alice, bob);
        TestDb.follow(db, cara, bob);
        TestDb.follow(db, alice, cara);
        try (Connection conn = db.connect()) {
            List<UserSummary> followers = dao.listFollowers(conn, alice, bob, 50);

            assertEquals(2, followers.size());
            UserSummary self = find(followers, alice);
            UserSummary other = find(followers, cara);
            assertTrue(self.isSelf());
            assertFalse(other.isSelf());
            assertTrue(other.isFollowing());
        }
    }

    @Test
    @DisplayName("TC-39: a followers-only user's lists are empty for a non-follower in SQL")
    void privateListsAreFilteredInTheQuery() throws SQLException {
        TestDb.follow(db, cara, alice);
        try (Connection conn = db.connect()) {
            assertTrue(dao.listFollowing(conn, bob, cara, 50).isEmpty());
            assertTrue(dao.listFollowers(conn, bob, cara, 50).isEmpty());
            // Once bob follows cara, the same query returns her list.
            dao.insert(conn, bob, cara);
            assertEquals(1, dao.listFollowing(conn, bob, cara, 50).size());
        }
    }

    private static UserSummary find(List<UserSummary> users, long userId) {
        return users.stream().filter(u -> u.userId() == userId).findFirst().orElseThrow();
    }
}
