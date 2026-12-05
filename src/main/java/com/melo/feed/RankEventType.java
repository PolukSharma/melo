package com.melo.feed;

import java.util.Locale;

/**
 * The three things a ranking change can do to a user's list. The lowercase value is what is
 * stored in {@code rank_events.event_type} and sent in JSON.
 */
public enum RankEventType {
    ADD("add"),
    MOVE("move"),
    REMOVE("remove");

    private final String dbValue;

    RankEventType(String dbValue) {
        this.dbValue = dbValue;
    }

    /** Value stored in {@code rank_events.event_type} ("add", "move", or "remove"). */
    public String dbValue() {
        return dbValue;
    }

    /**
     * Parses a stored event type (any case).
     *
     * @throws IllegalArgumentException if the value is not a known type
     */
    public static RankEventType fromDbValue(String value) {
        if (value != null) {
            String normalized = value.trim().toLowerCase(Locale.ROOT);
            for (RankEventType type : values()) {
                if (type.dbValue.equals(normalized)) {
                    return type;
                }
            }
        }
        throw new IllegalArgumentException("Unknown rank event type: " + value);
    }
}
