package com.melo.auth;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

@jakarta.servlet.annotation.WebServlet(urlPatterns = "/api/auth/*", loadOnStartup = 1)
public final class AuthServlet extends HttpServlet {
    private AuthService auth;
    @Override public void init() throws ServletException {
        auth = (AuthService) getServletContext().getAttribute(AccountsBootstrap.SERVICE);
        if (auth == null) throw new ServletException("Accounts service was not initialized");
    }
    @Override protected void service(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String route = request.getPathInfo() == null ? "" : request.getPathInfo();
        String method = request.getMethod();
        try {
            if (method.equals("GET") && route.equals("/session")) {
                Long id = AuthContext.userId(request);
                User user = id == null ? null : auth.currentUser(id);
                Json.send(response, 200, new SessionResponse(user != null, user, AuthContext.csrfToken(request.getSession()),
                        user == null ? null : AuthContext.landingUrl(request)));
            } else if (method.equals("GET") && route.equals("/me")) {
                Json.send(response, 200, Map.of("user", auth.currentUser(AuthContext.requireUserId(request))));
            } else if (method.equals("POST") && (route.equals("/register") || route.equals("/login"))) {
                var body = Json.body(request);
                User user = route.equals("/register")
                        ? auth.register(Json.string(body, "username"), Json.string(body, "password"), Json.string(body, "confirmPassword"))
                        : auth.login(Json.string(body, "username"), Json.string(body, "password"));
                AuthContext.signIn(request, user);
                Json.send(response, route.equals("/register") ? 201 : 200, Map.of(
                        "user", user, "csrfToken", AuthContext.csrfToken(request.getSession()),
                        "redirectUrl", AuthContext.landingUrl(request)));
            } else if (method.equals("POST") && route.equals("/logout")) {
                AuthContext.requireUserId(request); AuthContext.signOut(request, response);
                Json.send(response, 200, Map.of("redirectUrl", request.getContextPath() + "/login.html"));
            } else {
                boolean known = java.util.Set.of("/session", "/me", "/register", "/login", "/logout").contains(route);
                if (known) response.setHeader("Allow", switch (route) {
                    case "/session", "/me" -> "GET"; default -> "POST";
                });
                throw new AccountException(known ? 405 : 404, known ? "METHOD_NOT_ALLOWED" : "NOT_FOUND",
                        known ? "This method is not supported." : "Endpoint not found.", null);
            }
        } catch (AccountException e) {
            if (e.code().equals("SESSION_EXPIRED")) AuthContext.signOut(request, response);
            Json.error(response, e);
        } catch (SQLException e) {
            getServletContext().log("Accounts database operation failed", e);
            Json.error(response, new AccountException(503, "SERVICE_UNAVAILABLE", "Accounts are temporarily unavailable. Please try again.", null));
        }
    }
    private record SessionResponse(boolean authenticated, User user, String csrfToken, String redirectUrl) {}
}
