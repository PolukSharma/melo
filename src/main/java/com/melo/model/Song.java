package com.melo.model;

/** A song (a MusicBrainz recording). Adds the title of the album it appears on. */
public class Song extends Item {
    private static final long serialVersionUID = 1L;

    /** Album the song is best known from; may be null (stored in items.album_title). */
    private String albumTitle;

    public Song() {
        super(ItemType.SONG);
    }

    public String getAlbumTitle() {
        return albumTitle;
    }

    public void setAlbumTitle(String albumTitle) {
        this.albumTitle = albumTitle;
    }
}
