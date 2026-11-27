package io.extendedweb.aloft.lib.application.config;

import org.json.simple.JSONObject;

public class PublicServerConfig {

    private final String publicDomain;
    private final String contentRoot;
    private final boolean httpsEnabled;
    private final int httpPort;
    private final int httpsPort;
    private final String certificateFilepath;
    private final String certificateKeyFilepath;
    private final String certificateChainFilepath;
    private final boolean redirectHttpToHttps;
    private final boolean http2Enabled;
    private final int rateLimitPerMinute;
    private final long maxBodyBytes;
    private final int maxUriLength;
    private final long idleTimeoutMs;

    public PublicServerConfig(JSONObject json) {
        if (json == null) json = new JSONObject();
        this.publicDomain = str(json.get("public-domain"), "localhost");
        this.contentRoot = str(json.get("content-root"), "");
        this.httpsEnabled = bool(json.get("https"), false);
        JSONObject ports = obj(json.get("ports"));
        this.httpPort = integer(ports.get("http"), 80);
        this.httpsPort = integer(ports.get("https"), 443);
        JSONObject ssl = obj(json.get("ssl"));
        this.certificateFilepath = str(ssl.get("certificate-filepath"), "");
        this.certificateKeyFilepath = str(ssl.get("certificate-key-filepath"), "");
        this.certificateChainFilepath = str(ssl.get("certificate-chain-filepath"), "");
        this.redirectHttpToHttps = bool(json.get("redirect-http-to-https"), this.httpsEnabled);
        this.http2Enabled = bool(json.get("http2"), true);
        this.rateLimitPerMinute = integer(json.get("rate-limit-per-minute"), 600);
        this.maxBodyBytes = lng(json.get("max-body-bytes"), 4L * 1024L * 1024L);
        this.maxUriLength = integer(json.get("max-uri-length"), 4096);
        this.idleTimeoutMs = lng(json.get("idle-timeout-ms"), 30_000L);
    }

    public String getPublicDomain() { return publicDomain; }
    public String getContentRoot() { return contentRoot; }
    public boolean isHttpsEnabled() { return httpsEnabled; }
    public int getHttpPort() { return httpPort; }
    public int getHttpsPort() { return httpsPort; }
    public String getCertificateFilepath() { return certificateFilepath; }
    public String getCertificateKeyFilepath() { return certificateKeyFilepath; }
    public String getCertificateChainFilepath() { return certificateChainFilepath; }
    public boolean isRedirectHttpToHttps() { return redirectHttpToHttps; }
    public boolean isHttp2Enabled() { return http2Enabled; }
    public int getRateLimitPerMinute() { return rateLimitPerMinute; }
    public long getMaxBodyBytes() { return maxBodyBytes; }
    public int getMaxUriLength() { return maxUriLength; }
    public long getIdleTimeoutMs() { return idleTimeoutMs; }

    private static JSONObject obj(Object v) {
        return v instanceof JSONObject o ? o : new JSONObject();
    }

    private static String str(Object v, String fallback) {
        return v == null ? fallback : String.valueOf(v);
    }

    private static boolean bool(Object v, boolean fallback) {
        if (v instanceof Boolean b) return b;
        if (v instanceof String s) return Boolean.parseBoolean(s);
        return fallback;
    }

    private static int integer(Object v, int fallback) {
        if (v instanceof Number n) return n.intValue();
        if (v instanceof String s) {
            try { return Integer.parseInt(s); } catch (NumberFormatException ignored) { }
        }
        return fallback;
    }

    private static long lng(Object v, long fallback) {
        if (v instanceof Number n) return n.longValue();
        if (v instanceof String s) {
            try { return Long.parseLong(s); } catch (NumberFormatException ignored) { }
        }
        return fallback;
    }
}
