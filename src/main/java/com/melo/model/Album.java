package com.melo.model;

/** An album or EP (a MusicBrainz release group). Adds its track count. */
public class Album extends Item {
    private static final long serialVersionUID = 1L;

    /**
     * Number of tracks (stored in items.track_count). Null means it has not been fetched yet
     * (search results don't include it); 0 means it was fetched but the source had no track list.
     */
    private Integer trackCount;

    public Album() {
        super(ItemType.ALBUM);
    }

    public Integer getTrackCount() {
        return trackCount;
    }

    public void setTrackCount(Integer trackCount) {
        this.trackCount = trackCount;
    }
}
