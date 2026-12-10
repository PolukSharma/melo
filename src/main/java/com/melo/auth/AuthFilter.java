package com.melo.auth;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;

/** Default-deny access: only account entry points and static assets are public. */
@jakarta.servlet.annotation.WebFilter(urlPatterns = "/*")
public final class AuthFilter implements Filter {
    private static final Set<String> PUBLIC_API = Set.of("/api/auth/session", "/api/auth/login", "/api/auth/register");
    /** The only pages and read-only data a guest (not signed in) may open: the public Community Chart. */
    private static final String GUEST_PAGE = "/community-chart.html";
    private static final String GUEST_CHART_API = "/api/charts/community";
    @Override public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String path = request.getServletPath();
        if (request.getPathInfo() != null) path += request.getPathInfo();
        boolean api = path.startsWith("/api/");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "same-origin");
        response.setHeader("X-Frame-Options", "DENY");
        boolean staticFile = path.startsWith("/js/") || path.startsWith("/css/")
                || path.startsWith("/assets/");
        if (!staticFile) {
            response.setHeader("Cache-Control", "no-store, max-age=0");
            response.setHeader("Pragma", "no-cache");
            response.setDateHeader("Expires", 0);
        } else {
            // Browsers revalidate CSS/JS on every load (a cheap 304 when unchanged), so an updated
            // page is never paired with an old cached script or stylesheet.
            response.setHeader("Cache-Control", "no-cache");
        }
        boolean signedIn = AuthContext.userId(request) != null;
        boolean accountPage = path.equals("/login.html") || path.equals("/register.html");
        if (path.equals("/") || path.isEmpty() || (accountPage && signedIn)) {
            response.sendRedirect(signedIn ? AuthContext.landingUrl(request) : request.getContextPath() + "/login.html"); return;
        }
        try {
            if (!signedIn && !(accountPage || staticFile || PUBLIC_API.contains(path) || guestAllowed(request, path))) {
                if (api) throw new AccountException(401, "UNAUTHORIZED", "Please log in to continue.", null);
                response.sendRedirect(request.getContextPath() + "/login.html"); return;
            }
            if (path.startsWith("/api/auth/") && !Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) AuthContext.verifyCsrf(request);
            chain.doFilter(request, response);
        } catch (AccountException e) { Json.error(response, e); }
    }

    /**
     * Guest mode: without signing in, a visitor may view the Community Chart page and its
     * public (scope=all) data. Friends-only data and every other page and endpoint need an account.
     */
    private static boolean guestAllowed(HttpServletRequest request, String path) {
        if (path.equals(GUEST_PAGE)) return request.getMethod().equals("GET");
        if (!path.equals(GUEST_CHART_API) || !request.getMethod().equals("GET")) return false;
        String scope = request.getParameter("scope");
        return scope == null || scope.isBlank() || scope.trim().equalsIgnoreCase("all");
    }
}
