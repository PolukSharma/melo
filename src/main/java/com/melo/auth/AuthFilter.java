package com.melo.auth;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.Set;

/** Default-deny access: only account entry points and static assets are public. */
@jakarta.servlet.annotation.WebFilter(urlPatterns = "/*")
public final class AuthFilter implements Filter {
    private static final Set<String> PUBLIC_API = Set.of("/api/auth/session", "/api/auth/login", "/api/auth/register");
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
        }
        boolean signedIn = AuthContext.userId(request) != null;
        boolean accountPage = path.equals("/login.html") || path.equals("/register.html");
        if (path.equals("/") || path.isEmpty() || (accountPage && signedIn)) {
            response.sendRedirect(signedIn ? AuthContext.landingUrl(request) : request.getContextPath() + "/login.html"); return;
        }
        try {
            if (!signedIn && !(accountPage || staticFile || PUBLIC_API.contains(path))) {
                if (api) throw new AccountException(401, "AUTH_REQUIRED", "Please log in to continue.", null);
                response.sendRedirect(request.getContextPath() + "/login.html"); return;
            }
            if (path.startsWith("/api/auth/") && !Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())) AuthContext.verifyCsrf(request);
            chain.doFilter(request, response);
        } catch (AccountException e) { Json.error(response, e); }
    }
}
