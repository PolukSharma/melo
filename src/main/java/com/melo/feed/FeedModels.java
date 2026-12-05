package com.melo.feed;

import java.util.List;

/**
 * JSON shapes for the feed endpoints. Field names are the API contract (camelCase).
 */
public final class FeedModels {

    private FeedModels() {
    }

    /** Who did it. */
    public record FeedUser(long userId, String username) {
    }

    /** The item an event is about, as it exists in the catalog now. */
    public record FeedItem(long itemId, String itemType, String title, String artist,
            Integer releaseYear, String albumArtUrl) {
    }

    /**
     * One ranking event. {@code type} is "add", "move", or "remove". {@code oldRank} and
     * {@code newRank} are 1-based places within the item's type list and are null when the event
     * has none (an add has no old rank; a remove has no new rank). {@code item} is null only if
     * the catalog row is gone. {@code createdAt} is an ISO-8601 UTC instant.
     */
    public record FeedEvent(long eventId, String type, String createdAt, FeedUser user,
            FeedItem item, Integer oldRank, Integer newRank) {
    }

    /**
     * One page of events, newest first.
     *
     * @param events     the events, newest first
     * @param nextCursor for a page of older events: pass as {@code before} to get the next page, or
     *                   null when there are no more. Always null for a page of newer events.
     * @param hasMore    whether more events remain in the direction that was requested
     */
    public record FeedPage(List<FeedEvent> events, Long nextCursor, boolean hasMore) {
    }
}
