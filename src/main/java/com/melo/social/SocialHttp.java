package com.melo.social;

import com.google.gson.Gson;
import com.melo.auth.AccountException;
import com.melo.auth.AuthContext;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import jakarta.servlet.GenericServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.BufferedReader;
import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Request and response plumbing shared by ProfileServlet and SocialServlet.
 *
 * <p>Authentication is also enforced globally by AuthFilter; this class reads the same session
 * attribute. The JSON envelope matches the other feature APIs.
 */
final class SocialHttp {

    // serializeNulls keeps every field present, so "no cover art" arrives as null, not missing.
    static final Gson GSON = new GsonBuilder().serializeNulls().create();
    private static final int MAX_BODY_CHARS = 10_000;
    private static final String SERVER_ERROR_MESSAGE = "Something went wrong. Please try again.";

    /** One endpoint's work, given the signed-in user's ID. Returns the {@code data} value. */
    @FunctionalInterface
    interface Action {
        Object run(long viewerId) throws SocialException, SQLException, IOException;
    }

    private SocialHttp() {
    }

    /**
     * Runs an action for the signed-in user and writes the envelope. Sends 401 with no session,
     * the exception's status for {@link SocialException}, and a generic 500 for anything else.
     */
    static void respond(GenericServlet servlet, HttpServletRequest req, HttpServletResponse resp,
            Action action) throws IOException {
        Long viewerId = sessionUserId(req);
        if (viewerId == null) {
            writeError(resp, 401, "UNAUTHORIZED", "Please log in to continue.");
            return;
        }
        if (!isReadOnly(req.getMethod())) {
            // Follow, unfollow, username and privacy changes need the session's CSRF token,
            // the same rule AuthServlet and RankingServlet already apply.
            try {
                AuthContext.verifyCsrf(req);
            } catch (AccountException e) {
                writeError(resp, e.status(), e.code(), e.getMessage());
                return;
            }
        }
        try {
            writeOk(resp, action.run(viewerId));
        } catch (SocialException e) {
            writeError(resp, e.getStatus(), e.getCode(), e.getMessage());
        } catch (SQLException | RuntimeException e) {
            servlet.log("Request failed: " + req.getMethod() + " " + req.getRequestURI(), e);
            writeError(resp, 500, "SERVER_ERROR", SERVER_ERROR_MESSAGE);
        }
    }

    private static boolean isReadOnly(String method) {
        return "GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method);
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

    /** Reads a small JSON object body. */
    static JsonObject readJsonObject(HttpServletRequest req) throws SocialException, IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = req.getReader()) {
            char[] buffer = new char[1024];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                body.append(buffer, 0, read);
                if (body.length() > MAX_BODY_CHARS) {
                    throw SocialException.badRequest("The request is too large.");
                }
            }
        }
        try {
            JsonElement element = JsonParser.parseString(body.toString());
            if (!element.isJsonObject()) {
                throw SocialException.badRequest("The request must be a JSON object.");
            }
            return element.getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw SocialException.badRequest("The request must be a JSON object.");
        }
    }

    /** A JSON field as text for parsing, or null when missing or not a plain value. */
    static String stringField(JsonObject body, String name) {
        JsonElement value = body.get(name);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
    }

    static boolean booleanField(JsonObject body, String name) throws SocialException {
        JsonElement value = body.get(name);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw SocialException.badRequest(name + " must be true or false.");
        }
        return value.getAsBoolean();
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
        // Profiles can be private, so the browser must not serve them from cache after a change.
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(GSON.toJson(body));
    }
}
