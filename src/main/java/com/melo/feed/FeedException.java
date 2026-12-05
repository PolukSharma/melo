package com.melo.feed;

/**
 * A user-safe failure from the feed endpoints. The servlet turns it into the error envelope with
 * the matching HTTP status. The message is shown to the user, so it must never contain SQL, stack
 * traces, or internal details.
 */
public class FeedException extends Exception {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final String code;

    public FeedException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static FeedException badRequest(String message) {
        return new FeedException(400, "BAD_REQUEST", message);
    }

    public static FeedException notFound(String message) {
        return new FeedException(404, "NOT_FOUND", message);
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
