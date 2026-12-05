package com.melo.search;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Item page data (Design 5.2, Task 6): title, artist, cover, release year, album or track count,
 * and the viewer's "Already ranked" mark. Average position and the chart come from Member 7.
 *
 *   GET api/item?itemId=12 -> ItemJson
 */
@WebServlet("/api/item")
public class ItemServlet extends HttpServlet {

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
            Optional<ItemJson> item = service.getItem(userId, SearchHttp.requireLong(req, "itemId"));
            if (item.isEmpty()) {
                SearchHttp.writeError(resp, 404, "NOT_FOUND", "Item not found.");
                return;
            }
            SearchHttp.writeOk(resp, item.get());
        } catch (IllegalArgumentException e) {
            SearchHttp.writeError(resp, 400, "BAD_REQUEST", e.getMessage());
        } catch (SQLException | IllegalStateException e) {
            log("Item lookup failed", e);
            SearchHttp.writeError(resp, 500, "SERVER_ERROR", SearchHttp.SERVER_ERROR_MESSAGE);
        }
    }
}
