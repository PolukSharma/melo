package com.melo.social;

import com.melo.db.Database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    private Database db;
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
        try (Connection conn = db.connect()) {
            List<String> names = names(dao.searchUsers(conn, jo, "jo", 20));
            // Prefix matches come before contains-only matches; the viewer is excluded.
            assertEquals(List.of("john", "majo"), names);
        }
    }

    @Test
    void searchTreatsWildcardsLiterally() throws SQLException {
        TestDb.user(db, "a_b", true);
        TestDb.user(db, "axb", true);
        try (Connection conn = db.connect()) {
            assertEquals(List.of("a_b"), names(dao.searchUsers(conn, alice, "a_b", 20)));
            assertTrue(dao.searchUsers(conn, alice, "%", 20).isEmpty());
        }
    }

    @Test
    void searchMarksUsersTheViewerFollows() throws SQLException {
        TestDb.follow(db, alice, bob);
        try (Connection conn = db.connect()) {
            UserSummary result = dao.searchUsers(conn, alice, "bob", 20).get(0);
            assertTrue(result.isFollowing());
            assertFalse(result.isSelf());
        }
    }

    @Test
    void duplicateUsernameUpdateReturnsFalse() throws SQLException {
        try (Connection conn = db.connect()) {
            assertFalse(dao.updateUsername(conn, alice, "bob"));
            assertTrue(dao.updateUsername(conn, alice, "alicia"));
            assertEquals("alicia", dao.findUser(conn, alice).orElseThrow().username());
        }
    }

    private static List<String> names(List<UserSummary> users) {
        return users.stream().map(UserSummary::username).collect(Collectors.toList());
    }
}
