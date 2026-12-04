package com.melo.search;

import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.Song;

/**
 * API shape of one item. Field names match what Explore, profiles, and the ranking page already
 * read ({@code artist}, not {@code artistName}). {@code album} is set only for songs and
 * {@code trackCount} only for albums; the other is null. {@code alreadyRanked} is for the viewer.
 */
public record ItemJson(long itemId, String itemType, String title, String artist, String album,
                       Integer releaseYear, String albumArtUrl, Integer trackCount,
                       boolean alreadyRanked) {

    public static ItemJson of(Item item, boolean alreadyRanked) {
        String album = item instanceof Song song ? song.getAlbumTitle() : null;
        Integer trackCount = item instanceof Album a ? a.getTrackCount() : null;
        return new ItemJson(item.getItemId(), item.getItemType().dbValue(), item.getTitle(),
                item.getArtistName(), album, item.getReleaseYear(), item.getAlbumArtUrl(), trackCount,
                alreadyRanked);
    }
}
