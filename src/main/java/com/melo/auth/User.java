package com.melo.auth;

/** Safe to return to the browser. Password hashes are deliberately absent. */
public record User(long userId, String username, boolean isPublic, String createdAt) {}
