package com.melo.explore;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Business logic for Explore, the rating distribution, and the Community Chart.
 * Method names follow the design doc (topItems, itemDetails).
 */
public class ExploreService {

    public static final String SONG = "song";
    public static final String ALBUM = "album";

    private final ExploreDAO dao;

    public ExploreService() {
        this(new ExploreDAO());
    }

    public ExploreService(ExploreDAO dao) {
        this.dao = dao;
    }

    /** Explore page: top items by number of users ("users") or average position ("average"). */
    public List<ExploreItem> topItems(String itemType, String sortBy) throws SQLException {
        String type = normalizeType(itemType);
        boolean byAverage;
        switch (sortBy == null ? "users" : sortBy.toLowerCase()) {
            case "users":
                byAverage = false;
                break;
            case "average":
                byAverage = true;
                break;
            default:
                throw new IllegalArgumentException("sort must be 'users' or 'average'");
        }
        return dao.topItems(type, byAverage);
    }

    /** Item page stats: average position across users + how many ranked it. */
    public Optional<ExploreItem> itemDetails(long itemId) throws SQLException {
        return dao.itemStats(itemId);
    }

    /**
     * 11 counts for bands 0..10. Friends scope requires a viewer.
     * Every band is present, even with a count of 0, so the chart always has 11 bars.
     */
    public int[] distribution(long itemId, Scope scope, long viewerId) throws SQLException {
        return ChartMath.toBands(dao.distribution(itemId, scope, viewerId));
    }

    /** Community Chart: weighted score, best first, at most 50 rows. Cached 15 minutes. */
    public List<ExploreItem> communityChart(String itemType, Scope scope, long viewerId) {
        String type = normalizeType(itemType);
        String key = ChartCache.key(type, scope, viewerId);
        return ChartCache.get(key, () -> computeChart(type, scope, viewerId));
    }

    /** Recompute and store the All-scope charts (called by ChartRefreshJob). */
    public void refreshPublicCharts() {
        for (String type : new String[] {SONG, ALBUM}) {
            ChartCache.put(ChartCache.key(type, Scope.ALL, 0), computeChart(type, Scope.ALL, 0));
        }
    }

    private List<ExploreItem> computeChart(String type, Scope scope, long viewerId) {
        List<ExploreItem> inputs;
        try {
            inputs = dao.chartInputs(type, scope, viewerId);
        } catch (SQLException e) {
            throw new IllegalStateException("Chart query failed", e);
        }
        return rank(inputs);
    }

    /** Pure ranking step, public for unit tests. */
    static List<ExploreItem> rank(List<ExploreItem> inputs) {
        long totalN = 0;
        double weightedSum = 0;
        for (ExploreItem it : inputs) {
            totalN += it.rankCount();
            weightedSum += it.rankCount() * it.averageScore();
        }
        double meanAll = totalN == 0 ? 0.0 : weightedSum / totalN;

        List<ExploreItem> out = new ArrayList<>(inputs.size());
        for (ExploreItem it : inputs) {
            double score = ChartMath.chartScore(it.rankCount(), it.averageScore(), meanAll);
            out.add(new ExploreItem(it.itemId(), it.itemType(), it.title(), it.artist(),
                    it.releaseYear(), it.albumArtUrl(), it.rankCount(),
                    null, ChartMath.round2(it.averageScore()), ChartMath.round2(score)));
        }
        out.sort(Comparator.comparing(ExploreItem::chartScore).reversed()
                .thenComparing(Comparator.comparingInt(ExploreItem::rankCount).reversed())
                .thenComparingLong(ExploreItem::itemId));
        return out.size() > ExploreDAO.MAX_ROWS ? new ArrayList<>(out.subList(0, ExploreDAO.MAX_ROWS)) : out;
    }

    static String normalizeType(String raw) {
        if (raw == null || raw.isBlank()) {
            return SONG;
        }
        String t = raw.trim().toLowerCase();
        if (t.equals(SONG) || t.equals(ALBUM)) {
            return t;
        }
        throw new IllegalArgumentException("type must be 'song' or 'album'");
    }
}
