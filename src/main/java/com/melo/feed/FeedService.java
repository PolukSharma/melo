package com.melo.feed;

import com.melo.feed.FeedModels.FeedEvent;
import com.melo.feed.FeedModels.FeedPage;
import com.melo.feed.FeedRules.Paging;
import com.melo.social.ConnectionSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The Following and For You feeds. Both are newest first, at most 50 events per page, paged by
 * event ID so a page never repeats an event even while new events arrive.
 *
 * <p>Two kinds of request, chosen by {@link Paging}:
 * <ul>
 *   <li>{@code before} (or neither): a page of older events, for first load and Load more.</li>
 *   <li>{@code after}: events newer than the reader's newest, for the 30-second poll. It returns
 *       the <em>oldest</em> events above the cursor, so there is never a gap; {@code hasMore}
 *       says whether still newer ones are waiting.</li>
 * </ul>
 */
public class FeedService {

    private final ConnectionSource connections;
    private final RankEventDAO rankEventDAO;

    public FeedService(ConnectionSource connections) {
        this(connections, new RankEventDAO());
    }

    FeedService(ConnectionSource connections, RankEventDAO rankEventDAO) {
        this.connections = connections;
        this.rankEventDAO = rankEventDAO;
    }

    /** Activity from users the viewer follows. */
    public FeedPage following(long viewerId, Paging paging) throws SQLException {
        return load(FeedScope.FOLLOWING, viewerId, paging);
    }

    /** Activity from users the taste-match job paired with the viewer. */
    public FeedPage forYou(long viewerId, Paging paging) throws SQLException {
        return load(FeedScope.FOR_YOU, viewerId, paging);
    }

    private FeedPage load(FeedScope scope, long viewerId, Paging paging) throws SQLException {
        int limit = paging.limit();
        try (Connection conn = connections.get()) {
            if (paging.after() != null) {
                // One extra row tells us whether more remain without a second query.
                List<FeedEvent> oldestFirst =
                        rankEventDAO.findNewer(conn, scope, viewerId, paging.after(), limit + 1);
                boolean hasMore = oldestFirst.size() > limit;
                List<FeedEvent> page = new ArrayList<>(
                        hasMore ? oldestFirst.subList(0, limit) : oldestFirst);
                Collections.reverse(page);
                return new FeedPage(page, null, hasMore);
            }
            long before = paging.before() == null ? Long.MAX_VALUE : paging.before();
            List<FeedEvent> newestFirst =
                    rankEventDAO.findOlder(conn, scope, viewerId, before, limit + 1);
            boolean hasMore = newestFirst.size() > limit;
            List<FeedEvent> page = new ArrayList<>(
                    hasMore ? newestFirst.subList(0, limit) : newestFirst);
            Long nextCursor = hasMore ? page.get(page.size() - 1).eventId() : null;
            return new FeedPage(page, nextCursor, hasMore);
        }
    }
}
