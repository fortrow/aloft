package io.extendedweb.aloft.server.base.http;

import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.PublicServerConfig;
import io.extendedweb.aloft.server.base.http.engine.AloftHttpServer;
import io.extendedweb.aloft.server.base.http.engine.AloftSecurityPolicy;
import io.extendedweb.aloft.server.base.http.engine.AloftServerConfig;
import io.extendedweb.aloft.server.base.http.engine.FastRouter;

import java.io.File;

/**
 * Production HTTP/HTTPS web server for an Aloft project, powered by {@link AloftHttpServer}
 * (Jetty 12 Core + JDK 25 Virtual Threads + HTTP/2 + TLS 1.3).
 */
public class WebServer {

    private final AloftHttpServer server;

    public WebServer(int httpPort, int httpsPort, boolean localhostOnly, _AloftProject project) throws Exception {
        FastRouter router = new FastRouter();
        router.get("/health", (req, res) -> res.json("{\"status\":\"ok\"}"));

        AloftServerConfig.Builder builder = AloftServerConfig.builder()
                .localhostOnly(localhostOnly)
                .httpPort(httpPort)
                .http2Enabled(true)
                .virtualThreadsEnabled(true);

        if (project != null && project.getConfig() != null) {
            applyAppConfig(builder, project.getConfig(), httpsPort);
        } else if (httpsPort > 0) {
            builder.httpsPort(httpsPort).autoSelfSignedTls(true).redirectHttpToHttps(true);
        }

        this.server = new AloftHttpServer(builder.build(), router).start();
    }

    public WebServer(AloftServerConfig config, FastRouter router) throws Exception {
        this.server = new AloftHttpServer(config, router).start();
    }

    public AloftHttpServer engine() {
        return server;
    }

    public void stop() {
        try {
            if (server != null) server.stop();
        } catch (Exception ignored) { }
    }

    private static void applyAppConfig(AloftServerConfig.Builder builder, AppConfig appConfig, int httpsPortOverride) {
        PublicServerConfig pub = appConfig.getPublicServerConfig();
        if (pub == null) return;

        builder.http2Enabled(pub.isHttp2Enabled());
        builder.idleTimeout(java.time.Duration.ofMillis(pub.getIdleTimeoutMs()));
        AloftSecurityPolicy.Builder secBuilder = AloftSecurityPolicy.builder()
                .maxUriLength(pub.getMaxUriLength())
                .maxBodyBytes(pub.getMaxBodyBytes())
                .rateLimit(pub.getRateLimitPerMinute() > 0, Math.max(1, pub.getRateLimitPerMinute()), 60_000L);
        if (pub.isCorsEnabled()) {
            secBuilder.cors(true, pub.getCorsAllowedOrigins(), pub.getCorsAllowedMethods(),
                    pub.getCorsAllowedHeaders(), pub.isCorsAllowCredentials(), pub.getCorsMaxAgeSeconds());
        }
        if (pub.isCsrfEnabled()) {
            secBuilder.csrf(true, pub.getCsrfCookieName(), pub.getCsrfHeaderName(),
                    pub.getCsrfExemptPaths().isEmpty() ? null : pub.getCsrfExemptPaths());
        }
        builder.securityPolicy(secBuilder.build());

        int resolvedHttpsPort = httpsPortOverride > 0 ? httpsPortOverride : pub.getHttpsPort();
        if (pub.isHttpsEnabled() && resolvedHttpsPort > 0) {
            File cert = new File(pub.getCertificateFilepath());
            File key = new File(pub.getCertificateKeyFilepath());
            if (cert.isFile() && key.isFile()) {
                builder.httpsPort(resolvedHttpsPort)
                        .tls(key, cert)
                        .tlsHostname(pub.getPublicDomain())
                        .redirectHttpToHttps(pub.isRedirectHttpToHttps());
            }
        }
    }
}
