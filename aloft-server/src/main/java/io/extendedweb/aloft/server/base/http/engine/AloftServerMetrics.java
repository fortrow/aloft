package io.extendedweb.aloft.server.base.http.engine;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.LongAdder;

/**
 * Lock-free request and security metrics for {@link AloftHttpServer}.
 */
public final class AloftServerMetrics {

    private final LongAdder totalRequests = new LongAdder();
    private final AtomicLong activeRequests = new AtomicLong();
    private final LongAdder status2xx = new LongAdder();
    private final LongAdder status3xx = new LongAdder();
    private final LongAdder status4xx = new LongAdder();
    private final LongAdder status5xx = new LongAdder();
    private final LongAdder rateLimited = new LongAdder();
    private final LongAdder securityRejected = new LongAdder();
    private final LongAdder cacheHits = new LongAdder();
    private final LongAdder gzipResponses = new LongAdder();
    private final LongAdder bytesSent = new LongAdder();

    void onRequestStart() {
        totalRequests.increment();
        activeRequests.incrementAndGet();
    }

    void onRequestEnd(int status, long bytes) {
        activeRequests.decrementAndGet();
        if (bytes > 0) bytesSent.add(bytes);
        if (status >= 200 && status < 300) status2xx.increment();
        else if (status >= 300 && status < 400) status3xx.increment();
        else if (status >= 400 && status < 500) status4xx.increment();
        else if (status >= 500) status5xx.increment();
    }

    void onRateLimited() { rateLimited.increment(); }
    void onSecurityRejected() { securityRejected.increment(); }
    void onCacheHit() { cacheHits.increment(); }
    void onGzipResponse() { gzipResponses.increment(); }

    public long totalRequests() { return totalRequests.sum(); }
    public long activeRequests() { return activeRequests.get(); }
    public long status2xx() { return status2xx.sum(); }
    public long status3xx() { return status3xx.sum(); }
    public long status4xx() { return status4xx.sum(); }
    public long status5xx() { return status5xx.sum(); }
    public long rateLimited() { return rateLimited.sum(); }
    public long securityRejected() { return securityRejected.sum(); }
    public long cacheHits() { return cacheHits.sum(); }
    public long gzipResponses() { return gzipResponses.sum(); }
    public long bytesSent() { return bytesSent.sum(); }
}
