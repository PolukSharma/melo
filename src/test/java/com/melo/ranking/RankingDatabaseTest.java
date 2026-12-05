package com.melo.ranking;

import com.melo.auth.AccountException;
import com.melo.db.Database;
import com.melo.feed.RankEvent;
import com.melo.feed.RankEventDAO;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Real MySQL coverage. Requires the complete schema / migration 002 on melo_test. */
class RankingDatabaseTest {
    private Database db;
    private long userId;
    private final List<Long> items = new ArrayList<>();

    @BeforeEach void createFixture() throws SQLException {
        String url = System.getenv("MELO_DB_URL");
        assumeTrue(url != null && url.matches("jdbc:mysql://[^/?#]+/melo_test(?:\\?.*)?"), "Requires the exact melo_test database.");
        db = new Database(url, System.getenv("MELO_DB_USER"), System.getenv("MELO_DB_PASSWORD"));
        try (Connection conn = db.connect()) {
            userId = insert(conn, "INSERT INTO users (username,password_hash) VALUES (?,?)",
                    "rank_" + UUID.randomUUID().toString().substring(0, 12), "fixture hash");
            for (int i = 0; i < 2; i++) items.add(insert(conn,
                    "INSERT INTO items (item_type,external_id,title,artist_name) VALUES ('song',?,?,?)",
                    UUID.randomUUID().toString(), "Ranking fixture " + i, "Artist"));
        }
    }

    @AfterEach void removeFixture() throws SQLException {
        if (db == null || userId == 0) return;
        try (Connection conn = db.connect()) {
            for (String table : List.of("rank_events", "ranked_entries")) {
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM " + table + " WHERE user_id = ?")) {
                    ps.setLong(1, userId); ps.executeUpdate();
                }
            }
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE user_id = ?")) {
                ps.setLong(1, userId); ps.executeUpdate();
            }
            for (long item : items) try (PreparedStatement ps = conn.prepareStatement("DELETE FROM items WHERE item_id = ?")) {
                ps.setLong(1, item); ps.executeUpdate();
            }
        }
    }

    @Test void completedAddPersistsScorePositionAndFeedEvent() throws Exception {
        RankingService service = service(new RankEventDAO());
        assertTrue(service.state(service.begin(userId, items.get(0), "liked", false)).finished());
        assertEquals(1, count("ranked_entries")); assertEquals(1, count("rank_events"));
        var lists = service.lists(userId);
        assertEquals(1L, lists.version());
        assertEquals("liked", lists.songs().get(0).tier());
        assertEquals(10.0, lists.songs().get(0).score().doubleValue());
        assertEquals(1, lists.songs().get(0).position());
    }

    @Test void failedEventInsertRollsBackTheRealRankingAndVersion() throws Exception {
        RankingService service = service(new RankEventDAO() {
            @Override public long insert(Connection conn, RankEvent event) throws SQLException {
                throw new SQLException("Simulated event failure");
            }
        });
        var flow = service.begin(userId, items.get(0), "liked", false);
        assertThrows(SQLException.class, () -> service.state(flow));
        assertEquals(0, count("ranked_entries")); assertEquals(0, count("rank_events"));
        assertEquals(0L, service.lists(userId).version());
    }

    @Test void tiesPersistAndMovingBreaksTheTieWithRecalculatedScores() throws Exception {
        RankingService service = service(new RankEventDAO());
        service.state(service.begin(userId, items.get(0), "liked", false));
        var flow = service.begin(userId, items.get(1), "liked", false);
        assertFalse(service.state(flow).finished());
        assertTrue(service.answer(flow, 0, "TIE", false).finished());
        var tied = service.lists(userId);
        assertNotNull(tied.songs().get(0).tieGroup());
        assertEquals(tied.songs().get(0).tieGroup(), tied.songs().get(1).tieGroup());
        assertEquals(tied.songs().get(0).score(), tied.songs().get(1).score());
        service.change(userId, items.get(0), tied.version(), 2);
        var moved = service.lists(userId);
        assertEquals(items.get(1).longValue(), moved.songs().get(0).itemId());
        assertNull(moved.songs().get(0).tieGroup());
        assertNull(moved.songs().get(1).tieGroup());
        assertEquals(10.0, moved.songs().get(0).score().doubleValue());
        assertEquals(7.0, moved.songs().get(1).score().doubleValue());
        assertEquals(3, count("rank_events"));
    }

    @Test void aStaleWorkflowCannotOverwriteAnotherCompletedRanking() throws Exception {
        RankingService service = service(new RankEventDAO());
        var stale = service.begin(userId, items.get(0), "liked", false);
        service.state(service.begin(userId, items.get(1), "liked", false));
        assertEquals(409, assertThrows(AccountException.class, () -> service.state(stale)).status());
        assertEquals(1, count("ranked_entries")); assertEquals(1, count("rank_events"));
    }

    private RankingService service(RankEventDAO events) { return new RankingService(db, new RankedEntryDAO(), events); }
    private int count(String table) throws SQLException {
        try (Connection conn = db.connect(); PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM " + table + " WHERE user_id = ?")) {
            ps.setLong(1, userId); try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1); }
        }
    }
    private static long insert(Connection conn, String sql, Object... values) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < values.length; i++) ps.setObject(i + 1, values[i]);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Missing fixture ID");
                return keys.getLong(1);
            }
        }
    }
}
