package com.melo.social;

import com.melo.db.Database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.social.SocialModels.Profile;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProfileServiceTest {

    private Database db;
    private ProfileService service;
    private long alice;
    private long bob;

    @BeforeEach
    void setUp() throws SQLException {
        db = TestDb.source();
        TestDb.reset(db);
        service = new ProfileService(db);
        alice = TestDb.user(db, "alice", true);
        bob = TestDb.user(db, "bob", true);
    }

    @Test
    @DisplayName("Profiles: header shows username and accurate follower/following counts")
    void profileShowsCounts() throws Exception {
        long cara = TestDb.user(db, "cara", true);
        TestDb.follow(db, bob, alice);
        TestDb.follow(db, cara, alice);
        TestDb.follow(db, alice, bob);

        Profile profile = service.getProfile(bob, alice);

        assertEquals("alice", profile.username());
        assertEquals(2, profile.followerCount());
        assertEquals(1, profile.followingCount());
        assertTrue(profile.isFollowing());
        assertFalse(profile.isSelf());
        assertTrue(profile.canViewRankings());
    }

    @Test
    @DisplayName("TC-34: your own profile is marked isSelf, so no Follow button is shown")
    void ownProfileIsSelf() throws Exception {
        Profile profile = service.getProfile(alice, alice);
        assertTrue(profile.isSelf());
        assertFalse(profile.isFollowing());
    }

    @Test
    @DisplayName("TC-39: setting a list to private hides it from another user immediately")
    void privateListHiddenImmediately() throws Exception {
        long song = TestDb.item(db, "song", "One", "A");
        TestDb.rank(db, alice, song, 1);
        assertEquals(1, service.getRankings(bob, alice, "song").size());

        Profile updated = service.setVisibility(alice, false);
        assertFalse(updated.isPublic());

        SocialException e = assertThrows(SocialException.class,
                () -> service.getRankings(bob, alice, "song"));
        assertEquals(403, e.getStatus());
        assertFalse(service.getProfile(bob, alice).canViewRankings());
        // The owner still sees their list, and a follower can see it.
        assertEquals(1, service.getRankings(alice, alice, "song").size());
        TestDb.follow(db, bob, alice);
        assertEquals(1, service.getRankings(bob, alice, "song").size());
    }

    @Test
    @DisplayName("Profiles: a username edit persists")
    void usernameEditPersists() throws Exception {
        Profile updated = service.updateUsername(alice, "  alicia ");
        assertEquals("alicia", updated.username());
        assertEquals("alicia", service.getProfile(bob, alice).username());
    }

    @Test
    @DisplayName("TC-04 rule: changing to a taken username is a 409")
    void takenUsernameIsConflict() {
        SocialException e = assertThrows(SocialException.class,
                () -> service.updateUsername(alice, "bob"));
        assertEquals(409, e.getStatus());
        assertEquals("That username is taken.", e.getMessage());
    }

    @Test
    @DisplayName("TC-02 rule: an invalid username is a 400")
    void invalidUsernameIsBadRequest() {
        assertEquals(400, assertThrows(SocialException.class,
                () -> service.updateUsername(alice, "ab")).getStatus());
    }

    @Test
    void unknownUserIsNotFound() {
        assertEquals(404, assertThrows(SocialException.class,
                () -> service.getProfile(alice, 999_999L)).getStatus());
    }

    @Test
    void invalidTypeIsBadRequest() {
        assertEquals(400, assertThrows(SocialException.class,
                () -> service.getRankings(alice, alice, "playlist")).getStatus());
    }

    @Test
    void emptyListIsReturnedAsEmpty() throws Exception {
        assertTrue(service.getRankings(bob, alice, "album").isEmpty());
    }
}
