package com.melo.explore;

/**
 * Which users' data an aggregate may include.
 *
 * ALL     - only users whose lists are public (users.is_public = 1).
 * FRIENDS - only users the viewer follows (a follower may see private lists).
 *
 * Same rule for the bar chart and the Community Chart (design doc 3.2 / 3.4).
 * TODO(Member 5): replace with the shared visibility policy once agreed.
 */
public enum Scope {
    ALL, FRIENDS;

    public static Scope parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return ALL;
        }
        switch (raw.trim().toLowerCase()) {
            case "all":
                return ALL;
            case "friends":
                return FRIENDS;
            default:
                throw new IllegalArgumentException("scope must be 'all' or 'friends'");
        }
    }
}
