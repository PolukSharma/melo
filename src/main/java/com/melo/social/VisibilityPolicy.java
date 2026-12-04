package com.melo.social;

/**
 * The one visibility rule for another user's ranked lists, follower lists, comparisons, feed
 * activity, and chart contributions.
 *
 * <p>Reconciles the requirements ("public or visible only to their followers") with the design's
 * {@code users.is_public} column:
 * <ul>
 *   <li>{@code is_public = 1}: every signed-in user can see the data.</li>
 *   <li>{@code is_public = 0} ("Followers only"): only the owner and users who follow the owner.</li>
 *   <li>The owner always sees their own data.</li>
 * </ul>
 * A profile's username, follower count, following count, and Follow button stay visible to every
 * signed-in user, because a user must be able to find someone before following them.
 *
 * <p>Privacy is enforced in queries. {@link #canView} is the same rule for code that already has
 * the facts in hand; {@link #VISIBLE_OWNER_SQL} is the rule as SQL for other members' queries.
 *
 * <p>TODO(Member 1): confirm this rule at kickoff and point AuthService.setPublic() at it.
 */
public final class VisibilityPolicy {

    /**
     * SQL condition that is true when the viewer may see data owned by the row aliased {@code u}
     * (a {@code users} row). Bind the viewer's user ID to both placeholders, in order.
     *
     * <p>Example for Member 6 (feed) or Member 7 (charts):
     * {@code ... JOIN users u ON u.user_id = e.user_id WHERE } + VISIBLE_OWNER_SQL
     */
    public static final String VISIBLE_OWNER_SQL =
            "(u.is_public = 1 OR u.user_id = ? OR EXISTS ("
                    + "SELECT 1 FROM follows vf WHERE vf.follower_id = ? AND vf.followee_id = u.user_id))";

    /** Number of viewer-ID placeholders in {@link #VISIBLE_OWNER_SQL}. */
    public static final int VISIBLE_OWNER_SQL_PARAMS = 2;

    private VisibilityPolicy() {
    }

    /**
     * Called after anything that changes who can see whose data: a privacy toggle, a follow, or
     * an unfollow. This is the one place other features hook in to drop cached results.
     */
    public static void visibilityChanged() {
        // TODO(Member 7): call ChartCache.invalidateAll() here once it is merged.
    }

    /**
     * Returns whether the viewer may see the owner's ranked lists, follower lists, and comparisons.
     *
     * @param viewerId           signed-in user
     * @param ownerId            user whose data is requested
     * @param ownerIsPublic      the owner's {@code users.is_public}
     * @param viewerFollowsOwner whether a {@code follows} row (viewer, owner) exists
     */
    public static boolean canView(long viewerId, long ownerId, boolean ownerIsPublic,
            boolean viewerFollowsOwner) {
        return viewerId == ownerId || ownerIsPublic || viewerFollowsOwner;
    }
}
