package com.dellivery.tms;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.LongSupplier;

/** A per-API-key sliding-window limiter. Every acquire corresponds to one outbound attempt. */
public class TmsRateLimiter {

    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private final int requestLimit;
    private final long windowNanos;
    private final LongSupplier nanoTime;
    private final Sleeper sleeper;
    private final ConcurrentMap<String, Deque<Long>> requestsByKey = new ConcurrentHashMap<>();

    public TmsRateLimiter(int requestLimit, Duration window) {
        this(requestLimit, window, System::nanoTime, TmsRateLimiter::sleep);
    }

    public TmsRateLimiter(int requestLimit, Duration window, LongSupplier nanoTime, Sleeper sleeper) {
        if (requestLimit < 1 || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("Rate-limit request count and window must be positive");
        }
        this.requestLimit = requestLimit;
        this.windowNanos = window.toNanos();
        this.nanoTime = nanoTime;
        this.sleeper = sleeper;
    }

    public void acquire(String apiKey) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("A TMS API key is required");
        }
        Deque<Long> timestamps = requestsByKey.computeIfAbsent(apiKey, ignored -> new ArrayDeque<>());
        while (true) {
            long waitNanos;
            synchronized (timestamps) {
                long now = nanoTime.getAsLong();
                while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= windowNanos) {
                    timestamps.removeFirst();
                }
                if (timestamps.size() < requestLimit) {
                    timestamps.addLast(now);
                    return;
                }
                waitNanos = windowNanos - (now - timestamps.peekFirst());
            }
            try {
                sleeper.sleep(Duration.ofNanos(Math.max(1, waitNanos)));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new TmsClientException("Interrupted while waiting for the TMS rate limit window");
            }
        }
    }

    private static void sleep(Duration duration) throws InterruptedException {
        long millis = duration.toMillis();
        int nanos = (int) (duration.minusMillis(millis).toNanos());
        Thread.sleep(millis, nanos);
    }
}
