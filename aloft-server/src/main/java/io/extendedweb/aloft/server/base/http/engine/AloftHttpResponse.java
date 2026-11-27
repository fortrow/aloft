package io.extendedweb.aloft.server.base.http.engine;

import com.fortrow.jflux.output.json.JSON;
import org.json.simple.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Mutable HTTP response builder populated by an {@link AloftHttpHandler} and flushed with zero extra copies.
 */
public final class AloftHttpResponse {

    private int status = 200;
    private String contentType = "text/plain; charset=utf-8";
    private byte[] body = new byte[0];
    private final Map<String, String> headers = new LinkedHashMap<>();
    private boolean cacheable = false;
    private String cacheKey = null;
    private String etag = null;

    public AloftHttpResponse status(int status) {
        this.status = status;
        return this;
    }

    public AloftHttpResponse contentType(String contentType) {
        this.contentType = contentType;
        return this;
    }

    public AloftHttpResponse header(String name, String value) {
        if (name == null || value == null) return this;
        if (containsCrLf(name) || containsCrLf(value)) {
            throw new IllegalArgumentException("Header name/value must not contain CR or LF");
        }
        headers.put(name, value);
        return this;
    }

    public AloftHttpResponse redirect(String location) {
        return redirect(location, 302);
    }

    public AloftHttpResponse redirect(String location, int statusCode) {
        this.status = statusCode;
        header("Location", location == null ? "/" : location);
        this.body = new byte[0];
        return this;
    }

    public AloftHttpResponse cookie(String name, String value, int maxAgeSeconds, boolean httpOnly, boolean secure) {
        if (name == null || name.isBlank()) return this;
        StringBuilder sb = new StringBuilder();
        sb.append(name).append("=").append(value == null ? "" : value);
        sb.append("; Path=/; SameSite=Lax");
        if (maxAgeSeconds >= 0) sb.append("; Max-Age=").append(maxAgeSeconds);
        if (httpOnly) sb.append("; HttpOnly");
        if (secure) sb.append("; Secure");
        header("Set-Cookie", sb.toString());
        return this;
    }

    public AloftHttpResponse text(String text) {
        this.contentType = "text/plain; charset=utf-8";
        this.body = text == null ? new byte[0] : text.getBytes(StandardCharsets.UTF_8);
        return this;
    }

    public AloftHttpResponse html(String html) {
        this.contentType = "text/html; charset=utf-8";
        this.body = html == null ? new byte[0] : html.getBytes(StandardCharsets.UTF_8);
        return this;
    }

    public AloftHttpResponse json(JSONObject jsonObject) {
        this.contentType = "application/json; charset=utf-8";
        this.body = (jsonObject == null ? "{}" : JSON.getString(jsonObject)).getBytes(StandardCharsets.UTF_8);
        return this;
    }

    public AloftHttpResponse json(String rawJson) {
        this.contentType = "application/json; charset=utf-8";
        this.body = (rawJson == null ? "{}" : rawJson).getBytes(StandardCharsets.UTF_8);
        return this;
    }

    public AloftHttpResponse bytes(byte[] bytes, String contentType) {
        this.contentType = contentType == null ? "application/octet-stream" : contentType;
        this.body = bytes == null ? new byte[0] : bytes;
        return this;
    }

    public AloftHttpResponse cacheable(String cacheKey) {
        this.cacheable = true;
        this.cacheKey = cacheKey;
        return this;
    }

    public AloftHttpResponse etag(String etag) {
        this.etag = etag;
        return this;
    }

    public int status() { return status; }
    public String contentType() { return contentType; }
    public byte[] body() { return body; }
    public Map<String, String> headers() { return headers; }
    public boolean isCacheable() { return cacheable; }
    public String cacheKey() { return cacheKey; }
    public String etag() { return etag; }

    private static boolean containsCrLf(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\r' || c == '\n') return true;
        }
        return false;
    }
}
