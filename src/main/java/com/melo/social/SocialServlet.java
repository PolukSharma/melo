package com.melo.social;

import com.melo.db.Database;

import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Social endpoints. Every route needs a signed-in user.
 *
 * <pre>
 * GET  api/social/search?q=jo
 * GET  api/social/followers?userId=12   (userId optional: defaults to the signed-in user)
 * GET  api/social/following?userId=12   (userId optional: defaults to the signed-in user)
 * GET  api/social/compare?userId=12
 * POST api/social/follow     {"userId": 12}
 * POST api/social/unfollow   {"userId": 12}
 * </pre>
 */
@WebServlet("/api/social/*")
public class SocialServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient SocialService service;

    @Override
    public void init() {
        service = new SocialService(new Database());
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String route = SocialHttp.route(req);
        SocialHttp.respond(this, req, resp, viewerId -> {
            switch (route) {
                case "search":
                    return service.searchUsers(viewerId, req.getParameter("q"));
                case "followers":
                    return service.followers(viewerId, userIdOrSelf(req, viewerId));
                case "following":
                    return service.following(viewerId, userIdOrSelf(req, viewerId));
                case "compare":
                    return service.compare(viewerId, userIdParam(req));
                default:
                    throw SocialException.notFound("Unknown endpoint.");
            }
        });
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String route = SocialHttp.route(req);
        SocialHttp.respond(this, req, resp, viewerId -> {
            switch (route) {
                case "follow":
                    return service.follow(viewerId, userIdBody(req));
                case "unfollow":
                    return service.unfollow(viewerId, userIdBody(req));
                default:
                    throw SocialException.notFound("Unknown endpoint.");
            }
        });
    }

    private static long userIdParam(HttpServletRequest req) throws SocialException {
        return SocialRules.parseUserId(req.getParameter("userId"));
    }

    /** {@code userId} if given, otherwise the signed-in user. */
    private static long userIdOrSelf(HttpServletRequest req, long viewerId)
            throws SocialException {
        String raw = req.getParameter("userId");
        return raw == null || raw.isBlank() ? viewerId : SocialRules.parseUserId(raw);
    }

    private static long userIdBody(HttpServletRequest req) throws SocialException, IOException {
        JsonObject body = SocialHttp.readJsonObject(req);
        return SocialRules.parseUserId(SocialHttp.stringField(body, "userId"));
    }
}
