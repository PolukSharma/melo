package com.melo.playlist;

import com.melo.auth.AccountException;
import com.melo.auth.AuthContext;
import com.melo.auth.Json;
import com.melo.ranking.RankingService;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.sql.SQLException;

@WebServlet("/api/playlist")
public final class PlaylistServlet extends HttpServlet {
    private static final long serialVersionUID = 1L;
    private transient RankingService rankings;
    private transient PlaylistService playlists;
    @Override public void init() { rankings = new RankingService(); playlists = new PlaylistService(); }
    @Override protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            var songs = rankings.lists(AuthContext.requireUserId(req)).songs();
            Json.send(resp, 200, playlists.getPlaylist(songs));
        } catch (AccountException e) { Json.error(resp, e); }
        catch (SQLException e) {
            log("Playlist request failed", e);
            Json.error(resp, new AccountException(503, "SERVICE_UNAVAILABLE", "Your playlist is unavailable. Please try again.", null));
        }
    }
}
