package com.melo.explore;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Recalculates the public Community Charts every 15 minutes.
 * Friends charts are computed on demand and cached per viewer (ChartCache).
 *
 * JobsBootstrap manages these calls through the application lifecycle:
 *   startup:  ChartRefreshJob.start();
 *   shutdown: ChartRefreshJob.stop();
 * It only reads from the database, so it never blocks users who are ranking.
 */
public final class ChartRefreshJob {

    private static ScheduledExecutorService scheduler;

    private ChartRefreshJob() {}

    public static synchronized void start() {
        if (scheduler != null) {
            return;
        }
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "melo-chart-refresh");
            t.setDaemon(true);
            return t;
        });
        ExploreService service = new ExploreService();
        scheduler.scheduleAtFixedRate(() -> {
            try {
                service.refreshPublicCharts();
            } catch (RuntimeException e) {
                // Keep the schedule alive; stale cache is better than no chart.
                System.err.println("[ChartRefreshJob] refresh failed: " + e.getMessage());
            }
        }, 0, 15, TimeUnit.MINUTES);
    }

    public static synchronized void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }
}
