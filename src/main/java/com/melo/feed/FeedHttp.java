package com.melo.feed;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import jakarta.servlet.GenericServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Request and response plumbing for {@link FeedServlet}: session check and the JSON envelope.
 *
 * <p>TODO(Member 1): replace {@link #sessionUserId} with the shared authentication filter/helper.
 * TODO(Member 8): replace the envelope writers with the shared JSON helper in com.melo.util.
 */
final class FeedHttp {

    // serializeNulls keeps every field present, so "no new rank" arrives as null, not missing.
    static final Gson GSON = new GsonBuilder().serializeNulls().create();
    private static final String SERVER_ERROR_MESSAGE = "Something went wrong. Please try again.";

    /** One endpoint's work, given the signed-in user's ID. Returns the {@code data} value. */
    @FunctionalInterface
    interface Action {
        Object run(long viewerId) throws FeedException, SQLException;
    }

    private FeedHttp() {
    }

    /**
     * Runs an action for the signed-in user and writes the envelope. Sends 401 with no session,
     * the exception's status for {@link FeedException}, and a generic 500 for anything else.
     */
    static void respond(GenericServlet servlet, HttpServletRequest req, HttpServletResponse resp,
            Action action) throws IOException {
        Long viewerId = sessionUserId(req);
        if (viewerId == null) {
            writeError(resp, 401, "UNAUTHORIZED", "Please log in to continue.");
            return;
        }
        try {
            writeOk(resp, action.run(viewerId));
        } catch (FeedException e) {
            writeError(resp, e.getStatus(), e.getCode(), e.getMessage());
        } catch (SQLException | RuntimeException e) {
            servlet.log("Request failed: " + req.getMethod() + " " + req.getRequestURI(), e);
            writeError(resp, 500, "SERVER_ERROR", SERVER_ERROR_MESSAGE);
        }
    }

    /** The signed-in user from the HTTP session, never from a request parameter. */
    static Long sessionUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute("userId");
        return value instanceof Number ? ((Number) value).longValue() : null;
    }

    /** The part of the path after the servlet mapping, without slashes ("" for the root). */
    static String route(HttpServletRequest req) {
        String path = req.getPathInfo();
        if (path == null) {
            return "";
        }
        String trimmed = path.startsWith("/") ? path.substring(1) : path;
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    static void writeOk(HttpServletResponse resp, Object data) throws IOException {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("ok", true);
        envelope.put("data", data);
        write(resp, 200, envelope);
    }

    static void writeError(HttpServletResponse resp, int status, String code, String message)
            throws IOException {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("ok", false);
        envelope.put("error", error);
        write(resp, status, envelope);
    }

    private static void write(HttpServletResponse resp, int status, Object body)
            throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json; charset=UTF-8");
        // Feeds depend on who is asking and on privacy settings, so the browser must not cache them.
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(GSON.toJson(body));
    }
}
