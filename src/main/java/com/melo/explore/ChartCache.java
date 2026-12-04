package com.melo.explore;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * In-memory cache for Community Chart results, refreshed every 15 minutes
 * (design doc section 8). Keys: "song|ALL|0", "album|FRIENDS|42", ...
 *
 * Call invalidateAll() whenever visibility changes (privacy toggle, follow,
 * unfollow) so cached charts never show data the viewer may no longer see.
 * Member 5 calls this from SocialService / ProfileServlet.
 */
public final class ChartCache {

    public static final long TTL_MILLIS = 15 * 60 * 1000L;

    private record Entry(List<ExploreItem> items, long createdAt) {}

    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();

    private ChartCache() {}

    public static String key(String itemType, Scope scope, long viewerId) {
        return itemType + "|" + scope + "|" + (scope == Scope.FRIENDS ? viewerId : 0L);
    }

    /** Return a fresh cached value, or compute, store, and return it. */
    public static List<ExploreItem> get(String key, Supplier<List<ExploreItem>> loader) {
        long now = System.currentTimeMillis();
        Entry e = CACHE.get(key);
        if (e != null && now - e.createdAt() < TTL_MILLIS) {
            return e.items();
        }
        List<ExploreItem> fresh = loader.get();
        CACHE.put(key, new Entry(fresh, now));
        return fresh;
    }

    /** Force a recompute on the next read (also used by ChartRefreshJob). */
    public static void put(String key, List<ExploreItem> items) {
        CACHE.put(key, new Entry(items, System.currentTimeMillis()));
    }

    public static void invalidateAll() {
        CACHE.clear();
    }
}
