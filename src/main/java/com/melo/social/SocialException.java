package com.melo.social;

/**
 * A user-safe failure from the social or profile services. The servlet turns it into the
 * error envelope with the matching HTTP status. The message is shown to the user, so it must
 * never contain SQL, stack traces, or internal details.
 */
public class SocialException extends Exception {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final String code;

    public SocialException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public static SocialException badRequest(String message) {
        return new SocialException(400, "BAD_REQUEST", message);
    }

    public static SocialException forbidden(String message) {
        return new SocialException(403, "FORBIDDEN", message);
    }

    public static SocialException notFound(String message) {
        return new SocialException(404, "NOT_FOUND", message);
    }

    public static SocialException conflict(String message) {
        return new SocialException(409, "CONFLICT", message);
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
