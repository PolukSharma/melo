package com.melo.feed;

import com.melo.social.ConnectionSource;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Feed endpoints. Every route needs a signed-in user and is read-only.
 *
 * <pre>
 * GET api/feed/following?limit=50&amp;before=123   older events (before and limit optional)
 * GET api/feed/following?after=456               events newer than 456, for polling
 * GET api/feed/foryou?limit=50&amp;before=123      the same, for users with similar taste
 * </pre>
 */
@WebServlet("/api/feed/*")
public class FeedServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient FeedService service;

    @Override
    public void init() {
        // TODO(Member 8): switch to the shared com.melo.db connection helper once it is merged.
        service = new FeedService(ConnectionSource.fromEnvironment());
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String route = FeedHttp.route(req);
        FeedHttp.respond(this, req, resp, viewerId -> {
            switch (route) {
                case "following":
                    return service.following(viewerId, paging(req));
                case "foryou":
                    return service.forYou(viewerId, paging(req));
                default:
                    throw FeedException.notFound("Unknown endpoint.");
            }
        });
    }

    private static FeedRules.Paging paging(HttpServletRequest req) throws FeedException {
        return FeedRules.paging(req.getParameter("before"), req.getParameter("after"),
                req.getParameter("limit"));
    }
}
