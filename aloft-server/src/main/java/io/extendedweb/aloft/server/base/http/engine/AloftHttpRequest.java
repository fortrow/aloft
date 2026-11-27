package io.extendedweb.aloft.server.base.http.engine;

import org.eclipse.jetty.http.HttpFields;
import org.eclipse.jetty.io.Content;
import org.eclipse.jetty.server.Request;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Transport-agnostic, size-bounded HTTP request facade exposed to Aloft handlers.
 */
public final class AloftHttpRequest {

    private final Request jettyRequest;
    private final String method;
    private final String path;
    private final String rawUri;
    private final String queryString;
    private final String clientIp;
    private final boolean secure;
    private final String protocol;
    private final long maxBodyBytes;
    private Map<String, String> pathParams = Collections.emptyMap();
    private Map<String, String> queryParams;
    private byte[] cachedBody;

    AloftHttpRequest(Request jettyRequest, String method, String path, String rawUri,
                     String clientIp, boolean secure, long maxBodyBytes) {
        this.jettyRequest = jettyRequest;
        this.method = method;
        this.path = path;
        this.rawUri = rawUri;
        this.queryString = jettyRequest.getHttpURI().getQuery();
        this.clientIp = clientIp;
        this.secure = secure;
        this.protocol = jettyRequest.getConnectionMetaData().getProtocol();
        this.maxBodyBytes = maxBodyBytes;
    }

    void setPathParams(Map<String, String> params) {
        this.pathParams = params == null ? Collections.emptyMap() : Collections.unmodifiableMap(params);
    }

    public String method() { return method; }
    public String path() { return path; }
    public String rawUri() { return rawUri; }
    public String queryString() { return queryString; }
    public String clientIp() { return clientIp; }
    public boolean isSecure() { return secure; }
    public String protocol() { return protocol; }

    public String header(String name) {
        return jettyRequest.getHeaders().get(name);
    }

    public HttpFields headers() {
        return jettyRequest.getHeaders();
    }

    public String cookie(String name) {
        if (name == null || name.isBlank()) return null;
        return cookies().get(name);
    }

    public Map<String, String> cookies() {
        String cookieHeader = header("Cookie");
        if (cookieHeader == null || cookieHeader.isBlank()) return Collections.emptyMap();
        Map<String, String> map = new LinkedHashMap<>();
        for (String part : cookieHeader.split(";")) {
            String trimmed = part.trim();
            int eq = trimmed.indexOf('=');
            if (eq > 0) {
                String k = trimmed.substring(0, eq).trim();
                String v = trimmed.substring(eq + 1).trim();
                try {
                    v = URLDecoder.decode(v, StandardCharsets.UTF_8);
                } catch (IllegalArgumentException ignored) { }
                map.put(k, v);
            }
        }
        return Collections.unmodifiableMap(map);
    }

    public boolean acceptsGzip() {
        String ae = header("Accept-Encoding");
        return ae != null && ae.toLowerCase(Locale.ROOT).contains("gzip");
    }

    public String pathParam(String name) {
        return pathParams.get(name);
    }

    public Map<String, String> pathParams() {
        return pathParams;
    }

    public String queryParam(String name) {
        return queryParams().get(name);
    }

    public Map<String, String> queryParams() {
        if (queryParams == null) {
            queryParams = parseQuery(queryString);
        }
        return queryParams;
    }

    /**
     * Reads the request body up to {@code maxBodyBytes}, throwing {@link PayloadTooLargeException}
     * if the body exceeds the configured limit.
     */
    public byte[] bodyBytes() throws IOException {
        if (cachedBody != null) return cachedBody;
        long declaredLength = jettyRequest.getLength();
        if (declaredLength > maxBodyBytes) {
            throw new PayloadTooLargeException("Request body exceeds maximum allowed size of " + maxBodyBytes + " bytes");
        }
        try (InputStream in = Content.Source.asInputStream(jettyRequest)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(declaredLength > 0 ? (int) Math.min(declaredLength, 65_536) : 512);
            byte[] buf = new byte[8192];
            long total = 0;
            int read;
            while ((read = in.read(buf)) != -1) {
                total += read;
                if (total > maxBodyBytes) {
                    throw new PayloadTooLargeException("Request body exceeds maximum allowed size of " + maxBodyBytes + " bytes");
                }
                out.write(buf, 0, read);
            }
            cachedBody = out.toByteArray();
            return cachedBody;
        }
    }

    public String bodyText() throws IOException {
        return new String(bodyBytes(), StandardCharsets.UTF_8);
    }

    private static Map<String, String> parseQuery(String query) {
        if (query == null || query.isEmpty()) return Collections.emptyMap();
        Map<String, String> map = new LinkedHashMap<>();
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? pair.substring(0, eq) : pair;
            String value = eq >= 0 ? pair.substring(eq + 1) : "";
            map.put(
                    URLDecoder.decode(key, StandardCharsets.UTF_8),
                    URLDecoder.decode(value, StandardCharsets.UTF_8)
            );
        }
        return Collections.unmodifiableMap(map);
    }

    public static final class PayloadTooLargeException extends IOException {
        public PayloadTooLargeException(String message) {
            super(message);
        }
    }
}
