package io.extendedweb.aloft.server.base.http.engine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Security policy applied to every HTTP/HTTPS request and response handled by {@link AloftHttpServer}.
 * Includes method allowlisting, path-traversal protection, body limits, rate limiting, security headers,
 * configurable CORS (with automatic {@code OPTIONS} preflight handling), and opt-in double-submit CSRF protection.
 */
public final class AloftSecurityPolicy {

    public static final Set<String> DEFAULT_ALLOWED_METHODS = Set.of(
            "GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"
    );

    public static final Set<String> DEFAULT_CORS_HEADERS = Set.of(
            "Content-Type", "Authorization", "X-Requested-With", "X-Aloft-CSRF-Token"
    );

    public static final Set<String> DEFAULT_CSRF_EXEMPT = Set.of(
            "/health", "/__aloft/hmr"
    );

    private final Set<String> allowedMethods;
    private final int maxUriLength;
    private final long maxBodyBytes;
    private final boolean rateLimitEnabled;
    private final int rateLimitRequestsPerWindow;
    private final long rateLimitWindowMillis;
    private final int rateLimitMaxTrackedIps;
    private final boolean trustProxyHeaders;
    private final Set<String> trustedProxies;
    private final boolean hstsEnabled;
    private final long hstsMaxAgeSeconds;
    private final boolean hstsIncludeSubDomains;
    private final String frameOptions;
    private final String referrerPolicy;
    private final String permissionsPolicy;
    private final String contentSecurityPolicy;
    private final String crossOriginOpenerPolicy;
    private final Map<String, String> extraHeaders;

    // CORS configuration
    private final boolean corsEnabled;
    private final Set<String> corsAllowedOrigins;
    private final Set<String> corsAllowedMethods;
    private final Set<String> corsAllowedHeaders;
    private final Set<String> corsExposedHeaders;
    private final boolean corsAllowCredentials;
    private final long corsMaxAgeSeconds;

    // Double-submit cookie CSRF configuration
    private final boolean csrfEnabled;
    private final String csrfCookieName;
    private final String csrfHeaderName;
    private final Set<String> csrfExemptPaths;

    private AloftSecurityPolicy(Builder b) {
        this.allowedMethods = Set.copyOf(b.allowedMethods);
        this.maxUriLength = b.maxUriLength;
        this.maxBodyBytes = b.maxBodyBytes;
        this.rateLimitEnabled = b.rateLimitEnabled;
        this.rateLimitRequestsPerWindow = b.rateLimitRequestsPerWindow;
        this.rateLimitWindowMillis = b.rateLimitWindowMillis;
        this.rateLimitMaxTrackedIps = b.rateLimitMaxTrackedIps;
        this.trustProxyHeaders = b.trustProxyHeaders;
        this.trustedProxies = Set.copyOf(b.trustedProxies);
        this.hstsEnabled = b.hstsEnabled;
        this.hstsMaxAgeSeconds = b.hstsMaxAgeSeconds;
        this.hstsIncludeSubDomains = b.hstsIncludeSubDomains;
        this.frameOptions = b.frameOptions;
        this.referrerPolicy = b.referrerPolicy;
        this.permissionsPolicy = b.permissionsPolicy;
        this.contentSecurityPolicy = b.contentSecurityPolicy;
        this.crossOriginOpenerPolicy = b.crossOriginOpenerPolicy;
        this.extraHeaders = Collections.unmodifiableMap(new LinkedHashMap<>(b.extraHeaders));
        this.corsEnabled = b.corsEnabled;
        this.corsAllowedOrigins = Collections.unmodifiableSet(new LinkedHashSet<>(b.corsAllowedOrigins));
        this.corsAllowedMethods = Collections.unmodifiableSet(new LinkedHashSet<>(b.corsAllowedMethods));
        this.corsAllowedHeaders = Collections.unmodifiableSet(new LinkedHashSet<>(b.corsAllowedHeaders));
        this.corsExposedHeaders = Collections.unmodifiableSet(new LinkedHashSet<>(b.corsExposedHeaders));
        this.corsAllowCredentials = b.corsAllowCredentials;
        this.corsMaxAgeSeconds = b.corsMaxAgeSeconds;
        this.csrfEnabled = b.csrfEnabled;
        this.csrfCookieName = b.csrfCookieName;
        this.csrfHeaderName = b.csrfHeaderName;
        this.csrfExemptPaths = Collections.unmodifiableSet(new LinkedHashSet<>(b.csrfExemptPaths));
    }

    public static AloftSecurityPolicy defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean isMethodAllowed(String method) {
        return method != null && allowedMethods.contains(method.toUpperCase(Locale.ROOT));
    }

    /**
     * Resolves the {@code Access-Control-Allow-Origin} header value for {@code requestOrigin},
     * or {@code null} if CORS is disabled or the origin is not allowlisted.
     */
    public String resolveCorsOrigin(String requestOrigin) {
        if (!corsEnabled || requestOrigin == null || requestOrigin.isBlank()) return null;
        String trimmed = requestOrigin.trim();
        if (corsAllowedOrigins.contains("*")) {
            return corsAllowCredentials ? trimmed : "*";
        }
        if (corsAllowedOrigins.contains(trimmed)) {
            return trimmed;
        }
        return null;
    }

    public boolean isCsrfExempt(String path) {
        if (path == null) return false;
        for (String p : csrfExemptPaths) {
            if (p.endsWith("*")) {
                String prefix = p.substring(0, p.length() - 1);
                if (path.startsWith(prefix)) return true;
            } else if (p.equals(path)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Validates a raw request path/URI against traversal, null-byte, backslash, and control-character attacks.
     *
     * @return null if safe, or a short reason string if rejected.
     */
    public String validateRawUri(String rawUri, String decodedPath) {
        if (rawUri == null || rawUri.isEmpty()) return "Empty request URI";
        if (rawUri.length() > maxUriLength) return "URI exceeds maximum allowed length";
        for (int i = 0; i < rawUri.length(); i++) {
            char c = rawUri.charAt(i);
            if (c < 0x20 || c == 0x7F) return "Control character in request URI";
            if (c == '\\') return "Backslash not permitted in request URI";
        }
        String lowerRaw = rawUri.toLowerCase(Locale.ROOT);
        if (lowerRaw.contains("%00") || lowerRaw.contains("%5c") || lowerRaw.contains("%2e%2e")
                || lowerRaw.contains("%252e") || lowerRaw.contains("..")) {
            return "Path traversal or null byte sequence detected";
        }
        if (decodedPath != null) {
            if (decodedPath.indexOf('\0') >= 0 || decodedPath.indexOf('\\') >= 0) {
                return "Illegal character in decoded path";
            }
            if (decodedPath.contains("/../") || decodedPath.endsWith("/..") || decodedPath.equals("..")) {
                return "Path traversal sequence detected";
            }
        }
        return null;
    }

    public String hstsHeaderValue() {
        return "max-age=" + hstsMaxAgeSeconds + (hstsIncludeSubDomains ? "; includeSubDomains" : "");
    }

    public Set<String> getAllowedMethods() { return allowedMethods; }
    public int getMaxUriLength() { return maxUriLength; }
    public long getMaxBodyBytes() { return maxBodyBytes; }
    public boolean isRateLimitEnabled() { return rateLimitEnabled; }
    public int getRateLimitRequestsPerWindow() { return rateLimitRequestsPerWindow; }
    public long getRateLimitWindowMillis() { return rateLimitWindowMillis; }
    public int getRateLimitMaxTrackedIps() { return rateLimitMaxTrackedIps; }
    public boolean isTrustProxyHeaders() { return trustProxyHeaders; }
    public Set<String> getTrustedProxies() { return trustedProxies; }
    public boolean isHstsEnabled() { return hstsEnabled; }
    public String getFrameOptions() { return frameOptions; }
    public String getReferrerPolicy() { return referrerPolicy; }
    public String getPermissionsPolicy() { return permissionsPolicy; }
    public String getContentSecurityPolicy() { return contentSecurityPolicy; }
    public String getCrossOriginOpenerPolicy() { return crossOriginOpenerPolicy; }
    public Map<String, String> getExtraHeaders() { return extraHeaders; }

    public boolean isCorsEnabled() { return corsEnabled; }
    public Set<String> getCorsAllowedOrigins() { return corsAllowedOrigins; }
    public Set<String> getCorsAllowedMethods() { return corsAllowedMethods; }
    public Set<String> getCorsAllowedHeaders() { return corsAllowedHeaders; }
    public Set<String> getCorsExposedHeaders() { return corsExposedHeaders; }
    public boolean isCorsAllowCredentials() { return corsAllowCredentials; }
    public long getCorsMaxAgeSeconds() { return corsMaxAgeSeconds; }

    public boolean isCsrfEnabled() { return csrfEnabled; }
    public String getCsrfCookieName() { return csrfCookieName; }
    public String getCsrfHeaderName() { return csrfHeaderName; }
    public Set<String> getCsrfExemptPaths() { return csrfExemptPaths; }

    public static final class Builder {
        private Set<String> allowedMethods = DEFAULT_ALLOWED_METHODS;
        private int maxUriLength = 4096;
        private long maxBodyBytes = 4L * 1024L * 1024L;
        private boolean rateLimitEnabled = true;
        private int rateLimitRequestsPerWindow = 600;
        private long rateLimitWindowMillis = 60_000L;
        private int rateLimitMaxTrackedIps = 65_536;
        private boolean trustProxyHeaders = false;
        private Set<String> trustedProxies = Set.of("127.0.0.1", "::1");
        private boolean hstsEnabled = true;
        private long hstsMaxAgeSeconds = 31_536_000L;
        private boolean hstsIncludeSubDomains = true;
        private String frameOptions = "DENY";
        private String referrerPolicy = "strict-origin-when-cross-origin";
        private String permissionsPolicy = "geolocation=(), microphone=(), camera=()";
        private String contentSecurityPolicy = "default-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'";
        private String crossOriginOpenerPolicy = "same-origin";
        private final Map<String, String> extraHeaders = new LinkedHashMap<>();

        private boolean corsEnabled = false;
        private Set<String> corsAllowedOrigins = Set.of();
        private Set<String> corsAllowedMethods = DEFAULT_ALLOWED_METHODS;
        private Set<String> corsAllowedHeaders = DEFAULT_CORS_HEADERS;
        private Set<String> corsExposedHeaders = Set.of();
        private boolean corsAllowCredentials = false;
        private long corsMaxAgeSeconds = 600L;

        private boolean csrfEnabled = false;
        private String csrfCookieName = "aloft_csrf";
        private String csrfHeaderName = "X-Aloft-CSRF-Token";
        private Set<String> csrfExemptPaths = DEFAULT_CSRF_EXEMPT;

        public Builder allowedMethods(Set<String> methods) {
            this.allowedMethods = methods;
            return this;
        }

        public Builder maxUriLength(int maxUriLength) {
            if (maxUriLength < 64) throw new IllegalArgumentException("maxUriLength must be >= 64");
            this.maxUriLength = maxUriLength;
            return this;
        }

        public Builder maxBodyBytes(long maxBodyBytes) {
            if (maxBodyBytes < 0) throw new IllegalArgumentException("maxBodyBytes must be >= 0");
            this.maxBodyBytes = maxBodyBytes;
            return this;
        }

        public Builder rateLimit(boolean enabled, int requestsPerWindow, long windowMillis) {
            this.rateLimitEnabled = enabled;
            this.rateLimitRequestsPerWindow = Math.max(1, requestsPerWindow);
            this.rateLimitWindowMillis = Math.max(100L, windowMillis);
            return this;
        }

        public Builder disableRateLimit() {
            this.rateLimitEnabled = false;
            return this;
        }

        public Builder rateLimitMaxTrackedIps(int maxIps) {
            this.rateLimitMaxTrackedIps = Math.max(128, maxIps);
            return this;
        }

        public Builder trustProxyHeaders(boolean trust, Set<String> trustedProxies) {
            this.trustProxyHeaders = trust;
            if (trustedProxies != null) this.trustedProxies = trustedProxies;
            return this;
        }

        public Builder hsts(boolean enabled, long maxAgeSeconds, boolean includeSubDomains) {
            this.hstsEnabled = enabled;
            this.hstsMaxAgeSeconds = Math.max(0L, maxAgeSeconds);
            this.hstsIncludeSubDomains = includeSubDomains;
            return this;
        }

        public Builder frameOptions(String frameOptions) {
            this.frameOptions = frameOptions;
            return this;
        }

        public Builder referrerPolicy(String referrerPolicy) {
            this.referrerPolicy = referrerPolicy;
            return this;
        }

        public Builder permissionsPolicy(String permissionsPolicy) {
            this.permissionsPolicy = permissionsPolicy;
            return this;
        }

        public Builder contentSecurityPolicy(String csp) {
            this.contentSecurityPolicy = csp;
            return this;
        }

        public Builder crossOriginOpenerPolicy(String coop) {
            this.crossOriginOpenerPolicy = coop;
            return this;
        }

        public Builder addHeader(String name, String value) {
            if (name != null && !name.isBlank() && value != null) {
                this.extraHeaders.put(name.trim(), value);
            }
            return this;
        }

        public Builder cors(boolean enabled, Set<String> allowedOrigins) {
            this.corsEnabled = enabled;
            if (allowedOrigins != null) this.corsAllowedOrigins = allowedOrigins;
            return this;
        }

        public Builder cors(
                boolean enabled,
                Set<String> allowedOrigins,
                Set<String> allowedMethods,
                Set<String> allowedHeaders,
                boolean allowCredentials,
                long maxAgeSeconds
        ) {
            this.corsEnabled = enabled;
            if (allowedOrigins != null) this.corsAllowedOrigins = allowedOrigins;
            if (allowedMethods != null && !allowedMethods.isEmpty()) this.corsAllowedMethods = allowedMethods;
            if (allowedHeaders != null && !allowedHeaders.isEmpty()) this.corsAllowedHeaders = allowedHeaders;
            this.corsAllowCredentials = allowCredentials;
            this.corsMaxAgeSeconds = Math.max(0L, maxAgeSeconds);
            return this;
        }

        public Builder corsExposedHeaders(Set<String> exposedHeaders) {
            if (exposedHeaders != null) this.corsExposedHeaders = exposedHeaders;
            return this;
        }

        public Builder csrf(boolean enabled) {
            this.csrfEnabled = enabled;
            return this;
        }

        public Builder csrf(boolean enabled, String cookieName, String headerName, Set<String> exemptPaths) {
            this.csrfEnabled = enabled;
            if (cookieName != null && !cookieName.isBlank()) this.csrfCookieName = cookieName.trim();
            if (headerName != null && !headerName.isBlank()) this.csrfHeaderName = headerName.trim();
            if (exemptPaths != null) this.csrfExemptPaths = exemptPaths;
            return this;
        }

        public AloftSecurityPolicy build() {
            return new AloftSecurityPolicy(this);
        }
    }
}
