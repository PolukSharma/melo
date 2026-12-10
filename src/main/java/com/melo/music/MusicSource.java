package com.melo.music;

import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.model.Song;

import java.util.List;

/**
 * External music metadata provider. Keeps the rest of Melo independent of the provider
 * (MusicBrainz today). Returned items are not saved yet, so their itemId is 0.
 */
public interface MusicSource {

    /**
     * Searches songs by title, artist, or album name, best matches first.
     *
     * @return at most {@code limit} songs; an empty list when nothing matches
     * @throws MusicSourceException if the source is unavailable or its request limit is reached
     */
    List<Song> searchSongs(String query, int limit) throws MusicSourceException;

    /**
     * Searches albums (and EPs) by title or artist, best matches first.
     *
     * @return at most {@code limit} albums; an empty list when nothing matches
     * @throws MusicSourceException if the source is unavailable or its request limit is reached
     */
    List<Album> searchAlbums(String query, int limit) throws MusicSourceException;

    /** Like {@link #searchSongs(String, int)} but matches only the chosen field. */
    default List<Song> searchSongs(String query, int limit, SearchField field) throws MusicSourceException {
        return searchSongs(query, limit);
    }

    /** Like {@link #searchAlbums(String, int)} but matches only the chosen field. */
    default List<Album> searchAlbums(String query, int limit, SearchField field) throws MusicSourceException {
        return searchAlbums(query, limit);
    }

    /**
     * Fetches current metadata for one item by its external ID. For albums this includes
     * the track count.
     *
     * @return the item, or null if the source no longer has it
     * @throws MusicSourceException if the source is unavailable or its request limit is reached
     */
    Item lookup(ItemType type, String externalId) throws MusicSourceException;
}
