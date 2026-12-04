package com.melo.social;

import java.util.List;

/**
 * JSON shapes returned by the profile and social endpoints. Gson writes record components
 * under these exact camelCase names.
 */
public final class SocialModels {

    private SocialModels() {
    }

    /** A {@code users} row as the profile code needs it. Never sent with a password hash. */
    public record ProfileUser(long userId, String username, boolean isPublic) {
    }

    /** One user in search results or a follower/following list. */
    public record UserSummary(long userId, String username, boolean isFollowing, boolean isSelf) {
    }

    /** Header of a profile page. Counts are shown to every signed-in user. */
    public record Profile(long userId, String username, boolean isPublic, boolean isSelf,
            boolean isFollowing, int followerCount, int followingCount, boolean canViewRankings) {
    }

    /** One entry of a ranked list. {@code rank} is the 1-based place inside its type's list. */
    public record RankedItem(int rank, long itemId, String itemType, String title, String artist,
            Integer releaseYear, String albumArtUrl) {
    }

    /** An item both users ranked, with each user's 1-based rank in that type's list. */
    public record SharedItem(long itemId, String itemType, String title, String artist,
            Integer releaseYear, String albumArtUrl, int myRank, int theirRank) {
    }

    /** Result of Compare: shared songs and shared albums, each ordered by the viewer's rank. */
    public record Comparison(UserSummary otherUser, List<SharedItem> songs,
            List<SharedItem> albums) {
    }

    /** State after a follow or unfollow, so the page can update its button and count. */
    public record FollowResult(long userId, boolean isFollowing, int followerCount) {
    }
}
