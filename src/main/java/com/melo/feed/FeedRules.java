package com.melo.feed;

/**
 * Pure input rules for the feed endpoints: page size and event-ID cursors. No database, no
 * servlet types.
 */
public final class FeedRules {

    /** Most events in one response (design: at most 50 per page). */
    public static final int MAX_LIMIT = 50;
    public static final int DEFAULT_LIMIT = MAX_LIMIT;

    private FeedRules() {
    }

    /**
     * What a request asks for. At most one of {@code before} and {@code after} is set.
     * {@code before} pages back to older events; {@code after} asks for events newer than the
     * newest one the page already shows (polling).
     */
    public record Paging(Long before, Long after, int limit) {
    }

    /**
     * Builds the paging request from the raw query parameters.
     *
     * @throws FeedException 400 if a value is malformed, or both cursors are given
     */
    public static Paging paging(String rawBefore, String rawAfter, String rawLimit)
            throws FeedException {
        Long before = parseCursor(rawBefore, "before");
        Long after = parseCursor(rawAfter, "after");
        if (before != null && after != null) {
            throw FeedException.badRequest("Use either before or after, not both.");
        }
        return new Paging(before, after, parseLimit(rawLimit));
    }

    /** A positive event ID, or null when the parameter is missing or blank. */
    static Long parseCursor(String raw, String name) throws FeedException {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            long value = Long.parseLong(raw.trim());
            if (value > 0) {
                return value;
            }
        } catch (NumberFormatException e) {
            // Falls through to the shared message below.
        }
        throw FeedException.badRequest(name + " must be a positive event ID.");
    }

    /** The page size: 50 when missing, and never more than 50. */
    static int parseLimit(String raw) throws FeedException {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_LIMIT;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value >= 1) {
                return Math.min(value, MAX_LIMIT);
            }
        } catch (NumberFormatException e) {
            // Falls through to the shared message below.
        }
        throw FeedException.badRequest("limit must be a whole number from 1 to " + MAX_LIMIT + ".");
    }
}
