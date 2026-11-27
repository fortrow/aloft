package io.extendedweb.aloft.server.base.http.engine;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lock-free, memory-bounded per-key token bucket rate limiter.
 */
public final class TokenBucketRateLimiter {

    private static final long MILLIS_TO_NANOS = 1_000_000L;

    private final long capacityNanos;
    private final long refillIntervalNanos;
    private final long windowNanos;
    private final int maxEntries;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger opsSinceSweep = new AtomicInteger(0);

    public TokenBucketRateLimiter(int maxRequests, long windowMillis, int maxEntries) {
        if (maxRequests < 1) throw new IllegalArgumentException("maxRequests must be >= 1");
        if (windowMillis < 100) throw new IllegalArgumentException("windowMillis must be >= 100");
        this.windowNanos = windowMillis * MILLIS_TO_NANOS;
        this.refillIntervalNanos = Math.max(1L, windowNanos / maxRequests);
        this.capacityNanos = this.refillIntervalNanos * maxRequests;
        this.maxEntries = Math.max(128, maxEntries);
    }

    public Decision tryConsume(String key) {
        if (key == null || key.isEmpty()) key = "unknown";
        long now = System.nanoTime();
        maybeEvict(now);

        Bucket bucket = buckets.computeIfAbsent(key, k -> new Bucket(now, capacityNanos));
        long remainingNanos = bucket.consume(now, refillIntervalNanos, capacityNanos);
        if (remainingNanos >= 0L) {
            int remaining = (int) (remainingNanos / refillIntervalNanos);
            return new Decision(true, remaining, 0L);
        }
        long waitNanos = -remainingNanos;
        long retryAfterSeconds = Math.max(1L, (waitNanos + 999_999_999L) / 1_000_000_000L);
        return new Decision(false, 0, retryAfterSeconds);
    }

    public int trackedKeys() {
        return buckets.size();
    }

    private void maybeEvict(long now) {
        if ((opsSinceSweep.incrementAndGet() & 0x3FF) != 0 && buckets.size() <= maxEntries) {
            return;
        }
        long staleCutoff = now - (windowNanos * 2L);
        Iterator<Map.Entry<String, Bucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Bucket> entry = it.next();
            if (entry.getValue().lastAccessNanos < staleCutoff) {
                it.remove();
            }
        }
        if (buckets.size() > maxEntries) {
            int toDrop = buckets.size() - (maxEntries * 3 / 4);
            Iterator<String> keyIt = buckets.keySet().iterator();
            while (toDrop > 0 && keyIt.hasNext()) {
                keyIt.next();
                keyIt.remove();
                toDrop--;
            }
        }
    }

    public record Decision(boolean allowed, int remaining, long retryAfterSeconds) { }

    private static final class Bucket {
        private final AtomicLong stateNanos;
        private volatile long lastAccessNanos;

        Bucket(long nowNanos, long initialTokensNanos) {
            // Store virtual "next allowed time" (GCRA algorithm) for lock-free single-CAS token bucket!
            this.stateNanos = new AtomicLong(nowNanos - initialTokensNanos);
            this.lastAccessNanos = nowNanos;
        }

        long consume(long nowNanos, long costNanos, long burstNanos) {
            this.lastAccessNanos = nowNanos;
            while (true) {
                long tat = stateNanos.get();
                long earliest = nowNanos - burstNanos;
                long base = Math.max(tat, earliest);
                long newTat = base + costNanos;
                if (newTat > nowNanos) {
                    return nowNanos - newTat; // negative = wait nanos
                }
                if (stateNanos.compareAndSet(tat, newTat)) {
                    return nowNanos - newTat; // >= 0 = remaining burst nanos
                }
            }
        }
    }
}
