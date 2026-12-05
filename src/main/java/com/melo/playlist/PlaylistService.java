package com.melo.playlist;

import java.util.ArrayList;
import java.util.List;

public class PlaylistService {

    private static final int MAX_PLAYLIST_SIZE = 50;

    public <T> List<T> getPlaylist(List<T> rankedSongs) {

        List<T> playlist = new ArrayList<>();

        if (rankedSongs == null) {
            return playlist;
        }

        int limit = Math.min(
            rankedSongs.size(),
            MAX_PLAYLIST_SIZE
        );

        for (int i = 0; i < limit; i++) {
            playlist.add(rankedSongs.get(i));
        }

        return playlist;
    }
}
