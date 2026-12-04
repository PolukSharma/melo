package com.melo.social;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SocialRulesTest {

    @Test
    void parsesPositiveUserId() throws SocialException {
        assertEquals(12L, SocialRules.parseUserId(" 12 "));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"0", "-3", "abc", "1.5", "99999999999999999999"})
    void rejectsInvalidUserIdAsBadRequest(String raw) {
        SocialException e = assertThrows(SocialException.class, () -> SocialRules.parseUserId(raw));
        assertEquals(400, e.getStatus());
        assertEquals("BAD_REQUEST", e.getCode());
    }

    @Test
    void acceptsOnlySongOrAlbumTypes() throws SocialException {
        assertEquals("song", SocialRules.parseItemType("song"));
        assertEquals("album", SocialRules.parseItemType("album"));
        assertThrows(SocialException.class, () -> SocialRules.parseItemType("Song"));
        assertThrows(SocialException.class, () -> SocialRules.parseItemType(null));
    }

    @Test
    @DisplayName("TC-33: a short search such as \"jo\" is accepted after trimming")
    void trimsSearchQuery() throws SocialException {
        assertEquals("jo", SocialRules.normalizeSearch("  jo "));
    }

    @Test
    void rejectsBlankAndOverlongSearches() {
        assertThrows(SocialException.class, () -> SocialRules.normalizeSearch("   "));
        assertThrows(SocialException.class, () -> SocialRules.normalizeSearch(null));
        assertThrows(SocialException.class, () -> SocialRules.normalizeSearch("a".repeat(21)));
    }

    @Test
    void containsPatternEscapesLikeWildcards() {
        assertEquals("%jo%", SocialRules.containsPattern("jo"));
        assertEquals("%50\\%\\_off\\\\%", SocialRules.containsPattern("50%_off\\"));
    }

    @Test
    @DisplayName("TC-02 rule: usernames of 3 and 20 characters are accepted")
    void acceptsUsernameLengthBoundaries() {
        assertDoesNotThrow(() -> SocialRules.normalizeUsername("abc"));
        assertDoesNotThrow(() -> SocialRules.normalizeUsername("a".repeat(20)));
    }

    @Test
    @DisplayName("TC-02 rule: usernames of 2 and 21 characters are rejected")
    void rejectsUsernameOutsideLengthRange() {
        SocialException shortName = assertThrows(SocialException.class,
                () -> SocialRules.normalizeUsername("ab"));
        assertEquals("Username must be 3–20 characters.", shortName.getMessage());
        assertThrows(SocialException.class, () -> SocialRules.normalizeUsername("a".repeat(21)));
        assertThrows(SocialException.class, () -> SocialRules.normalizeUsername("   "));
    }

    @Test
    void usernameIsTrimmed() throws SocialException {
        assertEquals("john", SocialRules.normalizeUsername("  john  "));
    }

    @Test
    @DisplayName("TC-34: following yourself is rejected before reaching the database")
    void rejectsActingOnYourself() {
        SocialException e = assertThrows(SocialException.class,
                () -> SocialRules.requireOtherUser(5L, 5L, "You cannot follow yourself."));
        assertEquals(400, e.getStatus());
        assertDoesNotThrow(() -> SocialRules.requireOtherUser(5L, 6L, "unused"));
    }
}
