package com.melo.ranking;

import com.melo.auth.AccountException;
import com.melo.db.Database;
import com.melo.explore.ChartCache;
import com.melo.feed.RankEvent;
import com.melo.feed.RankEventDAO;
import com.melo.ranking.RankingLists.Row;
import com.melo.search.ItemJson;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Server-owned comparisons and atomic list/score/event updates. */
public final class RankingService {
    public record RankedItem(long itemId, String itemType, String title, String artist, String album,
            Integer releaseYear, String albumArtUrl, String tier, BigDecimal score, int position, Long tieGroup) {}
    public record Lists(long version, List<RankedItem> songs, List<RankedItem> albums) {}
    public record Step(String sessionId, int step, boolean finished, ItemJson item, ItemJson otherItem,
            int comparisons, int estimatedComparisons) {}

    /** One unfinished ranking per HTTP session; no rows change until comparisons finish. */
    static final class Workflow {
        final String id = UUID.randomUUID().toString();
        final long expiresAt = System.currentTimeMillis() + 15 * 60_000;
        final long userId, version;
        final Row incoming;
        final List<Row> original;
        final RankingSession algorithm;
        int step;
        boolean committed;

        Workflow(long userId, long version, Row incoming, List<Row> original, boolean rerank) {
            this.userId = userId; this.version = version; this.incoming = incoming;
            this.original = List.copyOf(original);
            List<Long> candidates = RankingLists.groups(RankingLists.without(original, incoming.id()), incoming.tier())
                    .stream().map(group -> group.get(0).id()).toList();
            algorithm = new RankingSession(incoming.id(), rerank, candidates);
        }
    }

    private final Database database;
    private final RankedEntryDAO dao;
    private final RankEventDAO events;

    public RankingService() { this(new Database(), new RankedEntryDAO(), new RankEventDAO()); }
    RankingService(Database database, RankedEntryDAO dao, RankEventDAO events) {
        this.database = database; this.dao = dao; this.events = events;
    }

    public Lists lists(long userId) throws SQLException {
        try (Connection conn = database.connect()) {
            conn.setAutoCommit(false);
            try {
                long version = dao.version(conn, userId, false);
                Lists result = new Lists(version, views(dao.load(conn, userId, "song")), views(dao.load(conn, userId, "album")));
                conn.commit();
                return result;
            } catch (SQLException | RuntimeException e) { rollback(conn, e); throw e; }
        }
    }

    Workflow begin(long userId, long itemId, String rawTier, boolean rerank) throws SQLException {
        RankingTier tier;
        // The requirements call the middle starting point "unsure"; the design calls it Okay. Same tier.
        String tierName = rawTier == null ? "" : rawTier.trim().toUpperCase(Locale.ROOT);
        if (tierName.equals("UNSURE")) tierName = "OKAY";
        try { tier = RankingTier.valueOf(tierName); }
        catch (IllegalArgumentException e) { throw invalid("Choose Liked, Okay (unsure), or Disliked."); }
        try (Connection conn = database.connect()) {
            conn.setAutoCommit(false);
            try {
                long version = dao.version(conn, userId, true);
                ItemJson item = dao.item(conn, itemId);
                List<Row> rows = dao.load(conn, userId, item.itemType());
                int old = RankingLists.indexOf(rows, itemId);
                if (old >= 0 && !rerank) throw conflict("This item is already ranked. Use Re-rank.");
                if (old < 0 && rerank) throw conflict("This item is no longer ranked. Refresh the list.");
                Row incoming = new Row(old < 0 ? 0 : rows.get(old).entryId(), item, tier, null, null);
                Workflow workflow = new Workflow(userId, version, incoming, rows, rerank);
                conn.commit();
                return workflow;
            } catch (SQLException | RuntimeException e) { rollback(conn, e); throw e; }
        }
    }

    Step state(Workflow workflow) throws SQLException {
        RankingSession.Step next = workflow.algorithm.nextPair();
        if (next.isFinished()) {
            if (!workflow.committed) complete(workflow, next.getInsertIndex());
            return new Step(workflow.id, workflow.step, true, workflow.incoming.item(), null,
                    workflow.algorithm.getComparisonsMade(), workflow.algorithm.getEstimatedTotalComparisons());
        }
        Row other = workflow.original.stream().filter(row -> row.id() == next.getOtherItemId()).findFirst().orElseThrow();
        return new Step(workflow.id, workflow.step, false, workflow.incoming.item(), other.item(),
                workflow.algorithm.getComparisonsMade(), workflow.algorithm.getEstimatedTotalComparisons());
    }

    Step answer(Workflow workflow, int expectedStep, String choice, boolean skip) throws SQLException {
        if (workflow.committed || workflow.step != expectedStep) throw conflict("That comparison has already changed. Refresh your list.");
        if (skip) workflow.algorithm.skip();
        else {
            RankingSession.Choice answer;
            try { answer = RankingSession.Choice.valueOf(choice == null ? "" : choice.toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException e) { throw invalid("Choose one item, Tie, or Skip."); }
            workflow.algorithm.answer(answer);
        }
        workflow.step++;
        return state(workflow);
    }

    private void complete(Workflow workflow, int insertIndex) throws SQLException {
        Long tied = workflow.algorithm.getTiedWithItemId().isPresent() ? workflow.algorithm.getTiedWithItemId().getAsLong() : null;
        List<Row> rows = RankingLists.insert(workflow.original, workflow.incoming, insertIndex, tied);
        int old = RankingLists.indexOf(workflow.original, workflow.incoming.id());
        int position = RankingLists.indexOf(rows, workflow.incoming.id()) + 1;
        try (Connection conn = database.connect()) {
            conn.setAutoCommit(false);
            try {
                requireVersion(dao.version(conn, workflow.userId, true), workflow.version);
                dao.save(conn, workflow.userId, rows, old < 0 ? null : workflow.incoming.id());
                events.insert(conn, old < 0 ? RankEvent.added(workflow.userId, workflow.incoming.id(), position)
                        : RankEvent.moved(workflow.userId, workflow.incoming.id(), old + 1, position));
                dao.bumpVersion(conn, workflow.userId);
                conn.commit();
                workflow.committed = true;
            } catch (SQLException | RuntimeException e) { rollback(conn, e); throw e; }
        }
        ChartCache.invalidateAll();
    }

    void change(long userId, long itemId, long expectedVersion, Integer newPosition) throws SQLException {
        boolean changed = false;
        try (Connection conn = database.connect()) {
            conn.setAutoCommit(false);
            try {
                requireVersion(dao.version(conn, userId, true), expectedVersion);
                ItemJson item = dao.item(conn, itemId);
                List<Row> rows = dao.load(conn, userId, item.itemType());
                int old = RankingLists.indexOf(rows, itemId);
                if (old < 0) throw conflict("This item is no longer ranked. Refresh the list.");
                if (newPosition == null) {
                    dao.remove(conn, userId, itemId);
                    dao.save(conn, userId, RankingLists.rescore(RankingLists.without(rows, itemId)), null);
                    events.insert(conn, RankEvent.removed(userId, itemId, old + 1));
                    changed = true;
                } else if (newPosition != old + 1) {
                    List<Row> moved = RankingLists.move(rows, itemId, newPosition);
                    dao.save(conn, userId, moved, null);
                    events.insert(conn, RankEvent.moved(userId, itemId, old + 1, RankingLists.indexOf(moved, itemId) + 1));
                    changed = true;
                }
                if (changed) dao.bumpVersion(conn, userId);
                conn.commit();
            } catch (SQLException | RuntimeException e) { rollback(conn, e); throw e; }
        }
        if (changed) ChartCache.invalidateAll();
    }

    private static List<RankedItem> views(List<Row> rows) {
        return java.util.stream.IntStream.range(0, rows.size()).mapToObj(i -> {
            Row row = rows.get(i); ItemJson item = row.item();
            return new RankedItem(item.itemId(), item.itemType(), item.title(), item.artist(), item.album(),
                    item.releaseYear(), item.albumArtUrl(), row.tier() == null ? null : row.tier().name().toLowerCase(Locale.ROOT),
                    row.score(), i + 1, row.tieGroup());
        }).toList();
    }

    private static void requireVersion(long actual, long expected) {
        if (actual != expected) throw conflict("Your rankings changed in another tab. Refresh and try again.");
    }
    private static void rollback(Connection conn, Exception failure) {
        try { conn.rollback(); } catch (SQLException e) { failure.addSuppressed(e); }
    }
    private static AccountException invalid(String message) { return new AccountException(400, "INVALID_RANKING", message, null); }
    private static AccountException conflict(String message) { return new AccountException(409, "RANKING_CHANGED", message, null); }
}
