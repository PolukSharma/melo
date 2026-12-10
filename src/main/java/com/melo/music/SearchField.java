package com.melo.music;

/** Which part of an item a search matches. */
public enum SearchField {
    /** Title, artist, or album name (the original behavior). */
    ANY,
    /** The song or album title only. */
    TITLE,
    /** The artist name only. */
    ARTIST
}
