package com.melo.music;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    @Test
    @DisplayName("TC-47: a second request within one second is rejected; a third after 1.1 s is allowed")
    void secondRequestRejectedAndThirdAllowedAfterOnePointOneSeconds() throws InterruptedException {
        RateLimiter limiter = RateLimiter.onePerSecond();
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());
        Thread.sleep(1100);
        assertTrue(limiter.tryAcquire());
    }

    @Test
    void firstRequestIsAllowedImmediately() {
        assertTrue(new RateLimiter(Duration.ofSeconds(10)).tryAcquire());
    }

    @Test
    void secondRequestInTheSameIntervalIsRefused() {
        RateLimiter limiter = new RateLimiter(Duration.ofSeconds(10));
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire(50, TimeUnit.MILLISECONDS));
    }

    @Test
    void waitsForTheNextSlotWhenTheTimeoutAllowsIt() {
        RateLimiter limiter = new RateLimiter(Duration.ofMillis(200));
        assertTrue(limiter.tryAcquire());
        long start = System.nanoTime();
        assertTrue(limiter.tryAcquire(1, TimeUnit.SECONDS));
        long waitedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        assertTrue(waitedMillis >= 100, "waited only " + waitedMillis + " ms");
    }

    @Test
    void refusedRequestDoesNotReserveASlot() {
        RateLimiter limiter = new RateLimiter(Duration.ofMillis(200));
        assertTrue(limiter.tryAcquire());
        assertFalse(limiter.tryAcquire());
        // If the refusal had reserved a slot, the next one would start at 400 ms, past this timeout.
        assertTrue(limiter.tryAcquire(300, TimeUnit.MILLISECONDS));
    }

    @Test
    void interruptedWaitGivesUpAndKeepsTheInterruptFlag() {
        RateLimiter limiter = new RateLimiter(Duration.ofSeconds(5));
        assertTrue(limiter.tryAcquire());
        Thread.currentThread().interrupt();
        try {
            assertFalse(limiter.tryAcquire(10, TimeUnit.SECONDS));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    void rejectsMissingOrNonPositiveInterval() {
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(null));
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new RateLimiter(Duration.ofSeconds(-1)));
    }
}
