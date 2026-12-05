package com.melo.feed;

/**
 * One ranking change to record, built by the ranking transaction (Member 3) and written by
 * {@link RankEventDAO#insert}.
 *
 * <p>Positions are the 1-based place the item holds within its own type's list (songs and albums
 * are separate lists), the same place a profile shows as its rank. Which positions each type
 * carries:
 * <ul>
 *   <li>{@code ADD}: {@code newPosition} only.</li>
 *   <li>{@code MOVE}: {@code oldPosition} and {@code newPosition}.</li>
 *   <li>{@code REMOVE}: {@code oldPosition} only. A removed item has no new rank, so none is
 *       stored or shown.</li>
 * </ul>
 */
public record RankEvent(long userId, long itemId, RankEventType type, Integer oldPosition,
        Integer newPosition) {

    public RankEvent {
        if (userId <= 0 || itemId <= 0) {
            throw new IllegalArgumentException("User and item IDs must be positive.");
        }
        if (type == null) {
            throw new IllegalArgumentException("Event type is required.");
        }
        switch (type) {
            case ADD:
                require(oldPosition == null && isPosition(newPosition),
                        "An add event needs a new position and no old position.");
                break;
            case MOVE:
                require(isPosition(oldPosition) && isPosition(newPosition),
                        "A move event needs an old and a new position.");
                break;
            case REMOVE:
                require(isPosition(oldPosition) && newPosition == null,
                        "A remove event needs an old position and no new position.");
                break;
            default:
                throw new IllegalArgumentException("Unsupported event type: " + type);
        }
    }

    /** The user ranked a new item at {@code newPosition}. */
    public static RankEvent added(long userId, long itemId, int newPosition) {
        return new RankEvent(userId, itemId, RankEventType.ADD, null, newPosition);
    }

    /** The user moved an item (re-rank or reorder) from one place to another. */
    public static RankEvent moved(long userId, long itemId, int oldPosition, int newPosition) {
        return new RankEvent(userId, itemId, RankEventType.MOVE, oldPosition, newPosition);
    }

    /** The user removed an item that was at {@code oldPosition}. */
    public static RankEvent removed(long userId, long itemId, int oldPosition) {
        return new RankEvent(userId, itemId, RankEventType.REMOVE, oldPosition, null);
    }

    private static boolean isPosition(Integer value) {
        return value != null && value >= 1;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
