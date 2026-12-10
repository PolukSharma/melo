package com.melo.ranking;

import com.melo.auth.AccountException;
import com.melo.db.Database;
import com.melo.feed.RankEvent;
import com.melo.feed.RankEventDAO;
import com.melo.ranking.RankingLists.Row;
import com.melo.search.ItemJson;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RankingServiceTest {
    private static final class Fixture extends Database {
        final List<String> calls = new ArrayList<>();
        Connection current;
        @Override public Connection connect() {
            current = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        if (List.of("commit", "rollback", "close").contains(method.getName())) calls.add(method.getName());
                        return null;
                    });
            return current;
        }
    }
    private static class FakeDAO extends RankedEntryDAO {
        long version;
        List<Row> rows = new ArrayList<>();
        int writes;
        Connection writeConnection;
        @Override long version(Connection conn, long userId, boolean lock) { return version; }
        @Override ItemJson item(Connection conn, long id) { return RankingListsTest.row(id, RankingTier.LIKED, null).item(); }
        @Override List<Row> load(Connection conn, long userId, String type) { return type.equals("song") ? rows : List.of(); }
        @Override void save(Connection conn, long userId, List<Row> values, Long refreshed) {
            writes++; writeConnection = conn; rows = new ArrayList<>(values);
        }
        @Override void remove(Connection conn, long userId, long itemId) { rows = new ArrayList<>(RankingLists.without(rows, itemId)); }
        @Override void bumpVersion(Connection conn, long userId) { version++; }
    }
    private static final class Events extends RankEventDAO {
        final List<RankEvent> values = new ArrayList<>();
        Connection connection;
        boolean fail;
        @Override public long insert(Connection conn, RankEvent event) throws SQLException {
            connection = conn;
            if (fail) throw new SQLException("Event storage failed");
            values.add(event); return values.size();
        }
    }

    @Test void emptyTierCompletesAndWritesTheEventOnTheRankingConnection() throws Exception {
        Fixture db = new Fixture(); FakeDAO dao = new FakeDAO(); Events events = new Events();
        RankingService service = new RankingService(db, dao, events);
        var flow = service.begin(1, 5, "liked", false);
        assertEquals(0, dao.writes);
        db.calls.clear();
        assertTrue(service.state(flow).finished());
        assertSame(dao.writeConnection, events.connection);
        assertEquals(List.of("commit", "close"), db.calls);
        assertEquals(1, events.values.size());
        assertEquals(1L, dao.version);
        assertEquals(10.0, dao.rows.get(0).score().doubleValue());
    }

    @Test void unsureIsTheSameStartingTierAsOkay() throws Exception {
        Fixture db = new Fixture(); FakeDAO dao = new FakeDAO(); Events events = new Events();
        RankingService service = new RankingService(db, dao, events);
        var flow = service.begin(1, 5, "Unsure", false);
        assertTrue(service.state(flow).finished());
        double score = dao.rows.get(0).score().doubleValue();
        assertTrue(score >= 4.0 && score <= 6.9, "unsure should land in the Okay score range, was " + score);
    }

    @Test void unfinishedComparisonsDoNotWriteAnything() throws Exception {
        Fixture db = new Fixture(); FakeDAO dao = new FakeDAO(); Events events = new Events();
        dao.rows.add(RankingListsTest.row(1, RankingTier.LIKED, null));
        RankingService service = new RankingService(db, dao, events);
        var flow = service.begin(1, 5, "liked", false);
        assertFalse(service.state(flow).finished());
        assertEquals(0, dao.writes);
        assertTrue(events.values.isEmpty());
        assertEquals(1, dao.rows.size());
    }

    @Test void concurrentRankingChangesRejectTheStaleComparison() throws Exception {
        Fixture db = new Fixture(); FakeDAO dao = new FakeDAO(); Events events = new Events();
        dao.rows.add(RankingListsTest.row(1, RankingTier.LIKED, null));
        RankingService service = new RankingService(db, dao, events);
        var flow = service.begin(1, 5, "liked", false); service.state(flow);
        dao.version++; db.calls.clear();
        assertEquals(409, assertThrows(AccountException.class, () -> service.answer(flow, 0, "NEW", false)).status());
        assertEquals(0, dao.writes);
        assertTrue(events.values.isEmpty());
        assertEquals(List.of("rollback", "close"), db.calls);
    }

    @Test void eventFailureRollsBackTheRankingTransaction() throws Exception {
        Fixture db = new Fixture(); FakeDAO dao = new FakeDAO(); Events events = new Events(); events.fail = true;
        RankingService service = new RankingService(db, dao, events);
        var flow = service.begin(1, 5, "liked", false); db.calls.clear();
        assertThrows(SQLException.class, () -> service.state(flow));
        assertSame(dao.writeConnection, events.connection);
        assertEquals(List.of("rollback", "close"), db.calls);
        assertEquals(0L, dao.version);
        assertFalse(flow.committed);
    }

    @Test void duplicateAnswersCannotApplyTwoChoices() throws Exception {
        Fixture db = new Fixture(); FakeDAO dao = new FakeDAO(); Events events = new Events();
        dao.rows.add(RankingListsTest.row(1, RankingTier.LIKED, null));
        RankingService service = new RankingService(db, dao, events);
        var flow = service.begin(1, 5, "liked", false); service.state(flow);
        service.answer(flow, 0, "TIE", false);
        assertEquals(409, assertThrows(AccountException.class, () -> service.answer(flow, 0, "TIE", false)).status());
        assertEquals(1, events.values.size());
    }

    @Test void removalRescoresTheRemainingListAndRecordsTheOldPosition() throws Exception {
        Fixture db = new Fixture(); FakeDAO dao = new FakeDAO(); Events events = new Events();
        dao.rows.add(RankingListsTest.row(1, RankingTier.LIKED, null));
        dao.rows.add(RankingListsTest.row(2, RankingTier.LIKED, null));
        RankingService service = new RankingService(db, dao, events);
        service.change(1, 1, 0, null);
        assertEquals(1, dao.rows.size());
        assertEquals(10.0, dao.rows.get(0).score().doubleValue());
        assertEquals(Integer.valueOf(1), events.values.get(0).oldPosition());
        assertNull(events.values.get(0).newPosition());
    }
}
