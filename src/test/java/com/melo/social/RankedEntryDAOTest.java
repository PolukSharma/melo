package com.melo.social;

import com.melo.db.Database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.melo.model.ItemType;
import com.melo.ranking.RankedEntryDAO;
import com.melo.ranking.RankedEntryDAO.RankedListItem;
import com.melo.ranking.RankedEntryDAO.SharedListItem;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RankedEntryDAOTest {

    private final RankedEntryDAO dao = new RankedEntryDAO();
    private final ProfileDAO profileDAO = new ProfileDAO();
    private Database db;
    private long alice;
    private long bob;

    @BeforeEach
    void setUp() throws SQLException {
        db = TestDb.source();
        TestDb.reset(db);
        alice = TestDb.user(db, "alice", true);
        bob = TestDb.user(db, "bob", true);
    }

    @Test
    @DisplayName("TC-29 shape: list ranks are contiguous and separate by item type")
    void rankedListNumbersEachTypeFromOne() throws SQLException {
        long song1 = TestDb.item(db, "song", "One", "A");
        long album = TestDb.item(db, "album", "Two", "B");
        long song2 = TestDb.item(db, "song", "Three", "C");
        TestDb.rank(db, alice, song1, 1);
        TestDb.rank(db, alice, album, 2);
        TestDb.rank(db, alice, song2, 3);

        try (Connection conn = db.connect()) {
            List<RankedListItem> songs = dao.rankedList(conn, bob, alice, ItemType.SONG);
            assertEquals(2, songs.size());
            assertEquals(1, songs.get(0).rank());
            assertEquals("One", songs.get(0).title());
            assertEquals(2, songs.get(1).rank());
            assertEquals("Three", songs.get(1).title());
            assertEquals(Integer.valueOf(2000), songs.get(0).releaseYear());

            List<RankedListItem> albums = dao.rankedList(conn, bob, alice, ItemType.ALBUM);
            assertEquals(1, albums.size());
            assertEquals(1, albums.get(0).rank());
        }
    }

    @Test
    @DisplayName("TC-39: private ranked lists are visible to owners and followers only")
    void rankedListEnforcesVisibilityInSql() throws SQLException {
        long song = TestDb.item(db, "song", "One", "A");
        TestDb.rank(db, alice, song, 1);

        try (Connection conn = db.connect()) {
            profileDAO.setPublic(conn, alice, false);
            assertTrue(dao.rankedList(conn, bob, alice, ItemType.SONG).isEmpty());
            assertEquals(1, dao.rankedList(conn, alice, alice, ItemType.SONG).size());
        }

        TestDb.follow(db, bob, alice);
        try (Connection conn = db.connect()) {
            assertEquals(1, dao.rankedList(conn, bob, alice, ItemType.SONG).size());
        }
    }

    @Test
    @DisplayName("TC-39: compare returns shared items and each user's rank")
    void sharedItemsIntersectBothLists() throws SQLException {
        long songA = TestDb.item(db, "song", "A", "X");
        long sharedSong = TestDb.item(db, "song", "B", "X");
        long songC = TestDb.item(db, "song", "C", "X");
        long sharedAlbum = TestDb.item(db, "album", "D", "X");
        TestDb.rank(db, alice, songA, 1);
        TestDb.rank(db, alice, sharedSong, 2);
        TestDb.rank(db, alice, sharedAlbum, 3);
        TestDb.rank(db, bob, songC, 1);
        TestDb.rank(db, bob, sharedSong, 2);
        TestDb.rank(db, bob, sharedAlbum, 3);

        try (Connection conn = db.connect()) {
            List<SharedListItem> shared = dao.sharedItems(conn, alice, bob);

            assertEquals(2, shared.size());
            SharedListItem album = ofType(shared, "album");
            assertEquals("D", album.title());
            assertEquals(1, album.myRank());
            assertEquals(1, album.theirRank());
            SharedListItem song = ofType(shared, "song");
            assertEquals("B", song.title());
            assertEquals(2, song.myRank());
            assertEquals(2, song.theirRank());
        }
    }

    @Test
    @DisplayName("TC-39: compare query does not expose a private list to a non-follower")
    void sharedItemsEnforcesVisibilityInSql() throws SQLException {
        long song = TestDb.item(db, "song", "A", "X");
        TestDb.rank(db, alice, song, 1);
        TestDb.rank(db, bob, song, 1);

        try (Connection conn = db.connect()) {
            profileDAO.setPublic(conn, bob, false);
            assertTrue(dao.sharedItems(conn, alice, bob).isEmpty());
        }
    }

    @Test
    @DisplayName("Search: ranked lookup returns only requested items owned by that user")
    void rankedByUserFiltersRequestedIdsAndOwner() throws SQLException {
        long first = TestDb.item(db, "song", "One", "A");
        long second = TestDb.item(db, "song", "Two", "B");
        TestDb.rank(db, alice, first, 1);
        TestDb.rank(db, bob, second, 1);

        try (Connection conn = db.connect()) {
            assertEquals(Set.of(first), dao.rankedByUser(conn, alice, List.of(first, second)));
            assertTrue(dao.rankedByUser(conn, alice, List.of()).isEmpty());
        }
    }

    private static SharedListItem ofType(List<SharedListItem> items, String type) {
        return items.stream().filter(item -> type.equals(item.itemType()))
                .findFirst().orElseThrow();
    }
}
