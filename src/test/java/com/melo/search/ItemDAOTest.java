package com.melo.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.melo.model.Album;
import com.melo.model.Item;
import com.melo.model.ItemType;
import com.melo.model.Song;
import com.melo.social.ConnectionSource;

import java.sql.Connection;
import com.melo.db.Database;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * SQL tests run only when MELO_DB_URL names the melo_test database (same rule as Member 5's
 * TestDb) and are skipped otherwise. Each test uses fresh random external IDs and deletes only
 * the rows it created, so it never disturbs other members' test data.
 */
class ItemDAOTest {

    private final ItemDAO dao = new ItemDAO();
    private final List<Long> created = new ArrayList<>();
    private ConnectionSource source;

    private ConnectionSource testDb() {
        String url = System.getenv("MELO_DB_URL");
        assumeTrue(url != null && url.matches("jdbc:mysql://[^/?#]+/melo_test(?:\\?.*)?"),
                "Set MELO_DB_URL to the melo_test database to run database tests.");
        String user = System.getenv("MELO_DB_USER");
        String password = System.getenv("MELO_DB_PASSWORD");
        source = () -> Database.getConnection(url, user, password);
        return source;
    }

    @AfterEach
    void deleteCreatedRows() throws SQLException {
        if (source == null || created.isEmpty()) {
            return;
        }
        try (Connection conn = source.get();
                PreparedStatement ps = conn.prepareStatement("DELETE FROM items WHERE item_id = ?")) {
            for (long id : created) {
                ps.setLong(1, id);
                ps.executeUpdate();
            }
        }
    }

    @Test
    void likeWildcardsInUserTextAreEscaped() {
        assertEquals("100!%!_!!", ItemDAO.escapeLike("100%_!"));
    }

    @Test
    @DisplayName("TC-49: only items refreshed more than 30 days ago are stale")
    void onlyItemsOlderThanThirtyDaysAreStale() throws SQLException {
        try (Connection conn = testDb().get()) {
            long old = save(conn, album(UUID.randomUUID().toString(), "Old", null));
            long recent = save(conn, album(UUID.randomUUID().toString(), "Recent", null));
            try (PreparedStatement ps = conn.prepareStatement("UPDATE items SET last_refreshed_at = "
                    + "UTC_TIMESTAMP() - INTERVAL 31 DAY WHERE item_id = ?")) {
                ps.setLong(1, old);
                ps.executeUpdate();
            }
            List<Long> stale = staleIds(conn);
            assertTrue(stale.contains(old));
            assertFalse(stale.contains(recent));

            dao.markRefreshed(conn, old);
            assertFalse(staleIds(conn).contains(old));
        }
    }

    private List<Long> staleIds(Connection conn) throws SQLException {
        return dao.findStale(conn, 30, 100_000).stream().map(Item::getItemId).toList();
    }

    @Test
    @DisplayName("TC-14: saving the same item twice keeps one row, and a known track count is kept")
    void upsertInsertsOnceThenUpdatesTheSameRowAndKeepsTheTrackCount() throws SQLException {
        try (Connection conn = testDb().get()) {
            Album album = album(UUID.randomUUID().toString(), "Old Title", 12);
            long id = save(conn, album);

            Album again = album(album.getExternalId(), "New Title", null);
            assertEquals(id, dao.upsert(conn, again));

            Album stored = (Album) dao.findById(conn, id).orElseThrow();
            assertEquals("New Title", stored.getTitle());
            assertEquals(Integer.valueOf(12), stored.getTrackCount());
        }
    }

    @Test
    void findByIdReadsSongFieldsAndMissingIdIsEmpty() throws SQLException {
        try (Connection conn = testDb().get()) {
            Song song = new Song();
            song.setExternalId(UUID.randomUUID().toString());
            song.setTitle("Creep");
            song.setArtistName("Radiohead");
            song.setAlbumTitle("Pablo Honey");
            song.setReleaseYear(1992);
            long id = save(conn, song);

            Song stored = (Song) dao.findById(conn, id).orElseThrow();
            assertEquals("Pablo Honey", stored.getAlbumTitle());
            assertEquals(Integer.valueOf(1992), stored.getReleaseYear());
            assertTrue(dao.findById(conn, -1).isEmpty());
        }
    }

    @Test
    void localSearchNeedsEveryWordAndTreatsWildcardsLiterally() throws SQLException {
        try (Connection conn = testDb().get()) {
            String token = "zq" + UUID.randomUUID().toString().substring(0, 8);
            long id = save(conn, album(UUID.randomUUID().toString(), "Computer " + token, null));

            List<Item> both = dao.searchLocal(conn, ItemType.ALBUM, "computer " + token, 10);
            assertEquals(List.of(id), both.stream().map(Item::getItemId).toList());
            assertTrue(dao.searchLocal(conn, ItemType.ALBUM, "missing " + token, 10).isEmpty());
            assertTrue(dao.searchLocal(conn, ItemType.SONG, token, 10).isEmpty());
            assertTrue(dao.searchLocal(conn, ItemType.ALBUM, "%", 50).stream()
                    .noneMatch(i -> i.getItemId() == id));
        }
    }

    private long save(Connection conn, Item item) throws SQLException {
        long id = dao.upsert(conn, item);
        created.add(id);
        return id;
    }

    private static Album album(String externalId, String title, Integer trackCount) {
        Album album = new Album();
        album.setExternalId(externalId);
        album.setTitle(title);
        album.setArtistName("Radiohead");
        album.setTrackCount(trackCount);
        return album;
    }
}
