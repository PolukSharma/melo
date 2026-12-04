package com.melo.search;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.melo.model.Item;
import com.melo.music.MusicSourceException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Music search and item metadata. Same envelope and headers as ExploreServlet and SocialHttp.
 *
 *   GET api/search?q=ok+computer&type=song|album  -> ItemJson[] (each saved, so each has an itemId)
 *   GET api/search/item?itemId=N                   -> ItemJson
 *
 * TODO(Member 1): swap the inline session check for the shared authentication filter.
 */
@WebServlet(urlPatterns = {"/api/search", "/api/search/item"})
public class SearchServlet extends HttpServlet {

    // serializeNulls keeps every field present, matching the Explore and social responses.
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();
    private static final String SESSION_USER_ID = "userId";
    private static final String BUSY_MESSAGE =
            "Music search is busy right now. Please try again in a moment.";

    private final SearchService service = new SearchService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (currentUserId(req) == null) {
            error(resp, 401, "UNAUTHORIZED", "Please log in.");
            return;
        }
        try {
            if ("/api/search/item".equals(req.getServletPath())) {
                handleItem(req, resp);
            } else {
                handleSearch(req, resp);
            }
        } catch (IllegalArgumentException e) {
            error(resp, 400, "BAD_REQUEST", e.getMessage());
        } catch (MusicSourceException e) {
            log("MusicBrainz search failed (" + e.getReason() + ")", e);
            error(resp, 500, "SERVER_ERROR", BUSY_MESSAGE);
        } catch (SQLException | IllegalStateException e) {
            log("Search or item query failed", e);
            error(resp, 500, "SERVER_ERROR", "Something went wrong. Please try again.");
        }
    }

    private void handleSearch(HttpServletRequest req, HttpServletResponse resp)
            throws IOException, SQLException, MusicSourceException {
        List<Item> items = service.search(req.getParameter("q"), req.getParameter("type"));
        ok(resp, items.stream().map(ItemJson::of).toList());
    }

    private void handleItem(HttpServletRequest req, HttpServletResponse resp)
            throws IOException, SQLException {
        Optional<Item> item = service.getItem(requireLong(req, "itemId"));
        if (item.isEmpty()) {
            error(resp, 404, "NOT_FOUND", "Item not found.");
            return;
        }
        ok(resp, ItemJson.of(item.get()));
    }

    // ---- helpers -------------------------------------------------------

    private static Long currentUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        Object id = session == null ? null : session.getAttribute(SESSION_USER_ID);
        return id instanceof Number ? ((Number) id).longValue() : null;
    }

    private static long requireLong(HttpServletRequest req, String name) {
        try {
            return Long.parseLong(req.getParameter(name));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " is required and must be a number");
        }
    }

    private static void ok(HttpServletResponse resp, Object data) throws IOException {
        JsonObject body = new JsonObject();
        body.addProperty("ok", true);
        body.add("data", GSON.toJsonTree(data));
        write(resp, 200, body);
    }

    private static void error(HttpServletResponse resp, int status, String code, String message)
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
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(GSON.toJson(body));
    }
}
