package com.melo.feed;

import com.melo.db.Database;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** No database server: verify the concrete Database and transaction boundary. */
class TasteMatchJobTest {
    private static final class Fixture extends Database {
        final List<String> calls = new ArrayList<>();
        SQLException rollbackFailure;
        final Connection connection = (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(), new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "setAutoCommit" -> calls.add("autoCommit:" + args[0]);
                        case "commit", "close" -> calls.add(method.getName());
                        case "rollback" -> {
                            calls.add("rollback");
                            if (rollbackFailure != null) throw rollbackFailure;
                        }
                        default -> { }
                    }
                    return null;
                });

        @Override public Connection connect() {
            calls.add("connect");
            return connection;
        }
    }

    @Test
    void successfulRefreshUsesOneConnectionAndCommitsBeforeClosing() throws Exception {
        Fixture db = new Fixture();
        TasteMatchDAO dao = new TasteMatchDAO() {
            @Override public int replaceAll(Connection conn, int threshold) {
                assertSame(db.connection, conn);
                assertEquals(3, threshold);
                db.calls.add("replace");
                return 12;
            }
        };
        assertEquals(12, new TasteMatchJob(db, dao).refreshOnce());
        assertEquals(List.of("connect", "autoCommit:false", "replace", "commit", "close"), db.calls);
    }

    @Test
    void failedRefreshRollsBackAndPreservesOriginalFailure() {
        Fixture db = new Fixture();
        SQLException failure = new SQLException("insert failed");
        db.rollbackFailure = new SQLException("rollback also failed");
        TasteMatchDAO dao = new TasteMatchDAO() {
            @Override public int replaceAll(Connection conn, int threshold) throws SQLException {
                throw failure;
            }
        };
        SQLException actual = assertThrows(SQLException.class, () -> new TasteMatchJob(db, dao).refreshOnce());
        assertSame(failure, actual);
        assertSame(db.rollbackFailure, actual.getSuppressed()[0]);
        assertEquals(List.of("connect", "autoCommit:false", "rollback", "close"), db.calls);
    }

    @Test
    void runtimeFailureAlsoRollsBack() {
        Fixture db = new Fixture();
        TasteMatchDAO dao = new TasteMatchDAO() {
            @Override public int replaceAll(Connection conn, int threshold) {
                throw new IllegalStateException("bad pass");
            }
        };
        assertThrows(IllegalStateException.class, () -> new TasteMatchJob(db, dao).refreshOnce());
        assertEquals(List.of("connect", "autoCommit:false", "rollback", "close"), db.calls);
    }

    @Test
    void failedScheduledPassDoesNotPreventTheNextPass() {
        Fixture db = new Fixture();
        TasteMatchDAO dao = new TasteMatchDAO() {
            private boolean first = true;
            @Override public int replaceAll(Connection conn, int threshold) throws SQLException {
                if (first) { first = false; throw new SQLException("temporary failure"); }
                return 2;
            }
        };
        TasteMatchJob job = new TasteMatchJob(db, dao);
        assertDoesNotThrow(job::run);
        assertDoesNotThrow(job::run);
        assertEquals(2, db.calls.stream().filter("close"::equals).count());
        assertEquals(1, db.calls.stream().filter("commit"::equals).count());
    }
}
