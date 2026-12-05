package com.melo.auth;

import jakarta.servlet.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

public final class AuthContext {
    public static final String USER_ID = "userId";
    private static final String CSRF = "melo.csrfToken";
    private static final SecureRandom RANDOM = new SecureRandom();
    private AuthContext() {}

    public static String landingUrl(HttpServletRequest request) {
        String path = "/ranking.html";
        try {
            if (request.getServletContext().getResource(path) == null) {
                path = "/account.html";
            }
        } catch (java.net.MalformedURLException e) {
            throw new IllegalStateException("Invalid landing page path", e);
        }
        return request.getContextPath() + path;
    }

    public static Long userId(HttpServletRequest request) {
        HttpSession s = request.getSession(false);
        return s != null && s.getAttribute(USER_ID) instanceof Long id ? id : null;
    }
    /** Feature servlets must use this ID, never a userId supplied in JSON. */
    public static long requireUserId(HttpServletRequest request) {
        Long id = userId(request);
        if (id == null) throw new AccountException(401, "AUTH_REQUIRED", "Please log in to continue.", null);
        return id;
    }
    public static String csrfToken(HttpSession session) {
        synchronized (session) {
            String existing = (String) session.getAttribute(CSRF);
            if (existing != null) return existing;
            byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            session.setAttribute(CSRF, token); return token;
        }
    }
    public static void verifyCsrf(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        String expected = session == null ? null : (String) session.getAttribute(CSRF);
        String supplied = request.getHeader("X-CSRF-Token");
        if (expected == null || supplied == null || !MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)))
            throw new AccountException(403, "CSRF_INVALID", "Your session changed. Refresh the page and try again.", null);
    }
    public static void signIn(HttpServletRequest request, User user) {
        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();
        HttpSession fresh = request.getSession(true);
        fresh.setMaxInactiveInterval(30 * 60);
        fresh.setAttribute(USER_ID, user.userId());
        csrfToken(fresh);
    }
    public static void signOut(HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();
        Cookie cookie = new Cookie("JSESSIONID", "");
        cookie.setPath(request.getContextPath().isEmpty() ? "/" : request.getContextPath());
        cookie.setMaxAge(0); cookie.setHttpOnly(true); cookie.setSecure(request.isSecure());
        cookie.setAttribute("SameSite", "Lax"); response.addCookie(cookie);
    }
}
