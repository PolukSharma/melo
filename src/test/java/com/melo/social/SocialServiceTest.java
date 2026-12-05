package com.melo.social;

import com.melo.db.Database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.social.SocialModels.Comparison;
import com.melo.social.SocialModels.FollowResult;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SocialServiceTest {

    private Database db;
    private SocialService service;
    private long alice;
    private long john;
    private long cara;

    @BeforeEach
    void setUp() throws SQLException {
        db = TestDb.source();
        TestDb.reset(db);
        service = new SocialService(db);
        alice = TestDb.user(db, "alice", true);
        john = TestDb.user(db, "john", true);
        cara = TestDb.user(db, "cara", false);
    }

    @Test
    @DisplayName("TC-33: search jo, follow and unfollow john; button state and count follow")
    void searchFollowAndUnfollow() throws Exception {
        assertEquals("john", service.searchUsers(alice, "jo").get(0).username());

        FollowResult followed = service.follow(alice, john);
        assertTrue(followed.isFollowing());
        assertEquals(1, followed.followerCount());
        assertEquals(1, TestDb.countFollows(db, alice, john));

        FollowResult unfollowed = service.unfollow(alice, john);
        assertFalse(unfollowed.isFollowing());
        assertEquals(0, unfollowed.followerCount());
        assertEquals(0, TestDb.countFollows(db, alice, john));
    }

    @Test
    @DisplayName("TC-34: following yourself is a 400 and writes nothing")
    void selfFollowIsBadRequest() throws SQLException {
        SocialException e = assertThrows(SocialException.class, () -> service.follow(alice, alice));
        assertEquals(400, e.getStatus());
        assertEquals(0, TestDb.countFollows(db, alice, alice));
    }

    @Test
    @DisplayName("Following: following twice is a 409 with no duplicate row")
    void duplicateFollowIsConflict() throws Exception {
        service.follow(alice, john);
        SocialException e = assertThrows(SocialException.class, () -> service.follow(alice, john));
        assertEquals(409, e.getStatus());
        assertEquals(1, TestDb.countFollows(db, alice, john));
    }

    @Test
    void followingUnknownUserIsNotFound() {
        SocialException e = assertThrows(SocialException.class, () -> service.follow(alice, 999_999L));
        assertEquals(404, e.getStatus());
    }

    @Test
    void unfollowWithoutFollowIsNotFound() {
        SocialException e = assertThrows(SocialException.class, () -> service.unfollow(alice, john));
        assertEquals(404, e.getStatus());
    }

    @Test
    void blankSearchIsBadRequest() {
        SocialException e = assertThrows(SocialException.class, () -> service.searchUsers(alice, " "));
        assertEquals(400, e.getStatus());
    }

    @Test
    @DisplayName("TC-39: Compare lists shared items with each user's position")
    void compareListsSharedItems() throws Exception {
        long shared = TestDb.item(db, "song", "Shared", "X");
        long mineOnly = TestDb.item(db, "song", "Mine", "X");
        TestDb.rank(db, alice, mineOnly, 1);
        TestDb.rank(db, alice, shared, 2);
        TestDb.rank(db, john, shared, 1);

        Comparison result = service.compare(alice, john);

        assertEquals("john", result.otherUser().username());
        assertEquals(1, result.songs().size());
        assertTrue(result.albums().isEmpty());
        assertEquals("Shared", result.songs().get(0).title());
        assertEquals(2, result.songs().get(0).myRank());
        assertEquals(1, result.songs().get(0).theirRank());
    }

    @Test
    @DisplayName("TC-39: Compare with a followers-only user is a 403 until you follow them")
    void compareRespectsVisibility() throws Exception {
        SocialException e = assertThrows(SocialException.class, () -> service.compare(alice, cara));
        assertEquals(403, e.getStatus());

        service.follow(alice, cara);
        assertTrue(service.compare(alice, cara).songs().isEmpty());
    }

    @Test
    void compareWithYourselfIsBadRequest() {
        SocialException e = assertThrows(SocialException.class, () -> service.compare(alice, alice));
        assertEquals(400, e.getStatus());
    }

    @Test
    void followerListsOfPrivateUserAreForbiddenToStrangers() throws Exception {
        assertEquals(403, assertThrows(SocialException.class,
                () -> service.followers(alice, cara)).getStatus());
        assertEquals(403, assertThrows(SocialException.class,
                () -> service.following(alice, cara)).getStatus());
        // The owner always sees their own lists.
        assertTrue(service.followers(cara, cara).isEmpty());
    }
}
