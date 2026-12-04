package com.melo.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.google.gson.Gson;

import org.junit.jupiter.api.Test;

class ItemTypeTest {

    @Test
    void parsesStoredAndUserValuesInAnyCase() {
        assertEquals(ItemType.SONG, ItemType.fromDbValue("song"));
        assertEquals(ItemType.ALBUM, ItemType.fromDbValue(" Album "));
    }

    @Test
    void rejectsUnknownOrMissingType() {
        assertThrows(IllegalArgumentException.class, () -> ItemType.fromDbValue("artist"));
        assertThrows(IllegalArgumentException.class, () -> ItemType.fromDbValue(""));
        assertThrows(IllegalArgumentException.class, () -> ItemType.fromDbValue(null));
    }

    @Test
    void dbValueRoundTrips() {
        for (ItemType type : ItemType.values()) {
            assertEquals(type, ItemType.fromDbValue(type.dbValue()));
        }
    }

    @Test
    void serializesToTheLowercaseApiValue() {
        // The API contract sends item types as "song" or "album".
        assertEquals("\"song\"", new Gson().toJson(ItemType.SONG));
        assertEquals("\"album\"", new Gson().toJson(ItemType.ALBUM));
    }
}
