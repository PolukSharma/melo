package com.melo.music;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Limits external requests to one per interval (one per second for MusicBrainz, which allows an
 * average of 1 request per second per IP address). One instance must be shared by everything
 * that calls the source, so all of Melo stays under the limit together.
 *
 * Thread-safe. Each successful acquire reserves the next free time slot, so waiting callers are
 * served in order.
 */
public class RateLimiter {

    private final long intervalNanos;
    /** Earliest System.nanoTime() at which the next request may be sent. */
    private long nextFreeNanos;
    private boolean anyAcquired;

    public RateLimiter(Duration interval) {
        if (interval == null || interval.isNegative() || interval.isZero()) {
            throw new IllegalArgumentException("interval must be positive");
        }
        this.intervalNanos = interval.toNanos();
    }

    /** A limiter allowing one request per second. */
    public static RateLimiter onePerSecond() {
        return new RateLimiter(Duration.ofSeconds(1));
    }

    /**
     * Takes a slot only if one is free right now; never waits.
     *
     * @return true if the caller may send a request now, false if it must not
     */
    public boolean tryAcquire() {
        return reserve(0L) == 0L;
    }

    /**
     * Takes the next slot if it frees up within {@code timeout}, waiting for it if needed.
     *
     * @return true once the caller may send a request; false if no slot frees up within the
     *         timeout or the thread is interrupted while waiting
     */
    public boolean tryAcquire(long timeout, TimeUnit unit) {
        long waitNanos = reserve(unit.toNanos(Math.max(0L, timeout)));
        if (waitNanos < 0L) {
            return false;
        }
        if (waitNanos > 0L) {
            try {
                TimeUnit.NANOSECONDS.sleep(waitNanos);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    /**
     * Reserves the next slot if it starts within maxWaitNanos.
     *
     * @return nanoseconds the caller must wait before sending (0 = now), or -1 if refused
     */
    private synchronized long reserve(long maxWaitNanos) {
        long now = System.nanoTime();
        long start = (!anyAcquired || now - nextFreeNanos >= 0L) ? now : nextFreeNanos;
        long wait = start - now;
        if (wait > maxWaitNanos) {
            return -1L;
        }
        nextFreeNanos = start + intervalNanos;
        anyAcquired = true;
        return wait;
    }
}
