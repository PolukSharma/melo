package com.melo.search;

import com.melo.model.Item;
import com.melo.music.MusicBrainzClient;
import com.melo.music.MusicSource;
import com.melo.music.MusicSourceException;
import com.melo.social.ConnectionSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Refreshes item metadata older than 30 days, every 6 hours (Design section 7, TC-49).
 * It writes only to items, never to ranked lists, so users who are ranking are never blocked
 * (TC-51). It pauses between lookups so live searches keep most of MusicBrainz's 1 request/second.
 *
 * <p>Member 8 wires this into the application lifecycle listener, like ChartRefreshJob:
 * <pre>
 *   startup:  MetadataRefreshJob.start();
 *   shutdown: MetadataRefreshJob.stop();
 * </pre>
 */
public final class MetadataRefreshJob implements Runnable {

    static final int MAX_AGE_DAYS = 30;
    static final int BATCH_SIZE = 500;
    private static final long PERIOD_HOURS = 6;
    private static final long FIRST_RUN_DELAY_MINUTES = 5;
    /** Gap between lookups; leaves every other MusicBrainz slot free for searches. */
    private static final long PAUSE_MILLIS = 2_000;

    private static final Logger LOG = Logger.getLogger(MetadataRefreshJob.class.getName());
    private static ScheduledExecutorService scheduler;

    private final MusicSource source;
    private final ConnectionSource connections;
    private final ItemDAO itemDao;
    private final long pauseMillis;

    /** TODO(Member 8): switch to com.melo.db.Database once it is merged. */
    public MetadataRefreshJob() {
        this(MusicBrainzClient.getDefault(), ConnectionSource.fromEnvironment(), new ItemDAO(),
                PAUSE_MILLIS);
    }

    MetadataRefreshJob(MusicSource source, ConnectionSource connections, ItemDAO itemDao,
                       long pauseMillis) {
        this.source = source;
        this.connections = connections;
        this.itemDao = itemDao;
        this.pauseMillis = pauseMillis;
    }

    public static synchronized void start() {
        if (scheduler != null) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "melo-metadata-refresh");
            t.setDaemon(true);
            return t;
        });
        // Fixed delay, not fixed rate, so a long pass can never overlap the next one.
        scheduler.scheduleWithFixedDelay(new MetadataRefreshJob(), FIRST_RUN_DELAY_MINUTES * 60,
                PERIOD_HOURS * 3600, TimeUnit.SECONDS);
    }

    public static synchronized void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    /** One refresh pass. Never throws, so the schedule keeps running. */
    @Override
    public void run() {
        try {
            int checked = refreshStale();
            LOG.log(Level.INFO, "Metadata refresh checked {0} items", checked);
        } catch (SQLException | RuntimeException e) {
            LOG.log(Level.WARNING, "Metadata refresh failed; it will retry on the next run", e);
        }
    }

    /**
     * Refreshes up to BATCH_SIZE stale items, oldest first. Stops early if the source is busy or
     * down; the remaining items stay stale and are picked up on the next run.
     *
     * @return the number of items checked
     */
    int refreshStale() throws SQLException {
        List<Item> stale;
        try (Connection conn = connections.get()) {
            stale = itemDao.findStale(conn, MAX_AGE_DAYS, BATCH_SIZE);
        }
        int checked = 0;
        for (Item item : stale) {
            Item fresh;
            try {
                fresh = source.lookup(item.getItemType(), item.getExternalId());
            } catch (MusicSourceException e) {
                LOG.log(Level.INFO, "Metadata refresh paused: music source " + e.getReason());
                break;
            }
            try (Connection conn = connections.get()) {
                if (fresh == null) {
                    // The source no longer has it: keep the saved data and check again in 30 days.
                    itemDao.markRefreshed(conn, item.getItemId());
                } else {
                    itemDao.upsert(conn, fresh);
                }
            }
            checked++;
            if (!pause()) {
                break;
            }
        }
        return checked;
    }

    /** @return false if the thread was interrupted (the job is stopping) */
    private boolean pause() {
        if (pauseMillis <= 0) {
            return !Thread.currentThread().isInterrupted();
        }
        try {
            Thread.sleep(pauseMillis);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
