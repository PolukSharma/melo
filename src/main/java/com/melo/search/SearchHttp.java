package com.melo.search;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;

/**
 * Request and response helpers shared by SearchServlet and ItemServlet. Same envelope and headers
 * as ExploreServlet and Member 5's SocialHttp.
 */
final class SearchHttp {

    // serializeNulls keeps every field present, matching the Explore and social responses.
    static final Gson GSON = new GsonBuilder().serializeNulls().create();
    static final String SERVER_ERROR_MESSAGE = "Something went wrong. Please try again.";
    // TODO(Member 1): swap for the shared authentication filter/helper when it exists.
    private static final String SESSION_USER_ID = "userId";

    private SearchHttp() {
    }

    /** The signed-in user's ID from the session, or null when nobody is logged in. */
    static Long sessionUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        Object id = session == null ? null : session.getAttribute(SESSION_USER_ID);
        return id instanceof Number ? ((Number) id).longValue() : null;
    }

    static long requireLong(HttpServletRequest req, String name) {
        try {
            return Long.parseLong(req.getParameter(name));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " is required and must be a number");
        }
    }

    static void writeOk(HttpServletResponse resp, Object data) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("ok", true);
        body.add("data", GSON.toJsonTree(data));
        write(resp, 200, body);
    }

    static void writeError(HttpServletResponse resp, int status, String code, String message)
            throws IOException {
        JsonObject err = new JsonObject();
        err.addProperty("code", code);
        err.addProperty("message", message);
        JsonObject body = new JsonObject();
        body.addProperty("ok", false);
        body.add("error", err);
        write(resp, status, body);
    }

    private static void write(HttpServletResponse resp, int status, JsonObject body)
            throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json; charset=UTF-8");
        // "Already ranked" marks depend on the viewer, so responses are never cached.
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(GSON.toJson(body));
    }
}
