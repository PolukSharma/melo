package com.melo.search;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;

/**
 * Song and album search (Task 2).
 *
 *   GET api/search?q=ok+computer            -> songs, then albums
 *   GET api/search?q=ok+computer&type=album -> one type only
 *   GET api/search?q=radiohead&by=artist    -> by=song|album|artist: songs by title, albums by title,
 *                                              or songs and albums by artist name
 *
 * data: {"items": ItemJson[], "fromCache": boolean, "message": string or null}
 */
@WebServlet("/api/search")
public class SearchServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private final transient SearchService service = new SearchService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Long userId = SearchHttp.sessionUserId(req);
        if (userId == null) {
            SearchHttp.writeError(resp, 401, "UNAUTHORIZED", "Please log in.");
            return;
        }
        try {
            SearchHttp.writeOk(resp, service.search(userId, req.getParameter("q"), req.getParameter("type"),
                    req.getParameter("by")));
        } catch (IllegalArgumentException e) {
            SearchHttp.writeError(resp, 400, "BAD_REQUEST", e.getMessage());
        } catch (SQLException | IllegalStateException e) {
            log("Search failed", e);
            SearchHttp.writeError(resp, 500, "SERVER_ERROR", SearchHttp.SERVER_ERROR_MESSAGE);
        }
    }
}
