package com.melo.model;

import java.io.Serializable;

/**
 * A song or album in Melo's local catalog (the items table).
 *
 * Metadata comes from the external music source (MusicBrainz) and is saved locally so ranking
 * and item pages load without repeated external calls. Item is Serializable so it can be kept
 * in the HTTP session, which Tomcat may write to disk when it restarts.
 */
public abstract class Item implements Serializable {
    private static final long serialVersionUID = 1L;

    /** items.item_id; 0 until the item has been saved. */
    private long itemId;
    private final ItemType itemType;
    /** MusicBrainz ID: a recording ID for songs, a release-group ID for albums. */
    private String externalId;
    private String title;
    private String artistName;
    /** May be null when the source has no release date. */
    private Integer releaseYear;
    /** Cover Art Archive image URL; may be null when no cover is known. */
    private String albumArtUrl;

    protected Item(ItemType itemType) {
        if (itemType == null) {
            throw new IllegalArgumentException("itemType is required");
        }
        this.itemType = itemType;
    }

    /** Creates an empty Song or Album for the given type. */
    public static Item of(ItemType type) {
        if (type == null) {
            throw new IllegalArgumentException("type is required");
        }
        return type == ItemType.SONG ? new Song() : new Album();
    }

    public long getItemId() {
        return itemId;
    }

    public void setItemId(long itemId) {
        this.itemId = itemId;
    }

    public ItemType getItemType() {
        return itemType;
    }

    public String getExternalId() {
        return externalId;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getArtistName() {
        return artistName;
    }

    public void setArtistName(String artistName) {
        this.artistName = artistName;
    }

    public Integer getReleaseYear() {
        return releaseYear;
    }

    public void setReleaseYear(Integer releaseYear) {
        this.releaseYear = releaseYear;
    }

    public String getAlbumArtUrl() {
        return albumArtUrl;
    }

    public void setAlbumArtUrl(String albumArtUrl) {
        this.albumArtUrl = albumArtUrl;
    }

    @Override
    public String toString() {
        return itemType.dbValue() + "#" + itemId + " " + title + " - " + artistName;
    }
}
