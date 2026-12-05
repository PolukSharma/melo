package com.melo.ranking;

import com.melo.search.ItemJson;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Pure list edits. Positions count items; scores count preference levels, including ties. */
final class RankingLists {
    record Row(long entryId, ItemJson item, RankingTier tier, Long tieGroup, BigDecimal score) {
        long id() { return item.itemId(); }
        Row withTie(Long group) { return new Row(entryId, item, tier, group, score); }
        Row withScore(BigDecimal value) { return new Row(entryId, item, tier, tieGroup, value); }
    }

    private RankingLists() {}

    static int indexOf(List<Row> rows, long itemId) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).id() == itemId) return i;
        return -1;
    }

    static List<List<Row>> groups(List<Row> rows, RankingTier tier) {
        List<List<Row>> groups = new ArrayList<>();
        for (Row row : rows) {
            if (row.tier() != tier) continue;
            if (groups.isEmpty() || row.tieGroup() == null ||
                    !Objects.equals(row.tieGroup(), groups.get(groups.size() - 1).get(0).tieGroup())) {
                groups.add(new ArrayList<>());
            }
            groups.get(groups.size() - 1).add(row);
        }
        return groups;
    }

    static List<Row> without(List<Row> rows, long itemId) {
        return rows.stream().filter(row -> row.id() != itemId).toList();
    }

    static List<Row> insert(List<Row> original, Row incoming, int groupIndex, Long tiedWith) {
        List<Row> rows = new ArrayList<>(without(original, incoming.id()));
        // Existing draft rows without tiers remain unrated and follow the three chosen tiers.
        rows.sort(Comparator.comparingInt(row -> row.tier() == null ? 3 : row.tier().ordinal()));
        List<List<Row>> groups = groups(rows, incoming.tier());
        if (groupIndex < 0 || groupIndex > groups.size()) throw new IllegalArgumentException("Invalid rank.");
        if (tiedWith != null) {
            int other = indexOf(rows, tiedWith);
            if (other < 0 || rows.get(other).tier() != incoming.tier())
                throw new IllegalArgumentException("A tie must be within the selected tier.");
            Row target = rows.get(other);
            int first = other, after = other + 1;
            Long group = target.tieGroup();
            if (group != null) {
                while (first > 0 && sameTie(rows.get(first - 1), target)) first--;
                while (after < rows.size() && sameTie(rows.get(after), target)) after++;
            } else {
                long max = incoming.id();
                for (Row row : rows) max = Math.max(max, Math.max(row.id(), row.tieGroup() == null ? 0 : row.tieGroup()));
                group = Math.addExact(max, 1);
            }
            for (int i = first; i < after; i++) rows.set(i, rows.get(i).withTie(group));
            rows.add(after, incoming.withTie(group));
        } else {
            int position = 0;
            while (position < rows.size() && rows.get(position).tier() != null &&
                    rows.get(position).tier().ordinal() < incoming.tier().ordinal()) position++;
            for (int i = 0; i < groupIndex; i++) position += groups.get(i).size();
            rows.add(position, incoming.withTie(null));
        }
        return rescore(rows);
    }

    private static boolean sameTie(Row a, Row b) {
        return a.tier() == b.tier() && a.tieGroup() != null && Objects.equals(a.tieGroup(), b.tieGroup());
    }

    static List<Row> move(List<Row> original, long itemId, int position) {
        List<Row> rows = new ArrayList<>(original);
        int old = indexOf(rows, itemId);
        if (old < 0 || position < 1 || position > rows.size())
            throw new IllegalArgumentException("That ranking position does not exist.");
        Row item = rows.get(old);
        if (item.tier() == null || rows.get(position - 1).tier() != item.tier())
            throw new IllegalArgumentException("Use Re-rank to move an item to a different tier.");
        if (old == position - 1) return rows;
        rows.remove(old);
        int target = position - 1;
        // A move breaks this item's tie, and cannot split another tie group.
        if (target > 0 && target < rows.size() && sameTie(rows.get(target - 1), rows.get(target))) {
            Row boundary = rows.get(target);
            if (old < target) {
                while (target < rows.size() && sameTie(rows.get(target), boundary)) target++;
            } else {
                while (target > 0 && sameTie(rows.get(target - 1), boundary)) target--;
            }
        }
        rows.add(target, item.withTie(null));
        return rescore(rows);
    }

    static List<Row> rescore(List<Row> original) {
        List<Row> rows = new ArrayList<>(original);
        for (RankingTier tier : RankingTier.values()) {
            for (var scored : TierScoreRecalculator.recalculate(tier, groups(rows, tier))) {
                Row row = scored.entry();
                rows.set(indexOf(rows, row.id()), row.withScore(scored.score()));
            }
        }
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (row.tieGroup() == null) continue;
            long count = rows.stream().filter(r -> sameTie(r, row)).count();
            if (count == 1) rows.set(i, row.withTie(null));
        }
        return rows;
    }
}
