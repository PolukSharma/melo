package com.melo.social;

import com.melo.ranking.RankedEntryDAO;
import com.melo.ranking.RankedEntryDAO.SharedListItem;
import com.melo.social.SocialModels.Comparison;
import com.melo.social.SocialModels.FollowResult;
import com.melo.social.SocialModels.ProfileUser;
import com.melo.social.SocialModels.SharedItem;
import com.melo.social.SocialModels.UserSummary;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Follows, user search, follower lists, and Compare.
 */
public class SocialService {

    static final String PRIVATE_MESSAGE = "This user shares their rankings with followers only.";
    private static final String NO_USER_MESSAGE = "That user does not exist.";

    private final ConnectionSource connections;
    private final FollowDAO followDAO;
    private final ProfileDAO profileDAO;
    private final RankedEntryDAO rankedEntryDAO;

    public SocialService(ConnectionSource connections) {
        this(connections, new FollowDAO(), new ProfileDAO(), new RankedEntryDAO());
    }

    SocialService(ConnectionSource connections, FollowDAO followDAO, ProfileDAO profileDAO) {
        this(connections, followDAO, profileDAO, new RankedEntryDAO());
    }

    SocialService(ConnectionSource connections, FollowDAO followDAO, ProfileDAO profileDAO,
            RankedEntryDAO rankedEntryDAO) {
        this.connections = connections;
        this.followDAO = followDAO;
        this.profileDAO = profileDAO;
        this.rankedEntryDAO = rankedEntryDAO;
    }

    public List<UserSummary> searchUsers(long viewerId, String rawQuery)
            throws SocialException, SQLException {
        String query = SocialRules.normalizeSearch(rawQuery);
        try (Connection conn = connections.get()) {
            return profileDAO.searchUsers(conn, viewerId, query, SocialRules.SEARCH_LIMIT);
        }
    }

    public FollowResult follow(long viewerId, long targetId) throws SocialException, SQLException {
        SocialRules.requireOtherUser(viewerId, targetId, "You cannot follow yourself.");
        try (Connection conn = connections.get()) {
            requireUser(conn, targetId);
            if (!followDAO.insert(conn, viewerId, targetId)) {
                throw SocialException.conflict("You already follow this user.");
            }
            VisibilityPolicy.visibilityChanged();
            return new FollowResult(targetId, true, followDAO.countFollowers(conn, targetId));
        }
    }

    public FollowResult unfollow(long viewerId, long targetId)
            throws SocialException, SQLException {
        SocialRules.requireOtherUser(viewerId, targetId, "You cannot unfollow yourself.");
        try (Connection conn = connections.get()) {
            requireUser(conn, targetId);
            if (!followDAO.delete(conn, viewerId, targetId)) {
                throw SocialException.notFound("You do not follow this user.");
            }
            VisibilityPolicy.visibilityChanged();
            return new FollowResult(targetId, false, followDAO.countFollowers(conn, targetId));
        }
    }

    public List<UserSummary> followers(long viewerId, long ownerId)
            throws SocialException, SQLException {
        try (Connection conn = connections.get()) {
            requireVisible(conn, viewerId, ownerId);
            return followDAO.listFollowers(conn, viewerId, ownerId, SocialRules.FOLLOW_LIST_LIMIT);
        }
    }

    public List<UserSummary> following(long viewerId, long ownerId)
            throws SocialException, SQLException {
        try (Connection conn = connections.get()) {
            requireVisible(conn, viewerId, ownerId);
            return followDAO.listFollowing(conn, viewerId, ownerId, SocialRules.FOLLOW_LIST_LIMIT);
        }
    }

    /** Items both users ranked, with each user's rank (TC-39). */
    public Comparison compare(long viewerId, long otherId) throws SocialException, SQLException {
        SocialRules.requireOtherUser(viewerId, otherId, "Choose another user to compare with.");
        try (Connection conn = connections.get()) {
            ProfileUser other = requireVisible(conn, viewerId, otherId);
            List<SharedItem> songs = new ArrayList<>();
            List<SharedItem> albums = new ArrayList<>();
            for (SharedListItem item : rankedEntryDAO.sharedItems(conn, viewerId, otherId)) {
                SharedItem sharedItem = new SharedItem(item.itemId(), item.itemType(),
                        item.title(), item.artistName(), item.releaseYear(), item.albumArtUrl(),
                        item.myRank(), item.theirRank());
                ("song".equals(item.itemType()) ? songs : albums).add(sharedItem);
            }
            boolean following = followDAO.exists(conn, viewerId, otherId);
            return new Comparison(new UserSummary(other.userId(), other.username(), following, false),
                    songs, albums);
        }
    }

    private ProfileUser requireUser(Connection conn, long userId)
            throws SocialException, SQLException {
        return profileDAO.findUser(conn, userId)
                .orElseThrow(() -> SocialException.notFound(NO_USER_MESSAGE));
    }

    /** Loads the owner and applies the shared policy, so a hidden list is a 403, not empty. */
    private ProfileUser requireVisible(Connection conn, long viewerId, long ownerId)
            throws SocialException, SQLException {
        ProfileUser owner = requireUser(conn, ownerId);
        boolean follows = viewerId != ownerId && followDAO.exists(conn, viewerId, ownerId);
        if (!VisibilityPolicy.canView(viewerId, ownerId, owner.isPublic(), follows)) {
            throw SocialException.forbidden(PRIVATE_MESSAGE);
        }
        return owner;
    }
}
