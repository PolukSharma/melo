package com.melo.playlist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** TC-45 and the data side of TC-46. */
class PlaylistServiceTest {

    private final PlaylistService service = new PlaylistService();

    private static List<Integer> songs(int count) {
        List<Integer> list = new ArrayList<>();
        for (int rank = 1; rank <= count; rank++) {
            list.add(rank);
        }
        return list;
    }

    @Test
    @DisplayName("TC-45: 60 ranked songs give a 50-song playlist in rank order")
    void capsAtFiftyInRankOrder() {
        List<Integer> playlist = service.getPlaylist(songs(60));
        assertEquals(50, playlist.size());
        assertEquals(1, playlist.get(0));
        assertEquals(50, playlist.get(49));
    }

    @Test
    @DisplayName("TC-45: moving a song to the top changes the playlist on the next call")
    void followsCurrentRankings() {
        List<Integer> ranked = songs(60);
        ranked.add(0, ranked.remove(54)); // song 55 moves to rank 1
        List<Integer> playlist = service.getPlaylist(ranked);
        assertEquals(55, playlist.get(0));
        assertEquals(50, playlist.size());
    }

    @Test
    @DisplayName("TC-46: no ranked songs gives an empty playlist (the page shows the empty message)")
    void emptyAndNull() {
        assertTrue(service.getPlaylist(new ArrayList<Integer>()).isEmpty());
        assertTrue(service.<Integer>getPlaylist(null).isEmpty());
    }

    @Test
    @DisplayName("A short list is returned whole")
    void shortList() {
        assertEquals(3, service.getPlaylist(songs(3)).size());
    }
}
