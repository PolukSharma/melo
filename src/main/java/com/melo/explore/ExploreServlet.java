package com.melo.explore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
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
 * JSON endpoints for Explore and charts. Every response uses the Melo envelope:
 *   success: {"ok":true,"data":...}
 *   failure: {"ok":false,"error":{"code":"...","message":"..."}}
 *
 *   GET api/explore?type=song|album&sort=users|average   -> ExploreItem[]
 *   GET api/explore/item?itemId=N                        -> ExploreItem (stats)
 *   GET api/charts/distribution?itemId=N&scope=all|friends -> {itemId,scope,bands[11],total}
 *   GET api/charts/community?type=song|album&scope=all|friends -> ExploreItem[]
 *
 * Returns 401 when no user is logged in, except that guests may read the public Community Chart
 * (scope=all). Same envelope and headers as SocialHttp.
 * TODO(Member 1): swap the inline session check for the shared authentication filter.
 * The JSON envelope matches the other feature APIs.
 */
@WebServlet(urlPatterns = {
        "/api/explore", "/api/explore/item",
        "/api/charts/distribution", "/api/charts/community"})
public class ExploreServlet extends HttpServlet {

    // serializeNulls keeps every field present, matching the social endpoints' responses.
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();
    // TODO(Member 1): confirm the session attribute name for the signed-in user ID.
    private static final String SESSION_USER_ID = "userId";

    private final ExploreService service = new ExploreService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Long userId = currentUserId(req);
        // Guests may read only the public Community Chart (scope=all); AuthFilter enforces the same rule.
        boolean guestChart = userId == null && "/api/charts/community".equals(req.getServletPath())
                && isPublicScope(req.getParameter("scope"));
        if (userId == null && !guestChart) {
            error(resp, 401, "UNAUTHORIZED", "Please log in.");
            return;
        }
        if (userId == null) {
            userId = 0L; // no viewer; the public chart does not depend on one
        }
        try {
            switch (req.getServletPath()) {
                case "/api/explore":
                    handleExplore(req, resp);
                    break;
                case "/api/explore/item":
                    handleItem(req, resp);
                    break;
                case "/api/charts/distribution":
                    handleDistribution(req, resp, userId);
                    break;
                case "/api/charts/community":
                    handleCommunity(req, resp, userId);
                    break;
                default:
                    error(resp, 404, "NOT_FOUND", "Unknown endpoint.");
            }
        } catch (IllegalArgumentException e) {
            error(resp, 400, "BAD_REQUEST", e.getMessage());
        } catch (SQLException | IllegalStateException e) {
            log("Explore/chart query failed", e);
            error(resp, 500, "SERVER_ERROR", "Something went wrong. Please try again.");
        }
    }

    private void handleExplore(HttpServletRequest req, HttpServletResponse resp)
            throws IOException, SQLException {
        List<ExploreItem> items = service.topItems(req.getParameter("type"), req.getParameter("sort"));
        ok(resp, items);
    }

    private void handleItem(HttpServletRequest req, HttpServletResponse resp)
            throws IOException, SQLException {
        long itemId = requireLong(req, "itemId");
        Optional<ExploreItem> item = service.itemDetails(itemId);
        if (item.isEmpty()) {
            error(resp, 404, "NOT_FOUND", "Item not found.");
            return;
        }
        ok(resp, item.get());
    }

    private void handleDistribution(HttpServletRequest req, HttpServletResponse resp, long userId)
            throws IOException, SQLException {
        long itemId = requireLong(req, "itemId");
        Scope scope = Scope.parse(req.getParameter("scope"));
        int[] bands = service.distribution(itemId, scope, userId);
        int total = 0;
        for (int b : bands) {
            total += b;
        }
        JsonObject data = new JsonObject();
        data.addProperty("itemId", itemId);
        data.addProperty("scope", scope.name().toLowerCase());
        data.add("bands", GSON.toJsonTree(bands));
        data.addProperty("total", total);
        ok(resp, data);
    }

    private void handleCommunity(HttpServletRequest req, HttpServletResponse resp, long userId)
            throws IOException {
        Scope scope = Scope.parse(req.getParameter("scope"));
        ok(resp, service.communityChart(req.getParameter("type"), scope, userId));
    }

    // ---- helpers -------------------------------------------------------

    private static boolean isPublicScope(String raw) {
        return raw == null || raw.isBlank() || raw.trim().equalsIgnoreCase("all");
    }

    private static Long currentUserId(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        Object id = session == null ? null : session.getAttribute(SESSION_USER_ID);
        return id instanceof Number ? ((Number) id).longValue() : null;
    }

    private static long requireLong(HttpServletRequest req, String name) {
        String raw = req.getParameter(name);
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException | NullPointerException e) {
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

    private static void write(HttpServletResponse resp, int status, JsonObject body) throws IOException {
        resp.setStatus(status);
        resp.setContentType("application/json; charset=UTF-8");
        // Friends results depend on who the viewer follows, so never serve them from cache.
        resp.setHeader("Cache-Control", "no-store");
        resp.getWriter().write(GSON.toJson(body));
    }
}
