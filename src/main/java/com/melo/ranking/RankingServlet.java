package com.melo.ranking;

import com.google.gson.JsonObject;
import com.melo.auth.AccountException;
import com.melo.auth.AuthContext;
import com.melo.auth.Json;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

@WebServlet("/api/ranking/*")
public final class RankingServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;
    private static final String WORKFLOW = RankingServlet.class.getName() + ".workflow";
    private transient RankingService service;

    @Override public void init() { service = new RankingService(); }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            if (!route(req).isEmpty()) throw new AccountException(404, "NOT_FOUND", "Unknown ranking endpoint.", null);
            Json.send(resp, 200, service.lists(AuthContext.requireUserId(req)));
        } catch (AccountException e) { Json.error(resp, e); }
        catch (SQLException e) { failed(req, resp, e); }
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            long userId = AuthContext.requireUserId(req);
            AuthContext.verifyCsrf(req);
            JsonObject body = Json.body(req);
            HttpSession session = req.getSession();
            Object result;
            synchronized (session) {
                switch (route(req)) {
                    case "start" -> {
                        var workflow = service.begin(userId, number(body, "itemId", false), Json.string(body, "tier"), bool(body, "rerank"));
                        // A new start supersedes an abandoned comparison without changing any rows.
                        session.setAttribute(WORKFLOW, workflow);
                        result = service.state(workflow);
                        if (((RankingService.Step) result).finished()) session.removeAttribute(WORKFLOW);
                    }
                    case "answer", "skip" -> {
                        RankingService.Workflow workflow = workflow(session, body, userId);
                        result = service.answer(workflow, Math.toIntExact(number(body, "step", true)),
                                Json.string(body, "choice"), route(req).equals("skip"));
                        if (((RankingService.Step) result).finished()) session.removeAttribute(WORKFLOW);
                    }
                    case "cancel" -> {
                        // A stale tab may cancel only its own workflow.
                        var current = session.getAttribute(WORKFLOW);
                        if (current instanceof RankingService.Workflow workflow && workflow.id.equals(Json.string(body, "sessionId")))
                            session.removeAttribute(WORKFLOW);
                        result = Map.of("cancelled", true);
                    }
                    case "move", "remove" -> {
                        Integer position = route(req).equals("move") ? Math.toIntExact(number(body, "position", false)) : null;
                        service.change(userId, number(body, "itemId", false), number(body, "version", true), position);
                        result = Map.of("saved", true);
                    }
                    default -> throw new AccountException(404, "NOT_FOUND", "Unknown ranking endpoint.", null);
                }
            }
            Json.send(resp, 200, result);
        } catch (AccountException e) { Json.error(resp, e); }
        catch (IllegalArgumentException | ArithmeticException e) {
            Json.error(resp, new AccountException(400, "INVALID_RANKING", e.getMessage(), null));
        } catch (SQLException e) {
            HttpSession session = req.getSession(false);
            if (session != null) synchronized (session) { session.removeAttribute(WORKFLOW); }
            failed(req, resp, e);
        }
    }

    private static RankingService.Workflow workflow(HttpSession session, JsonObject body, long userId) {
        Object current = session.getAttribute(WORKFLOW);
        if (!(current instanceof RankingService.Workflow workflow) || workflow.userId != userId ||
                !workflow.id.equals(Json.string(body, "sessionId")) || System.currentTimeMillis() > workflow.expiresAt)
            throw new AccountException(409, "RANKING_CHANGED", "That comparison expired or changed. Start again.", null);
        return workflow;
    }
    private static long number(JsonObject body, String name, boolean zeroAllowed) {
        try {
            var value = body.get(name);
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) throw new ArithmeticException();
            long number = value.getAsBigDecimal().longValueExact();
            if (number < (zeroAllowed ? 0 : 1)) throw new ArithmeticException();
            return number;
        } catch (ArithmeticException | NumberFormatException e) {
            throw new AccountException(400, "INVALID_FIELD", name + " must be a " + (zeroAllowed ? "nonnegative" : "positive") + " integer.", name);
        }
    }
    private static boolean bool(JsonObject body, String name) {
        var value = body.get(name);
        if (value == null) return false;
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
            throw new AccountException(400, "INVALID_FIELD", name + " must be true or false.", name);
        return value.getAsBoolean();
    }
    private static String route(HttpServletRequest req) {
        String path = req.getPathInfo();
        return path == null || path.equals("/") ? "" : path.substring(1);
    }
    private void failed(HttpServletRequest req, HttpServletResponse resp, SQLException e) throws IOException {
        log("Ranking request failed: " + req.getRequestURI(), e);
        Json.error(resp, new AccountException(503, "SERVICE_UNAVAILABLE", "Rankings are unavailable. Please try again.", null));
    }
}
