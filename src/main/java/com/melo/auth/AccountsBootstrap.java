package com.melo.auth;

import jakarta.servlet.*;

/** Initializes accounts using the shared environment-configured JDBC factory. */
@jakarta.servlet.annotation.WebListener
public final class AccountsBootstrap implements ServletContextListener {
    public static final String SERVICE = AuthService.class.getName();
    @Override public void contextInitialized(ServletContextEvent event) {
        ServletContext context = event.getServletContext();
        if (context.getAttribute(SERVICE) != null) return; // Test/host application injection.
        context.getSessionCookieConfig().setHttpOnly(true);
        context.setSessionTrackingModes(java.util.Set.of(SessionTrackingMode.COOKIE));
        context.setAttribute(SERVICE, new AuthService(new UserDAO()));
    }
}
