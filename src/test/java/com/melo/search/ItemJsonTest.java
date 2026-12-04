package com.melo.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.melo.model.Album;
import com.melo.model.Song;

import org.junit.jupiter.api.Test;

class ItemJsonTest {

    @Test
    void songHasItsAlbumAndNoTrackCount() {
        Song song = new Song();
        song.setItemId(7);
        song.setTitle("Creep");
        song.setArtistName("Radiohead");
        song.setAlbumTitle("Pablo Honey");
        song.setReleaseYear(1992);
        ItemJson json = ItemJson.of(song);
        assertEquals("song", json.itemType());
        assertEquals("Radiohead", json.artist());
        assertEquals("Pablo Honey", json.album());
        assertNull(json.trackCount());
    }

    @Test
    void albumHasItsTrackCountAndNoAlbumField() {
        Album album = new Album();
        album.setTitle("OK Computer");
        album.setTrackCount(12);
        ItemJson json = ItemJson.of(album);
        assertEquals("album", json.itemType());
        assertEquals(Integer.valueOf(12), json.trackCount());
        assertNull(json.album());
    }

    @Test
    void jsonUsesTheFieldNamesTeammatesRead() {
        Song song = new Song();
        song.setItemId(7);
        song.setTitle("Creep");
        song.setArtistName("Radiohead");
        // Same Gson settings as SearchServlet, ExploreServlet, and SocialHttp.
        String text = new GsonBuilder().serializeNulls().create().toJson(ItemJson.of(song));
        JsonObject json = JsonParser.parseString(text).getAsJsonObject();
        assertEquals(7, json.get("itemId").getAsLong());
        assertEquals("song", json.get("itemType").getAsString());
        assertEquals("Radiohead", json.get("artist").getAsString());
        assertTrue(json.has("albumArtUrl") && json.has("releaseYear") && json.has("album"));
        assertFalse(json.has("artistName") || json.has("externalId"));
    }
}
