package io.extendedweb.aloft.server.base.http.engine;

import com.fortrow.jflux.crypto.builtin.SHA;
import com.fortrow.jflux.ssl.SslCertKeyPair;
import com.fortrow.jflux.ssl.keystore.JavaKeyStore;
import com.fortrow.jflux.ssl.selfsigned.SelfSignedSSL;
import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib.modules.AloftTransport;
import org.eclipse.jetty.alpn.server.ALPNServerConnectionFactory;
import org.eclipse.jetty.http.HttpCompliance;
import org.eclipse.jetty.http.HttpField;
import org.eclipse.jetty.http.HttpHeader;
import org.eclipse.jetty.http.HttpScheme;
import org.eclipse.jetty.http.HttpStatus;
import org.eclipse.jetty.http.UriCompliance;
import org.eclipse.jetty.http2.server.HTTP2CServerConnectionFactory;
import org.eclipse.jetty.http2.server.HTTP2ServerConnectionFactory;
import org.eclipse.jetty.io.EndPoint;
import org.eclipse.jetty.server.ConnectionFactory;
import org.eclipse.jetty.server.Handler;
import org.eclipse.jetty.server.HttpConfiguration;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.HttpStream;
import org.eclipse.jetty.server.Request;
import org.eclipse.jetty.server.Response;
import org.eclipse.jetty.server.SecureRequestCustomizer;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.ServerConnector;
import org.eclipse.jetty.server.SslConnectionFactory;
import org.eclipse.jetty.util.Callback;
import org.eclipse.jetty.util.ssl.SslContextFactory;
import org.eclipse.jetty.util.thread.QueuedThreadPool;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;

/**
 * High-performance, security-hardened HTTP/1.1 + HTTP/2 + TLS 1.3 server engine for Aloft.
 *
 * <p>Built on Jetty 12 Core (zero servlet overhead) with JDK 25 Virtual Threads, strict RFC 9110
 * compliance, JFlux TLS/SSL provisioning, O(1) static + trie routing, lock-free per-IP token-bucket
 * rate limiting, pre-compressed GZIP + SHA-256 ETag response caching, and automatic security headers.
 */
public final class AloftHttpServer implements AutoCloseable {

    private static final String[] TLS_13_ONLY = new String[]{"TLSv1.3"};
    private static final String[] TLS_13_AND_12 = new String[]{"TLSv1.3", "TLSv1.2"};
    private static final String[] STRONG_CIPHERS = new String[]{
            "TLS_AES_256_GCM_SHA384",
            "TLS_CHACHA20_POLY1305_SHA256",
            "TLS_AES_128_GCM_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_RSA_WITH_AES_256_GCM_SHA384",
            "TLS_ECDHE_ECDSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_RSA_WITH_CHACHA20_POLY1305_SHA256",
            "TLS_ECDHE_ECDSA_WITH_AES_128_GCM_SHA256",
            "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256"
    };

    private final AloftServerConfig config;
    private final FastRouter router;
    private final FastResponseCache responseCache;
    private final TokenBucketRateLimiter rateLimiter;
    private final AloftServerMetrics metrics = new AloftServerMetrics();
    private final java.util.concurrent.ConcurrentHashMap<String, WsMount> wsMounts = new java.util.concurrent.ConcurrentHashMap<>();
    private final Server server;
    private ServerConnector httpConnector;
    private ServerConnector httpsConnector;
    private Path ephemeralTlsDir;

    private record WsMount(AloftTransport transport, AloftSessionManager sessionManager) {}

    /**
     * Mounts an RFC 6455 WebSocket {@link AloftTransport} on the given endpoint path (e.g. {@code "/ws"}).
     */
    public void mountWebSocket(String path, AloftTransport transport, AloftSessionManager sessionManager) {
        if (path == null || path.isBlank() || transport == null) return;
        wsMounts.put(FastRouter.normalizePath(path), new WsMount(transport, sessionManager));
    }

    public AloftHttpServer(AloftServerConfig config, FastRouter router) {
        this.config = Objects.requireNonNull(config, "config");
        this.router = Objects.requireNonNull(router, "router");
        this.responseCache = new FastResponseCache(
                config.getResponseCacheMaxEntries(),
                config.getResponseCacheMaxEntryBytes(),
                config.isGzipEnabled(),
                config.getGzipMinBytes()
        );
        AloftSecurityPolicy sec = config.getSecurityPolicy();
        this.rateLimiter = sec.isRateLimitEnabled()
                ? new TokenBucketRateLimiter(
                        sec.getRateLimitRequestsPerWindow(),
                        sec.getRateLimitWindowMillis(),
                        sec.getRateLimitMaxTrackedIps())
                : null;
        this.server = buildJettyServer();
    }

    public AloftHttpServer start() throws Exception {
        server.start();
        return this;
    }

    public void stop() throws Exception {
        if (server != null && !server.isStopped()) {
            server.stop();
        }
        cleanupEphemeralTls();
    }

    @Override
    public void close() throws Exception {
        stop();
    }

    public boolean isRunning() {
        return server != null && server.isRunning();
    }

    public int getHttpLocalPort() {
        return httpConnector == null ? -1 : httpConnector.getLocalPort();
    }

    public int getHttpsLocalPort() {
        return httpsConnector == null ? -1 : httpsConnector.getLocalPort();
    }

    public FastRouter router() { return router; }
    public FastResponseCache responseCache() { return responseCache; }
    public AloftServerMetrics metrics() { return metrics; }
    public AloftServerConfig config() { return config; }

    private Server buildJettyServer() {
        QueuedThreadPool threadPool = new QueuedThreadPool();
        threadPool.setName("aloft-http");
        if (config.isVirtualThreadsEnabled()) {
            threadPool.setVirtualThreadsExecutor(Executors.newVirtualThreadPerTaskExecutor());
        }

        Server jetty = new Server(threadPool);
        jetty.setStopAtShutdown(true);
        jetty.setStopTimeout(5_000L);

        HttpConfiguration baseHttpConfig = createBaseHttpConfig();

        if (config.isHttpEnabled()) {
            HttpConfiguration httpConfig = new HttpConfiguration(baseHttpConfig);
            if (config.isHttpsEnabled() && config.getHttpsPort() > 0) {
                httpConfig.setSecureScheme(HttpScheme.HTTPS.asString());
                httpConfig.setSecurePort(config.getHttpsPort());
            }

            List<ConnectionFactory> factories = new ArrayList<>();
            factories.add(new HttpConnectionFactory(httpConfig));
            if (config.isH2cEnabled() && !(config.isHttpsEnabled() && config.isRedirectHttpToHttps())) {
                factories.add(new HTTP2CServerConnectionFactory(httpConfig));
            }

            httpConnector = new ServerConnector(jetty, factories.toArray(ConnectionFactory[]::new));
            httpConnector.setHost(config.getBindHost());
            httpConnector.setPort(config.getHttpPort());
            httpConnector.setIdleTimeout(config.getIdleTimeout().toMillis());
            httpConnector.setAcceptQueueSize(config.getAcceptQueueSize());
            httpConnector.setReuseAddress(true);
            jetty.addConnector(httpConnector);
        }

        if (config.isHttpsEnabled()) {
            HttpConfiguration httpsConfig = new HttpConfiguration(baseHttpConfig);
            SecureRequestCustomizer src = new SecureRequestCustomizer();
            // Allow localhost / IP SNI cleanly while still enforcing standard TLS handshake
            src.setSniHostCheck(false);
            httpsConfig.addCustomizer(src);

            SslContextFactory.Server sslContextFactory = buildSslContextFactory();

            List<ConnectionFactory> factories = new ArrayList<>();
            if (config.isHttp2Enabled()) {
                ALPNServerConnectionFactory alpn = new ALPNServerConnectionFactory("h2", "http/1.1");
                alpn.setDefaultProtocol("http/1.1");
                factories.add(new SslConnectionFactory(sslContextFactory, alpn.getProtocol()));
                factories.add(alpn);
                factories.add(new HTTP2ServerConnectionFactory(httpsConfig));
                factories.add(new HttpConnectionFactory(httpsConfig));
            } else {
                HttpConnectionFactory h1 = new HttpConnectionFactory(httpsConfig);
                factories.add(new SslConnectionFactory(sslContextFactory, h1.getProtocol()));
                factories.add(h1);
            }

            httpsConnector = new ServerConnector(jetty, factories.toArray(ConnectionFactory[]::new));
            httpsConnector.setHost(config.getBindHost());
            httpsConnector.setPort(config.getHttpsPort());
            httpsConnector.setIdleTimeout(config.getIdleTimeout().toMillis());
            httpsConnector.setAcceptQueueSize(config.getAcceptQueueSize());
            httpsConnector.setReuseAddress(true);
            jetty.addConnector(httpsConnector);
        }

        jetty.setHandler(new AloftCoreHandler());
        return jetty;
    }

    private HttpConfiguration createBaseHttpConfig() {
        HttpConfiguration http = new HttpConfiguration();
        http.setSendServerVersion(false);
        http.setSendXPoweredBy(false);
        http.setSendDateHeader(true);
        http.setHttpCompliance(HttpCompliance.RFC7230);
        http.setUriCompliance(UriCompliance.UNAMBIGUOUS);
        http.setRequestHeaderSize(config.getMaxHeaderBytes());
        http.setResponseHeaderSize(config.getMaxHeaderBytes());
        http.setOutputBufferSize(config.getOutputBufferSize());
        return http;
    }

    private SslContextFactory.Server buildSslContextFactory() {
        SslContextFactory.Server ssl = new SslContextFactory.Server();
        SSLContext resolvedContext = resolveSslContext();
        ssl.setSslContext(resolvedContext);
        ssl.setIncludeProtocols(config.isAllowTls12Fallback() ? TLS_13_AND_12 : TLS_13_ONLY);
        ssl.setIncludeCipherSuites(STRONG_CIPHERS);
        ssl.setExcludeProtocols("SSL", "SSLv2", "SSLv2Hello", "SSLv3", "TLSv1", "TLSv1.1");
        ssl.setUseCipherSuitesOrder(true);
        ssl.setNeedClientAuth(config.isNeedClientAuth());
        ssl.setWantClientAuth(config.isWantClientAuth());
        ssl.setRenegotiationAllowed(false);
        return ssl;
    }

    private SSLContext resolveSslContext() {
        if (config.getSslContext() != null) {
            return config.getSslContext();
        }
        String tlsVersion = config.isAllowTls12Fallback() ? "" : "TLSv1.3";
        if (config.getJavaKeyStore() != null) {
            return config.getJavaKeyStore().ssl();
        }
        if (config.getTlsCertKeyPair() != null) {
            return new JavaKeyStore(config.getTlsCertKeyPair(), tlsVersion).ssl();
        }
        if (config.isAutoSelfSignedTls()) {
            try {
                ephemeralTlsDir = Files.createTempDirectory("aloft-tls-");
                String host = config.getTlsHostname();
                SslCertKeyPair pair = SelfSignedSSL.create(
                        ephemeralTlsDir.toString(),
                        "aloft-dev",
                        "US", "Dev", "Local", "Aloft", "Server",
                        host,
                        "DNS:" + host, "DNS:localhost", "IP:127.0.0.1"
                );
                return new JavaKeyStore(pair, tlsVersion).ssl();
            } catch (IOException e) {
                throw new IllegalStateException("Failed to create ephemeral self-signed TLS certificate", e);
            }
        }
        throw new IllegalStateException("HTTPS is enabled but no TLS certificate, keystore, SSLContext, or autoSelfSignedTls was configured.");
    }

    private void cleanupEphemeralTls() {
        if (ephemeralTlsDir == null) return;
        try {
            try (var stream = Files.walk(ephemeralTlsDir)) {
                stream.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                    try { Files.deleteIfExists(p); } catch (IOException ignored) { }
                });
            }
        } catch (IOException ignored) {
        } finally {
            ephemeralTlsDir = null;
        }
    }

    private final class AloftCoreHandler extends Handler.Abstract {

        @Override
        public boolean handle(Request request, Response response, Callback callback) {
            metrics.onRequestStart();
            final AloftSecurityPolicy sec = config.getSecurityPolicy();
            final boolean isSecure = request.isSecure();
            final String method = request.getMethod();
            final String rawUri = request.getHttpURI().asString();
            final String decodedPath = request.getHttpURI().getDecodedPath();
            final String clientIp = extractClientIp(request, sec);

            try {
                // 1. Optional HTTP -> HTTPS 308 Permanent Redirect
                if (!isSecure && config.isHttpsEnabled() && config.isRedirectHttpToHttps()) {
                    String host = stripPort(request.getHeaders().get(HttpHeader.HOST));
                    if (host == null || host.isBlank()) host = config.getTlsHostname();
                    int targetPort = getHttpsLocalPort() > 0 ? getHttpsLocalPort() : config.getHttpsPort();
                    String authority = (targetPort == 443) ? host : host + ":" + targetPort;
                    String pathAndQuery = request.getHttpURI().getPathQuery();
                    if (pathAndQuery == null || pathAndQuery.isEmpty()) pathAndQuery = "/";
                    applySecurityHeaders(response, sec, false);
                    response.setStatus(HttpStatus.PERMANENT_REDIRECT_308);
                    response.getHeaders().put(HttpHeader.LOCATION, "https://" + authority + pathAndQuery);
                    response.getHeaders().put(HttpHeader.CACHE_CONTROL, "no-store");
                    response.getHeaders().put(HttpHeader.CONTENT_LENGTH, "0");
                    metrics.onRequestEnd(HttpStatus.PERMANENT_REDIRECT_308, 0);
                    callback.succeeded();
                    return true;
                }

                // 2. Method allowlist
                if (!sec.isMethodAllowed(method)) {
                    metrics.onSecurityRejected();
                    sendSimpleError(response, callback, sec, isSecure, HttpStatus.METHOD_NOT_ALLOWED_405,
                            "Method not allowed", Map.of("Allow", String.join(", ", sec.getAllowedMethods())));
                    return true;
                }

                // 3. URI & Path traversal / length validation
                String uriError = sec.validateRawUri(rawUri, decodedPath);
                if (uriError != null) {
                    metrics.onSecurityRejected();
                    int code = rawUri != null && rawUri.length() > sec.getMaxUriLength()
                            ? HttpStatus.URI_TOO_LONG_414
                            : HttpStatus.BAD_REQUEST_400;
                    sendSimpleError(response, callback, sec, isSecure, code, uriError, Map.of());
                    return true;
                }

                // 4. Declared Content-Length pre-check (fast-fail before reading body)
                long declaredLen = request.getLength();
                if (declaredLen > sec.getMaxBodyBytes()) {
                    metrics.onSecurityRejected();
                    sendSimpleError(response, callback, sec, isSecure, HttpStatus.PAYLOAD_TOO_LARGE_413,
                            "Request body exceeds limit", Map.of());
                    return true;
                }

                // 5. Per-IP Lock-Free Token-Bucket Rate Limiter
                if (rateLimiter != null) {
                    TokenBucketRateLimiter.Decision decision = rateLimiter.tryConsume(clientIp);
                    if (!decision.allowed()) {
                        metrics.onRateLimited();
                        sendSimpleError(response, callback, sec, isSecure, HttpStatus.TOO_MANY_REQUESTS_429,
                                "Rate limit exceeded",
                                Map.of("Retry-After", String.valueOf(decision.retryAfterSeconds())));
                        return true;
                    }
                    response.getHeaders().put("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
                }

                final String normalizedPath = FastRouter.normalizePath(decodedPath);
                final boolean isGetOrHead = "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method);
                final String originHeader = request.getHeaders().get("Origin");
                final String resolvedCorsOrigin = sec.resolveCorsOrigin(originHeader);

                // 5a. CORS preflight (OPTIONS) & cross-origin response headers
                if (sec.isCorsEnabled() && originHeader != null && !originHeader.isBlank()) {
                    if ("OPTIONS".equalsIgnoreCase(method)) {
                        if (resolvedCorsOrigin == null) {
                            metrics.onSecurityRejected();
                            sendSimpleError(response, callback, sec, isSecure, HttpStatus.FORBIDDEN_403,
                                    "CORS origin not allowed", Map.of());
                            return true;
                        }
                        applySecurityHeaders(response, sec, isSecure);
                        applyCorsHeaders(response, sec, resolvedCorsOrigin, true);
                        response.setStatus(HttpStatus.NO_CONTENT_204);
                        response.getHeaders().put(HttpHeader.CONTENT_LENGTH, "0");
                        metrics.onRequestEnd(HttpStatus.NO_CONTENT_204, 0);
                        callback.succeeded();
                        return true;
                    }
                    if (resolvedCorsOrigin != null) {
                        applyCorsHeaders(response, sec, resolvedCorsOrigin, false);
                    }
                }

                // 5a-ii. Opt-in Double-Submit Cookie CSRF protection
                if (sec.isCsrfEnabled()) {
                    boolean isSafeMethod = isGetOrHead || "OPTIONS".equalsIgnoreCase(method);
                    String cookieToken = extractCookieFromHeader(request.getHeaders().get(HttpHeader.COOKIE), sec.getCsrfCookieName());
                    if (isSafeMethod) {
                        if (cookieToken == null || cookieToken.isBlank()) {
                            String freshToken = generateCsrfToken();
                            StringBuilder cookieVal = new StringBuilder();
                            cookieVal.append(sec.getCsrfCookieName()).append("=").append(freshToken)
                                    .append("; Path=/; SameSite=Lax");
                            if (isSecure) cookieVal.append("; Secure");
                            response.getHeaders().add(HttpHeader.SET_COOKIE, cookieVal.toString());
                            response.getHeaders().put(sec.getCsrfHeaderName(), freshToken);
                        }
                    } else if (!sec.isCsrfExempt(normalizedPath)) {
                        String headerToken = request.getHeaders().get(sec.getCsrfHeaderName());
                        if (cookieToken == null || cookieToken.isBlank()
                                || headerToken == null || headerToken.isBlank()
                                || !java.security.MessageDigest.isEqual(
                                        cookieToken.getBytes(StandardCharsets.UTF_8),
                                        headerToken.trim().getBytes(StandardCharsets.UTF_8))) {
                            metrics.onSecurityRejected();
                            sendSimpleError(response, callback, sec, isSecure, HttpStatus.FORBIDDEN_403,
                                    "Invalid or missing CSRF token", Map.of());
                            return true;
                        }
                    }
                }

                // 5b. Native RFC 6455 WebSocket upgrade on mounted AloftTransport endpoints
                if ("GET".equalsIgnoreCase(method) && !wsMounts.isEmpty()) {
                    String upgradeHdr = request.getHeaders().get(HttpHeader.UPGRADE);
                    if (upgradeHdr != null && "websocket".equalsIgnoreCase(upgradeHdr.trim())) {
                        WsMount wsMount = wsMounts.get(normalizedPath);
                        if (wsMount != null) {
                            return handleWebSocketUpgrade(request, response, callback, wsMount);
                        }
                    }
                }

                // 6. Fast-path in-memory response cache for GET/HEAD
                if (isGetOrHead && config.getResponseCacheMaxEntries() > 0) {
                    String cacheKey = buildCacheKey(normalizedPath, request.getHttpURI().getQuery());
                    FastResponseCache.CachedEntry cached = responseCache.get(cacheKey);
                    if (cached != null) {
                        metrics.onCacheHit();
                        serveCached(request, response, callback, sec, isSecure, "HEAD".equalsIgnoreCase(method), cached);
                        return true;
                    }
                }

                // 7. Route dispatch (O(1) exact or segment trie)
                FastRouter.MatchResult match = router.match(method, normalizedPath);
                if (match.status() == FastRouter.MatchResult.Status.NOT_FOUND) {
                    sendSimpleError(response, callback, sec, isSecure, HttpStatus.NOT_FOUND_404, "Not found", Map.of());
                    return true;
                }
                if (match.status() == FastRouter.MatchResult.Status.METHOD_NOT_ALLOWED) {
                    sendSimpleError(response, callback, sec, isSecure, HttpStatus.METHOD_NOT_ALLOWED_405,
                            "Method not allowed",
                            Map.of("Allow", String.join(", ", match.allowedMethods())));
                    return true;
                }

                AloftHttpRequest aloftReq = new AloftHttpRequest(
                        request, method, normalizedPath, rawUri, clientIp, isSecure, sec.getMaxBodyBytes());
                aloftReq.setPathParams(match.params());
                AloftHttpResponse aloftRes = new AloftHttpResponse();

                match.handler().handle(aloftReq, aloftRes);

                // 8. Cache population if handler opted in
                if (isGetOrHead && aloftRes.isCacheable() && aloftRes.status() == 200) {
                    String key = aloftRes.cacheKey() != null
                            ? aloftRes.cacheKey()
                            : buildCacheKey(normalizedPath, request.getHttpURI().getQuery());
                    FastResponseCache.CachedEntry entry = responseCache.put(
                            key, aloftRes.status(), aloftRes.contentType(), aloftRes.headers(), aloftRes.body(), aloftRes.etag());
                    if (entry != null) {
                        serveCached(request, response, callback, sec, isSecure, "HEAD".equalsIgnoreCase(method), entry);
                        return true;
                    }
                }

                // 9. Standard response flush (with optional on-the-fly GZIP & ETag 304)
                serveDynamic(aloftReq, aloftRes, response, callback, sec, isSecure, "HEAD".equalsIgnoreCase(method));
                return true;

            } catch (AloftHttpRequest.PayloadTooLargeException tooLarge) {
                metrics.onSecurityRejected();
                sendSimpleError(response, callback, sec, isSecure, HttpStatus.PAYLOAD_TOO_LARGE_413,
                        tooLarge.getMessage(), Map.of());
                return true;
            } catch (Throwable error) {
                sendSimpleError(response, callback, sec, isSecure, HttpStatus.INTERNAL_SERVER_ERROR_500,
                        "Internal server error", Map.of());
                return true;
            }
        }

        private boolean handleWebSocketUpgrade(Request request, Response response, Callback callback, WsMount mount) {
            String wsKey = request.getHeaders().get("Sec-WebSocket-Key");
            if (wsKey == null || wsKey.isBlank()) {
                response.setStatus(HttpStatus.BAD_REQUEST_400);
                callback.succeeded();
                return true;
            }
            String accept = AloftWebSocketConnection.computeAcceptKey(wsKey);

            // Resolve Aloft session & userId from Cookie header (or ?session= query fallback)
            String sessionId = extractCookieFromHeader(request.getHeaders().get(HttpHeader.COOKIE), AloftSessionManager.SESSION_COOKIE);
            String userId = null;
            if (mount.sessionManager() != null) {
                AloftSessionManager.AloftSession sess = sessionId != null ? mount.sessionManager().getById(sessionId) : null;
                if (sess != null) {
                    sessionId = sess.getId();
                    if (sess.getUserId() != null) userId = String.valueOf(sess.getUserId());
                }
            }

            EndPoint endPoint = request.getConnectionMetaData().getConnection().getEndPoint();
            AloftWebSocketConnection wsConn = new AloftWebSocketConnection(
                    endPoint,
                    server.getThreadPool(),
                    sessionId,
                    userId,
                    mount.transport()
            );
            request.setAttribute(HttpStream.UPGRADE_CONNECTION_ATTRIBUTE, wsConn);
            response.setStatus(HttpStatus.SWITCHING_PROTOCOLS_101);
            response.getHeaders().put(HttpHeader.UPGRADE, "websocket");
            response.getHeaders().put(HttpHeader.CONNECTION, "Upgrade");
            response.getHeaders().put("Sec-WebSocket-Accept", accept);
            callback.succeeded();
            return true;
        }

        private String extractCookieFromHeader(String cookieHeader, String name) {
            if (cookieHeader == null || cookieHeader.isBlank() || name == null) return null;
            for (String part : cookieHeader.split(";")) {
                String trimmed = part.trim();
                int eq = trimmed.indexOf('=');
                if (eq > 0 && trimmed.substring(0, eq).trim().equals(name)) {
                    return trimmed.substring(eq + 1).trim();
                }
            }
            return null;
        }
    }

    private void serveCached(Request req, Response res, Callback callback, AloftSecurityPolicy sec,
                             boolean isSecure, boolean isHead, FastResponseCache.CachedEntry entry) {
        applySecurityHeaders(res, sec, isSecure);
        entry.headers().forEach((k, v) -> res.getHeaders().put(k, v));
        res.getHeaders().put(HttpHeader.ETAG, entry.etag());
        res.getHeaders().put(HttpHeader.VARY, "Accept-Encoding");

        String ifNoneMatch = req.getHeaders().get(HttpHeader.IF_NONE_MATCH);
        if (etagMatches(ifNoneMatch, entry.etag())) {
            res.setStatus(HttpStatus.NOT_MODIFIED_304);
            res.getHeaders().put(HttpHeader.CONTENT_LENGTH, "0");
            metrics.onRequestEnd(HttpStatus.NOT_MODIFIED_304, 0);
            callback.succeeded();
            return;
        }

        boolean useGzip = entry.gzipBytes() != null && acceptsGzip(req);
        byte[] payload = useGzip ? entry.gzipBytes() : entry.rawBytes();

        res.setStatus(entry.status());
        if (entry.contentType() != null) {
            res.getHeaders().put(HttpHeader.CONTENT_TYPE, entry.contentType());
        }
        if (useGzip) {
            res.getHeaders().put(HttpHeader.CONTENT_ENCODING, "gzip");
            metrics.onGzipResponse();
        }
        res.getHeaders().put(HttpHeader.CONTENT_LENGTH, String.valueOf(payload.length));

        if (isHead || payload.length == 0) {
            metrics.onRequestEnd(entry.status(), 0);
            callback.succeeded();
            return;
        }
        metrics.onRequestEnd(entry.status(), payload.length);
        res.write(true, ByteBuffer.wrap(payload), callback);
    }

    private void serveDynamic(AloftHttpRequest req, AloftHttpResponse aloftRes, Response res,
                              Callback callback, AloftSecurityPolicy sec, boolean isSecure, boolean isHead) {
        applySecurityHeaders(res, sec, isSecure);
        aloftRes.headers().forEach((k, v) -> res.getHeaders().put(k, v));

        byte[] raw = aloftRes.body();
        String etag = aloftRes.etag();
        if (etag != null && !etag.isBlank()) {
            res.getHeaders().put(HttpHeader.ETAG, etag);
            String ifNoneMatch = req.header("If-None-Match");
            if (etagMatches(ifNoneMatch, etag)) {
                res.setStatus(HttpStatus.NOT_MODIFIED_304);
                res.getHeaders().put(HttpHeader.CONTENT_LENGTH, "0");
                metrics.onRequestEnd(HttpStatus.NOT_MODIFIED_304, 0);
                callback.succeeded();
                return;
            }
        }

        byte[] payload = raw;
        boolean compressed = false;
        if (config.isGzipEnabled() && raw.length >= config.getGzipMinBytes()
                && req.acceptsGzip() && FastResponseCache.isCompressible(aloftRes.contentType())) {
            byte[] gz = FastResponseCache.gzip(raw);
            if (gz != null && gz.length < raw.length) {
                payload = gz;
                compressed = true;
            }
        }

        res.setStatus(aloftRes.status());
        if (aloftRes.contentType() != null) {
            res.getHeaders().put(HttpHeader.CONTENT_TYPE, aloftRes.contentType());
        }
        if (compressed) {
            res.getHeaders().put(HttpHeader.CONTENT_ENCODING, "gzip");
            res.getHeaders().put(HttpHeader.VARY, "Accept-Encoding");
            metrics.onGzipResponse();
        }
        res.getHeaders().put(HttpHeader.CONTENT_LENGTH, String.valueOf(payload.length));

        if (isHead || payload.length == 0) {
            metrics.onRequestEnd(aloftRes.status(), 0);
            callback.succeeded();
            return;
        }
        metrics.onRequestEnd(aloftRes.status(), payload.length);
        res.write(true, ByteBuffer.wrap(payload), callback);
    }

    private void sendSimpleError(Response res, Callback callback, AloftSecurityPolicy sec, boolean isSecure,
                                 int status, String message, Map<String, String> extraHeaders) {
        applySecurityHeaders(res, sec, isSecure);
        extraHeaders.forEach((k, v) -> res.getHeaders().put(k, v));
        byte[] payload = ("{\"error\":\"" + escapeJson(message) + "\",\"status\":" + status + "}")
                .getBytes(StandardCharsets.UTF_8);
        res.setStatus(status);
        res.getHeaders().put(HttpHeader.CONTENT_TYPE, "application/json; charset=utf-8");
        res.getHeaders().put(HttpHeader.CONTENT_LENGTH, String.valueOf(payload.length));
        metrics.onRequestEnd(status, payload.length);
        res.write(true, ByteBuffer.wrap(payload), callback);
    }

    private static final java.security.SecureRandom CSRF_RNG = new java.security.SecureRandom();

    private static String generateCsrfToken() {
        byte[] buf = new byte[32];
        CSRF_RNG.nextBytes(buf);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
    }

    private static void applyCorsHeaders(Response res, AloftSecurityPolicy sec, String allowOrigin, boolean isPreflight) {
        var headers = res.getHeaders();
        headers.put("Access-Control-Allow-Origin", allowOrigin);
        if (!"*".equals(allowOrigin)) {
            headers.add(HttpHeader.VARY, "Origin");
        }
        if (sec.isCorsAllowCredentials()) {
            headers.put("Access-Control-Allow-Credentials", "true");
        }
        if (!sec.getCorsExposedHeaders().isEmpty()) {
            headers.put("Access-Control-Expose-Headers", String.join(", ", sec.getCorsExposedHeaders()));
        }
        if (isPreflight) {
            headers.put("Access-Control-Allow-Methods", String.join(", ", sec.getCorsAllowedMethods()));
            headers.put("Access-Control-Allow-Headers", String.join(", ", sec.getCorsAllowedHeaders()));
            if (sec.getCorsMaxAgeSeconds() > 0) {
                headers.put("Access-Control-Max-Age", String.valueOf(sec.getCorsMaxAgeSeconds()));
            }
        }
    }

    private static void applySecurityHeaders(Response res, AloftSecurityPolicy sec, boolean isSecure) {
        var headers = res.getHeaders();
        headers.put("X-Content-Type-Options", "nosniff");
        if (!__.empty(sec.getFrameOptions())) headers.put("X-Frame-Options", sec.getFrameOptions());
        if (!__.empty(sec.getReferrerPolicy())) headers.put("Referrer-Policy", sec.getReferrerPolicy());
        if (!__.empty(sec.getPermissionsPolicy())) headers.put("Permissions-Policy", sec.getPermissionsPolicy());
        if (!__.empty(sec.getCrossOriginOpenerPolicy())) headers.put("Cross-Origin-Opener-Policy", sec.getCrossOriginOpenerPolicy());
        if (!__.empty(sec.getContentSecurityPolicy())) headers.put("Content-Security-Policy", sec.getContentSecurityPolicy());
        if (isSecure && sec.isHstsEnabled()) {
            headers.put("Strict-Transport-Security", sec.hstsHeaderValue());
        }
        sec.getExtraHeaders().forEach(headers::put);
    }

    private static String extractClientIp(Request request, AloftSecurityPolicy sec) {
        String remote = Request.getRemoteAddr(request);
        if (sec.isTrustProxyHeaders() && remote != null && sec.getTrustedProxies().contains(remote)) {
            String xff = request.getHeaders().get("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) {
                int comma = xff.indexOf(',');
                String first = (comma >= 0 ? xff.substring(0, comma) : xff).trim();
                if (!first.isEmpty()) return first;
            }
        }
        return remote == null ? "unknown" : remote;
    }

    private static boolean acceptsGzip(Request req) {
        HttpField ae = req.getHeaders().getField(HttpHeader.ACCEPT_ENCODING);
        return ae != null && ae.getValue() != null && ae.getValue().toLowerCase(Locale.ROOT).contains("gzip");
    }

    private static boolean etagMatches(String ifNoneMatch, String etag) {
        if (ifNoneMatch == null || ifNoneMatch.isBlank() || etag == null) return false;
        if ("*".equals(ifNoneMatch.trim())) return true;
        for (String candidate : ifNoneMatch.split(",")) {
            String trimmed = candidate.trim();
            if (trimmed.equals(etag) || trimmed.equals("W/" + etag)) return true;
        }
        return false;
    }

    private static String buildCacheKey(String normalizedPath, String query) {
        return (query == null || query.isEmpty()) ? normalizedPath : normalizedPath + "?" + query;
    }

    private static String stripPort(String hostHeader) {
        if (hostHeader == null || hostHeader.isBlank()) return hostHeader;
        String h = hostHeader.trim();
        if (h.startsWith("[")) {
            int close = h.indexOf(']');
            return close >= 0 ? h.substring(0, close + 1) : h;
        }
        int colon = h.indexOf(':');
        return colon >= 0 ? h.substring(0, colon) : h;
    }

    private static String escapeJson(String input) {
        if (input == null) return "";
        return input.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
