package com.melo.music;

/** Thrown when the external music source can't answer, so callers can fall back to cached data. */
public class MusicSourceException extends Exception {
    private static final long serialVersionUID = 1L;

    public enum Reason {
        /** Melo's own limiter or the source refused the request because of its request limit. */
        RATE_LIMITED,
        /** The source is down, unreachable, timed out, or sent a response we couldn't read. */
        UNAVAILABLE
    }

    private final Reason reason;

    public MusicSourceException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public MusicSourceException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

    public boolean isRateLimited() {
        return reason == Reason.RATE_LIMITED;
    }
}
