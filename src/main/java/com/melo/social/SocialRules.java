package com.melo.social;

/**
 * Pure input rules for profiles and social features (no DB, no servlet types).
 */
public final class SocialRules {

    public static final int USERNAME_MIN = 3;
    public static final int USERNAME_MAX = 20;
    public static final int SEARCH_MAX = 20;
    public static final int SEARCH_LIMIT = 20;
    public static final int FOLLOW_LIST_LIMIT = 200;

    private SocialRules() {
    }

    /** Parses a positive user ID from a query parameter or JSON value. */
    public static long parseUserId(String raw) throws SocialException {
        if (raw == null || raw.isBlank()) {
            throw SocialException.badRequest("A user is required.");
        }
        try {
            long id = Long.parseLong(raw.trim());
            if (id <= 0) {
                throw SocialException.badRequest("That user ID is not valid.");
            }
            return id;
        } catch (NumberFormatException e) {
            throw SocialException.badRequest("That user ID is not valid.");
        }
    }

    /** Parses {@code "song"} or {@code "album"}; anything else is invalid input. */
    public static String parseItemType(String raw) throws SocialException {
        if ("song".equals(raw) || "album".equals(raw)) {
            return raw;
        }
        throw SocialException.badRequest("Type must be \"song\" or \"album\".");
    }

    /** Trims a user-search query and checks its length. */
    public static String normalizeSearch(String raw) throws SocialException {
        String query = raw == null ? "" : raw.trim();
        if (query.isEmpty()) {
            throw SocialException.badRequest("Type a username to search for.");
        }
        if (query.length() > SEARCH_MAX) {
            throw SocialException.badRequest("Usernames are at most " + SEARCH_MAX + " characters.");
        }
        return query;
    }

    /**
     * Builds a "contains" LIKE pattern. {@code %}, {@code _}, and {@code \} in the query are
     * escaped so they match literally (the query uses {@code ESCAPE '\\'}).
     */
    public static String containsPattern(String query) {
        StringBuilder pattern = new StringBuilder("%");
        for (char c : query.toCharArray()) {
            if (c == '\\' || c == '%' || c == '_') {
                pattern.append('\\');
            }
            pattern.append(c);
        }
        return pattern.append('%').toString();
    }

    /**
     * Trims and validates a new username with the registration rule (3-20 characters).
     * TODO(Member 1): keep in step with AuthService's registration validation.
     */
    public static String normalizeUsername(String raw) throws SocialException {
        String name = raw == null ? "" : raw.trim();
        // Code points, so an emoji counts as one character as the user sees it.
        int length = name.codePointCount(0, name.length());
        if (length < USERNAME_MIN || length > USERNAME_MAX) {
            throw SocialException.badRequest("Username must be 3–20 characters.");
        }
        return name;
    }

    /** Rejects following or comparing with yourself before any database work. */
    public static void requireOtherUser(long viewerId, long otherId, String message)
            throws SocialException {
        if (viewerId == otherId) {
            throw SocialException.badRequest(message);
        }
    }
}
