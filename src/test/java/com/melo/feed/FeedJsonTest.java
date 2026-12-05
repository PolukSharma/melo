package com.melo.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.melo.feed.FeedModels.FeedEvent;
import com.melo.feed.FeedModels.FeedItem;
import com.melo.feed.FeedModels.FeedPage;
import com.melo.feed.FeedModels.FeedUser;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The JSON contract the feed script reads. Member 6 owns TC-35 to TC-38 and TC-53. */
class FeedJsonTest {

    private static JsonObject serialize(FeedPage page) {
        return JsonParser.parseString(FeedHttp.GSON.toJson(page)).getAsJsonObject();
    }

    private static final FeedItem ITEM = new FeedItem(5, "song", "Karma Police", "Radiohead", 1997,
            null);
    private static final FeedUser USER = new FeedUser(2, "john");

    @Test
    @DisplayName("an event serializes with camelCase fields and user and item details")
    void eventShape() {
        FeedEvent event = new FeedEvent(10, "move", "2026-12-04T19:20:00.123Z", USER, ITEM, 4, 1);
        JsonObject json = serialize(new FeedPage(List.of(event), 10L, true));

        assertEquals(10L, json.get("nextCursor").getAsLong());
        assertTrue(json.get("hasMore").getAsBoolean());
        JsonObject first = json.getAsJsonArray("events").get(0).getAsJsonObject();
        assertEquals(10L, first.get("eventId").getAsLong());
        assertEquals("move", first.get("type").getAsString());
        assertEquals("2026-12-04T19:20:00.123Z", first.get("createdAt").getAsString());
        assertEquals("john", first.getAsJsonObject("user").get("username").getAsString());
        assertEquals(2L, first.getAsJsonObject("user").get("userId").getAsLong());
        JsonObject item = first.getAsJsonObject("item");
        assertEquals("song", item.get("itemType").getAsString());
        assertEquals("Radiohead", item.get("artist").getAsString());
        assertEquals(4, first.get("oldRank").getAsInt());
        assertEquals(1, first.get("newRank").getAsInt());
    }

    @Test
    @DisplayName("a remove event keeps its item but has a null new rank")
    void removeEventHasNullNewRank() {
        FeedEvent event = new FeedEvent(11, "remove", "2026-12-04T19:21:00Z", USER, ITEM, 3, null);
        JsonObject first = serialize(new FeedPage(List.of(event), null, false))
                .getAsJsonArray("events").get(0).getAsJsonObject();

        assertTrue(first.has("newRank"), "null fields are present, not missing");
        assertTrue(first.get("newRank").isJsonNull());
        assertEquals(3, first.get("oldRank").getAsInt());
        assertEquals("Karma Police", first.getAsJsonObject("item").get("title").getAsString());
    }

    @Test
    @DisplayName("an add event has a null old rank and a missing cover is null")
    void addEventHasNullOldRank() {
        FeedEvent event = new FeedEvent(12, "add", "2026-12-04T19:22:00Z", USER, ITEM, null, 8);
        JsonObject first = serialize(new FeedPage(List.of(event), null, false))
                .getAsJsonArray("events").get(0).getAsJsonObject();

        assertTrue(first.get("oldRank").isJsonNull());
        assertTrue(first.getAsJsonObject("item").get("albumArtUrl").isJsonNull());
    }

    @Test
    @DisplayName("an event whose catalog item is gone has a null item")
    void missingItemIsNull() {
        FeedEvent event = new FeedEvent(13, "remove", "2026-12-04T19:23:00Z", USER, null, 2, null);
        JsonObject first = serialize(new FeedPage(List.of(event), null, false))
                .getAsJsonArray("events").get(0).getAsJsonObject();
        assertTrue(first.get("item").isJsonNull());
    }

    @Test
    @DisplayName("an empty feed serializes as an empty events array")
    void emptyPage() {
        JsonObject json = serialize(new FeedPage(List.of(), null, false));
        JsonArray events = json.getAsJsonArray("events");
        assertEquals(0, events.size());
        assertTrue(json.get("nextCursor").isJsonNull());
    }
}
