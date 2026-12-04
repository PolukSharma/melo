package com.melo.explore;

/**
 * One card on Explore or one row on the Community Chart.
 * Deliberately has no user or timestamp fields: Explore never reveals who
 * ranked an item or when (design doc 3.4, TC-41).
 *
 * Serialized by Gson (2.10+ for record support).
 * Nullable numeric fields use boxed types so "not applicable" is JSON null.
 */
public record ExploreItem(
        long itemId,
        String itemType,        // "song" | "album"
        String title,
        String artist,
        Integer releaseYear,
        String albumArtUrl,
        int rankCount,          // distinct users who ranked it in the last 30 days
        Double averagePosition, // 1-based; null on the Community Chart
        Double averageScore,    // 0.0-10.0; null on Explore
        Double chartScore       // weighted score; null on Explore
) {}
