package com.melo.social;

import com.melo.db.Database;

import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Profile endpoints. Every route needs a signed-in user. Edits always apply to the session user.
 *
 * <pre>
 * GET  api/profile                       the signed-in user's profile
 * GET  api/profile?userId=12             another user's profile
 * GET  api/profile/rankings?userId=12&amp;type=song|album
 * POST api/profile/update                {"username": "newname"}
 * POST api/profile/visibility            {"isPublic": false}
 * </pre>
 */
@WebServlet("/api/profile/*")
public class ProfileServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private transient ProfileService service;

    @Override
    public void init() {
        service = new ProfileService(new Database());
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String route = SocialHttp.route(req);
        SocialHttp.respond(this, req, resp, viewerId -> {
            switch (route) {
                case "":
                    return service.getProfile(viewerId, userIdOrSelf(req, viewerId));
                case "rankings":
                    return service.getRankings(viewerId, userIdOrSelf(req, viewerId),
                            req.getParameter("type"));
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
                case "update": {
                    JsonObject body = SocialHttp.readJsonObject(req);
                    return service.updateUsername(viewerId,
                            SocialHttp.stringField(body, "username"));
                }
                case "visibility": {
                    JsonObject body = SocialHttp.readJsonObject(req);
                    return service.setVisibility(viewerId,
                            SocialHttp.booleanField(body, "isPublic"));
                }
                default:
                    throw SocialException.notFound("Unknown endpoint.");
            }
        });
    }

    /** {@code userId} if given, otherwise the signed-in user. */
    private static long userIdOrSelf(HttpServletRequest req, long viewerId)
            throws SocialException {
        String raw = req.getParameter("userId");
        return raw == null || raw.isBlank() ? viewerId : SocialRules.parseUserId(raw);
    }
}
