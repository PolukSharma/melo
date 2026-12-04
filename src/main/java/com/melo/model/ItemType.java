package com.melo.model;

import com.google.gson.annotations.SerializedName;

import java.util.Locale;

/**
 * The two kinds of music Melo ranks. Songs and albums are kept in separate ranked lists.
 * The lowercase value is what is stored in items.item_type and sent in JSON.
 */
public enum ItemType {
    @SerializedName("song") SONG("song"),
    @SerializedName("album") ALBUM("album");

    private final String dbValue;

    ItemType(String dbValue) {
        this.dbValue = dbValue;
    }

    /** Value stored in the items.item_type column ("song" or "album"). */
    public String dbValue() {
        return dbValue;
    }

    /**
     * Parses a stored or user-supplied type ("song"/"album", any case).
     *
     * @throws IllegalArgumentException if the value is not a known type
     */
    public static ItemType fromDbValue(String value) {
        if (value != null) {
            String v = value.trim().toLowerCase(Locale.ROOT);
            for (ItemType type : values()) {
                if (type.dbValue.equals(v)) {
                    return type;
                }
            }
        }
        throw new IllegalArgumentException("Unknown item type: " + value);
    }
}
