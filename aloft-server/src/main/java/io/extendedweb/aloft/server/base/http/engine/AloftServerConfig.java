package io.extendedweb.aloft.server.base.http.engine;

import com.fortrow.jflux.ssl.SslCertKeyPair;
import com.fortrow.jflux.ssl.keystore.JavaKeyStore;

import javax.net.ssl.SSLContext;
import java.io.File;
import java.time.Duration;
import java.util.Objects;

/**
 * Immutable configuration for {@link AloftHttpServer}.
 */
public final class AloftServerConfig {

    private final String bindHost;
    private final int httpPort;
    private final int httpsPort;
    private final boolean httpEnabled;
    private final boolean httpsEnabled;
    private final boolean redirectHttpToHttps;
    private final boolean http2Enabled;
    private final boolean h2cEnabled;
    private final boolean virtualThreadsEnabled;
    private final boolean autoSelfSignedTls;
    private final boolean allowTls12Fallback;
    private final boolean needClientAuth;
    private final boolean wantClientAuth;
    private final SslCertKeyPair tlsCertKeyPair;
    private final JavaKeyStore javaKeyStore;
    private final SSLContext sslContext;
    private final String tlsHostname;
    private final Duration idleTimeout;
    private final int maxHeaderBytes;
    private final int acceptQueueSize;
    private final int outputBufferSize;
    private final boolean gzipEnabled;
    private final int gzipMinBytes;
    private final int responseCacheMaxEntries;
    private final long responseCacheMaxEntryBytes;
    private final AloftSecurityPolicy securityPolicy;

    private AloftServerConfig(Builder b) {
        this.bindHost = b.bindHost;
        this.httpPort = b.httpPort;
        this.httpsPort = b.httpsPort;
        this.httpEnabled = b.httpEnabled;
        this.httpsEnabled = b.httpsEnabled;
        this.redirectHttpToHttps = b.redirectHttpToHttps;
        this.http2Enabled = b.http2Enabled;
        this.h2cEnabled = b.h2cEnabled;
        this.virtualThreadsEnabled = b.virtualThreadsEnabled;
        this.autoSelfSignedTls = b.autoSelfSignedTls;
        this.allowTls12Fallback = b.allowTls12Fallback;
        this.needClientAuth = b.needClientAuth;
        this.wantClientAuth = b.wantClientAuth;
        this.tlsCertKeyPair = b.tlsCertKeyPair;
        this.javaKeyStore = b.javaKeyStore;
        this.sslContext = b.sslContext;
        this.tlsHostname = b.tlsHostname;
        this.idleTimeout = b.idleTimeout;
        this.maxHeaderBytes = b.maxHeaderBytes;
        this.acceptQueueSize = b.acceptQueueSize;
        this.outputBufferSize = b.outputBufferSize;
        this.gzipEnabled = b.gzipEnabled;
        this.gzipMinBytes = b.gzipMinBytes;
        this.responseCacheMaxEntries = b.responseCacheMaxEntries;
        this.responseCacheMaxEntryBytes = b.responseCacheMaxEntryBytes;
        this.securityPolicy = b.securityPolicy;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getBindHost() { return bindHost; }
    public int getHttpPort() { return httpPort; }
    public int getHttpsPort() { return httpsPort; }
    public boolean isHttpEnabled() { return httpEnabled; }
    public boolean isHttpsEnabled() { return httpsEnabled; }
    public boolean isRedirectHttpToHttps() { return redirectHttpToHttps; }
    public boolean isHttp2Enabled() { return http2Enabled; }
    public boolean isH2cEnabled() { return h2cEnabled; }
    public boolean isVirtualThreadsEnabled() { return virtualThreadsEnabled; }
    public boolean isAutoSelfSignedTls() { return autoSelfSignedTls; }
    public boolean isAllowTls12Fallback() { return allowTls12Fallback; }
    public boolean isNeedClientAuth() { return needClientAuth; }
    public boolean isWantClientAuth() { return wantClientAuth; }
    public SslCertKeyPair getTlsCertKeyPair() { return tlsCertKeyPair; }
    public JavaKeyStore getJavaKeyStore() { return javaKeyStore; }
    public SSLContext getSslContext() { return sslContext; }
    public String getTlsHostname() { return tlsHostname; }
    public Duration getIdleTimeout() { return idleTimeout; }
    public int getMaxHeaderBytes() { return maxHeaderBytes; }
    public int getAcceptQueueSize() { return acceptQueueSize; }
    public int getOutputBufferSize() { return outputBufferSize; }
    public boolean isGzipEnabled() { return gzipEnabled; }
    public int getGzipMinBytes() { return gzipMinBytes; }
    public int getResponseCacheMaxEntries() { return responseCacheMaxEntries; }
    public long getResponseCacheMaxEntryBytes() { return responseCacheMaxEntryBytes; }
    public AloftSecurityPolicy getSecurityPolicy() { return securityPolicy; }

    public static final class Builder {
        private String bindHost = "127.0.0.1";
        private int httpPort = 8080;
        private int httpsPort = -1;
        private boolean httpEnabled = true;
        private boolean httpsEnabled = false;
        private boolean redirectHttpToHttps = false;
        private boolean http2Enabled = true;
        private boolean h2cEnabled = true;
        private boolean virtualThreadsEnabled = true;
        private boolean autoSelfSignedTls = false;
        private boolean allowTls12Fallback = false;
        private boolean needClientAuth = false;
        private boolean wantClientAuth = false;
        private SslCertKeyPair tlsCertKeyPair;
        private JavaKeyStore javaKeyStore;
        private SSLContext sslContext;
        private String tlsHostname = "localhost";
        private Duration idleTimeout = Duration.ofSeconds(30);
        private int maxHeaderBytes = 8 * 1024;
        private int acceptQueueSize = 1024;
        private int outputBufferSize = 32 * 1024;
        private boolean gzipEnabled = true;
        private int gzipMinBytes = 1024;
        private int responseCacheMaxEntries = 512;
        private long responseCacheMaxEntryBytes = 2L * 1024L * 1024L;
        private AloftSecurityPolicy securityPolicy = AloftSecurityPolicy.defaults();

        public Builder bindHost(String host) {
            this.bindHost = (host == null || host.isBlank()) ? "0.0.0.0" : host.trim();
            return this;
        }

        public Builder localhostOnly(boolean localhostOnly) {
            this.bindHost = localhostOnly ? "127.0.0.1" : "0.0.0.0";
            return this;
        }

        public Builder httpPort(int port) {
            this.httpPort = port;
            this.httpEnabled = port >= 0;
            return this;
        }

        public Builder disableHttp() {
            this.httpEnabled = false;
            this.httpPort = -1;
            return this;
        }

        public Builder httpsPort(int port) {
            this.httpsPort = port;
            this.httpsEnabled = port >= 0;
            return this;
        }

        public Builder redirectHttpToHttps(boolean redirect) {
            this.redirectHttpToHttps = redirect;
            return this;
        }

        public Builder http2Enabled(boolean enabled) {
            this.http2Enabled = enabled;
            return this;
        }

        public Builder h2cEnabled(boolean enabled) {
            this.h2cEnabled = enabled;
            return this;
        }

        public Builder virtualThreadsEnabled(boolean enabled) {
            this.virtualThreadsEnabled = enabled;
            return this;
        }

        public Builder tls(File keyFile, File certFile) {
            this.tlsCertKeyPair = new SslCertKeyPair(keyFile, certFile);
            this.httpsEnabled = true;
            return this;
        }

        public Builder tls(SslCertKeyPair certKeyPair) {
            this.tlsCertKeyPair = Objects.requireNonNull(certKeyPair, "certKeyPair");
            this.httpsEnabled = true;
            return this;
        }

        public Builder tls(JavaKeyStore keyStore) {
            this.javaKeyStore = Objects.requireNonNull(keyStore, "keyStore");
            this.httpsEnabled = true;
            return this;
        }

        public Builder tls(SSLContext sslContext) {
            this.sslContext = Objects.requireNonNull(sslContext, "sslContext");
            this.httpsEnabled = true;
            return this;
        }

        public Builder autoSelfSignedTls(boolean enabled) {
            this.autoSelfSignedTls = enabled;
            if (enabled) this.httpsEnabled = true;
            return this;
        }

        public Builder tlsHostname(String hostname) {
            this.tlsHostname = (hostname == null || hostname.isBlank()) ? "localhost" : hostname.trim();
            return this;
        }

        public Builder allowTls12Fallback(boolean allow) {
            this.allowTls12Fallback = allow;
            return this;
        }

        public Builder clientAuth(boolean needClientAuth, boolean wantClientAuth) {
            this.needClientAuth = needClientAuth;
            this.wantClientAuth = wantClientAuth;
            return this;
        }

        public Builder idleTimeout(Duration idleTimeout) {
            this.idleTimeout = Objects.requireNonNull(idleTimeout, "idleTimeout");
            return this;
        }

        public Builder maxHeaderBytes(int maxHeaderBytes) {
            if (maxHeaderBytes < 1024) throw new IllegalArgumentException("maxHeaderBytes must be >= 1024");
            this.maxHeaderBytes = maxHeaderBytes;
            return this;
        }

        public Builder acceptQueueSize(int acceptQueueSize) {
            this.acceptQueueSize = Math.max(64, acceptQueueSize);
            return this;
        }

        public Builder outputBufferSize(int outputBufferSize) {
            this.outputBufferSize = Math.max(4096, outputBufferSize);
            return this;
        }

        public Builder gzip(boolean enabled, int minBytes) {
            this.gzipEnabled = enabled;
            this.gzipMinBytes = Math.max(64, minBytes);
            return this;
        }

        public Builder responseCache(int maxEntries, long maxEntryBytes) {
            this.responseCacheMaxEntries = Math.max(0, maxEntries);
            this.responseCacheMaxEntryBytes = Math.max(0, maxEntryBytes);
            return this;
        }

        public Builder securityPolicy(AloftSecurityPolicy policy) {
            this.securityPolicy = Objects.requireNonNull(policy, "securityPolicy");
            return this;
        }

        public AloftServerConfig build() {
            if (!httpEnabled && !httpsEnabled) {
                throw new IllegalStateException("At least one of HTTP or HTTPS must be enabled.");
            }
            if (httpsEnabled && httpsPort < 0) {
                this.httpsPort = 8443;
            }
            return new AloftServerConfig(this);
        }
    }
}
