package com.melo.social;

import com.melo.model.ItemType;
import com.melo.ranking.RankedEntryDAO;
import com.melo.ranking.RankedEntryDAO.RankedListItem;
import com.melo.social.SocialModels.Profile;
import com.melo.social.SocialModels.ProfileUser;
import com.melo.social.SocialModels.RankedItem;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

/**
 * Profile pages: header, ranked lists, username edits, and the privacy setting.
 *
 * <p>Reviews: the team's working decision (with Member 7) is that a "review" is a completed
 * ranking, so profiles show ranked lists and no written reviews.
 * TODO(Member 7): confirm at kickoff; if written reviews are required, Member 8 adds storage.
 */
public class ProfileService {

    private final ConnectionSource connections;
    private final FollowDAO followDAO;
    private final ProfileDAO profileDAO;
    private final RankedEntryDAO rankedEntryDAO;

    public ProfileService(ConnectionSource connections) {
        this(connections, new FollowDAO(), new ProfileDAO(), new RankedEntryDAO());
    }

    ProfileService(ConnectionSource connections, FollowDAO followDAO, ProfileDAO profileDAO) {
        this(connections, followDAO, profileDAO, new RankedEntryDAO());
    }

    ProfileService(ConnectionSource connections, FollowDAO followDAO, ProfileDAO profileDAO,
            RankedEntryDAO rankedEntryDAO) {
        this.connections = connections;
        this.followDAO = followDAO;
        this.profileDAO = profileDAO;
        this.rankedEntryDAO = rankedEntryDAO;
    }

    public Profile getProfile(long viewerId, long userId) throws SocialException, SQLException {
        try (Connection conn = connections.get()) {
            return loadProfile(conn, viewerId, userId);
        }
    }

    /** One of the owner's ranked lists, or 403 under the shared visibility policy. */
    public List<RankedItem> getRankings(long viewerId, long ownerId, String rawType)
            throws SocialException, SQLException {
        String itemType = SocialRules.parseItemType(rawType);
        try (Connection conn = connections.get()) {
            Profile owner = loadProfile(conn, viewerId, ownerId);
            if (!owner.canViewRankings()) {
                throw SocialException.forbidden(SocialService.PRIVATE_MESSAGE);
            }
            return rankedEntryDAO.rankedList(conn, viewerId, ownerId,
                    ItemType.fromDbValue(itemType)).stream()
                    .map(ProfileService::toRankedItem)
                    .toList();
        }
    }

    /** Changes the signed-in user's username with the registration rules. */
    public Profile updateUsername(long userId, String rawUsername)
            throws SocialException, SQLException {
        String username = SocialRules.normalizeUsername(rawUsername);
        try (Connection conn = connections.get()) {
            requireUser(conn, userId);
            if (!profileDAO.updateUsername(conn, userId, username)) {
                throw SocialException.conflict("That username is taken.");
            }
            return loadProfile(conn, userId, userId);
        }
    }

    /** Sets Public or Followers only. Takes effect on the next query, so immediately. */
    public Profile setVisibility(long userId, boolean isPublic)
            throws SocialException, SQLException {
        try (Connection conn = connections.get()) {
            if (!profileDAO.setPublic(conn, userId, isPublic)) {
                throw SocialException.notFound("That user does not exist.");
            }
            VisibilityPolicy.visibilityChanged();
            return loadProfile(conn, userId, userId);
        }
    }

    private Profile loadProfile(Connection conn, long viewerId, long userId)
            throws SocialException, SQLException {
        ProfileUser user = requireUser(conn, userId);
        boolean isSelf = viewerId == userId;
        boolean isFollowing = !isSelf && followDAO.exists(conn, viewerId, userId);
        return new Profile(user.userId(), user.username(), user.isPublic(), isSelf, isFollowing,
                followDAO.countFollowers(conn, userId), followDAO.countFollowing(conn, userId),
                VisibilityPolicy.canView(viewerId, userId, user.isPublic(), isFollowing));
    }

    private ProfileUser requireUser(Connection conn, long userId)
            throws SocialException, SQLException {
        return profileDAO.findUser(conn, userId)
                .orElseThrow(() -> SocialException.notFound("That user does not exist."));
    }

    private static RankedItem toRankedItem(RankedListItem item) {
        return new RankedItem(item.rank(), item.itemId(), item.itemType(), item.title(),
                item.artistName(), item.releaseYear(), item.albumArtUrl());
    }
}
