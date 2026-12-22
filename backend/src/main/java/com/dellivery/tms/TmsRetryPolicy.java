package com.dellivery.tms;

import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import org.springframework.web.client.ResourceAccessException;

/** Retries only throttling, server errors, and known transient transport failures. */
public class TmsRetryPolicy {

    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration duration) throws InterruptedException;
    }

    private final TmsProperties properties;
    private final TmsRateLimiter rateLimiter;
    private final Sleeper sleeper;
    private final DoubleSupplier random;
    private final Clock clock;

    public TmsRetryPolicy(TmsProperties properties, TmsRateLimiter rateLimiter) {
        this(properties, rateLimiter, TmsRetryPolicy::defaultSleep,
                () -> ThreadLocalRandom.current().nextDouble(), Clock.systemUTC());
    }

    public TmsRetryPolicy(TmsProperties properties, TmsRateLimiter rateLimiter,
            Sleeper sleeper, DoubleSupplier random, Clock clock) {
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.sleeper = sleeper;
        this.random = random;
        this.clock = clock;
    }

    public <T> T execute(String apiKey, Supplier<T> request) {
        for (int attempt = 0; ; attempt++) {
            rateLimiter.acquire(apiKey);
            try {
                return request.get();
            } catch (TmsHttpStatusException exception) {
                if (!isRetryableStatus(exception.statusCode())) {
                    throw new TmsClientException("TMS request failed with HTTP " + exception.statusCode());
                }
                if (attempt >= properties.getMaxRetries()) {
                    throw new TmsClientException("TMS request failed after retrying HTTP " + exception.statusCode());
                }
                sleep(retryDelay(attempt, exception.retryAfter()));
            } catch (ResourceAccessException exception) {
                if (!isTransientConnectionFailure(exception)) {
                    throw new TmsClientException("TMS request failed due to a non-transient connection error");
                }
                if (attempt >= properties.getMaxRetries()) {
                    throw new TmsClientException("TMS request failed after transient connection retries");
                }
                sleep(backoff(attempt));
            }
        }
    }

    private boolean isRetryableStatus(int statusCode) {
        return statusCode == 429 || statusCode >= 500 && statusCode <= 599;
    }

    private Duration retryDelay(int attempt, String retryAfter) {
        Duration backoff = backoff(attempt);
        Duration serverDelay = parseRetryAfter(retryAfter);
        return serverDelay != null && serverDelay.compareTo(backoff) > 0 ? serverDelay : backoff;
    }

    private Duration backoff(int attempt) {
        long multiplier = 1L << Math.min(attempt, 30);
        Duration capped;
        try {
            capped = properties.getInitialBackoff().multipliedBy(multiplier);
        } catch (ArithmeticException exception) {
            capped = properties.getMaxBackoff();
        }
        if (capped.compareTo(properties.getMaxBackoff()) > 0) {
            capped = properties.getMaxBackoff();
        }
        double factor = Math.max(0, Math.min(1, properties.getJitterFactor()));
        double jitterMultiplier = 1 - factor + 2 * factor * random.getAsDouble();
        long jitteredNanos = Math.max(0, Math.round(capped.toNanos() * jitterMultiplier));
        return Duration.ofNanos(Math.min(jitteredNanos, properties.getMaxBackoff().toNanos()));
    }

    private Duration parseRetryAfter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Duration.ofSeconds(Math.max(0, Long.parseLong(value.trim())));
        } catch (NumberFormatException ignored) {
            try {
                var retryAt = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
                Duration delay = Duration.between(clock.instant(), retryAt);
                return delay.isNegative() ? Duration.ZERO : delay;
            } catch (RuntimeException invalidDate) {
                return null;
            }
        }
    }

    private boolean isTransientConnectionFailure(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException || cause instanceof SocketException
                    || cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException
                    || cause instanceof UnknownHostException) {
                return true;
            }
        }
        return false;
    }

    private void sleep(Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            return;
        }
        try {
            sleeper.sleep(duration);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new TmsClientException("Interrupted while waiting before a TMS retry");
        }
    }

    private static void defaultSleep(Duration duration) throws InterruptedException {
        long millis = duration.toMillis();
        int nanos = (int) duration.minusMillis(millis).toNanos();
        Thread.sleep(millis, nanos);
    }
}
