package com.melo.feed;

import com.melo.db.Database;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Recalculates {@code taste_matches} every 6 hours: two users match when they both put at least
 * three of the same items in their Liked tier. It reads {@code ranked_entries} and writes only
 * {@code taste_matches}, in one transaction, so it never blocks anyone who is ranking.
 *
 * <p>Who may see whose activity is not decided here. A match only says "similar taste"; the For You
 * feed still applies the shared visibility policy to every event.
 *
 * <p>Member 8 wires this into the application lifecycle listener, like the other jobs:
 * <pre>
 *   startup:  TasteMatchJob.start();
 *   shutdown: TasteMatchJob.stop();
 * </pre>
 */
public final class TasteMatchJob implements Runnable {

    /** The design's threshold: at least this many shared Liked items. */
    static final int MIN_SHARED_LIKED = 3;
    private static final long PERIOD_HOURS = 6;
    private static final long FIRST_RUN_DELAY_MINUTES = 1;

    private static final Logger LOG = Logger.getLogger(TasteMatchJob.class.getName());
    private static ScheduledExecutorService scheduler;

    private final Database database;
    private final TasteMatchDAO dao;

    /** Uses the existing Tomcat environment through Database. */
    public TasteMatchJob() {
        this(new Database(), new TasteMatchDAO());
    }

    TasteMatchJob(Database database, TasteMatchDAO dao) {
        this.database = database;
        this.dao = dao;
    }

    public static synchronized void start() {
        if (scheduler != null) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "melo-taste-match");
            t.setDaemon(true);
            return t;
        });
        // Fixed delay, not fixed rate, so a slow pass can never overlap the next one.
        scheduler.scheduleWithFixedDelay(new TasteMatchJob(), FIRST_RUN_DELAY_MINUTES * 60,
                PERIOD_HOURS * 3600, TimeUnit.SECONDS);
    }

    public static synchronized void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    /** One pass. Never throws, so the schedule keeps running; the old matches stay on failure. */
    @Override
    public void run() {
        try {
            int rows = refreshOnce();
            LOG.log(Level.INFO, "Taste match refresh wrote {0} rows", rows);
        } catch (SQLException | RuntimeException e) {
            LOG.log(Level.WARNING, "Taste match refresh failed; it will retry on the next run", e);
        }
    }

    /**
     * Rebuilds the table in one transaction.
     *
     * @return the number of rows written (two per matching pair)
     */
    int refreshOnce() throws SQLException {
        try (Connection conn = database.connect()) {
            conn.setAutoCommit(false);
            try {
                int rows = dao.replaceAll(conn, MIN_SHARED_LIKED);
                conn.commit();
                return rows;
            } catch (SQLException | RuntimeException e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
                throw e;
            }
        }
    }
}
