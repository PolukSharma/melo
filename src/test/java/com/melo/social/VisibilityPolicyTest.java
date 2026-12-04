package com.melo.social;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VisibilityPolicyTest {

    private static final long OWNER = 1L;
    private static final long VIEWER = 2L;

    @Test
    @DisplayName("TC-39: the owner always sees their own followers-only list")
    void ownerSeesOwnPrivateList() {
        assertTrue(VisibilityPolicy.canView(OWNER, OWNER, false, false));
    }

    @Test
    @DisplayName("TC-39: any signed-in user sees a public list")
    void strangerSeesPublicList() {
        assertTrue(VisibilityPolicy.canView(VIEWER, OWNER, true, false));
    }

    @Test
    @DisplayName("TC-39: a follower sees a followers-only list")
    void followerSeesPrivateList() {
        assertTrue(VisibilityPolicy.canView(VIEWER, OWNER, false, true));
    }

    @Test
    @DisplayName("TC-39: a non-follower cannot see a followers-only list")
    void strangerCannotSeePrivateList() {
        assertFalse(VisibilityPolicy.canView(VIEWER, OWNER, false, false));
    }

    @Test
    void sqlConditionHasOnePlaceholderPerDocumentedParameter() {
        long placeholders = VisibilityPolicy.VISIBLE_OWNER_SQL.chars().filter(c -> c == '?').count();
        assertEquals(VisibilityPolicy.VISIBLE_OWNER_SQL_PARAMS, placeholders);
    }
}
