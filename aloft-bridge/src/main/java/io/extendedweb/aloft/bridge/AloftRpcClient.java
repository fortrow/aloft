package io.extendedweb.aloft.bridge;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure Java HTTP/HTTPS RPC client (compatible with both Android API 26+ and JDK 25 Desktop)
 * invoking Aloft {@code ::callable} and back-end {@code void update} endpoints.
 */
public final class AloftRpcClient {

    private String apiBaseUrl;

    public AloftRpcClient(String apiBaseUrl) {
        setApiBaseUrl(apiBaseUrl);
    }

    public String getApiBaseUrl() { return apiBaseUrl; }

    public void setApiBaseUrl(String apiBaseUrl) {
        String base = (apiBaseUrl == null || apiBaseUrl.isBlank()) ? "http://127.0.0.1:8080" : apiBaseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        this.apiBaseUrl = base;
    }

    @SuppressWarnings("unchecked")
    public Object call(String target, String fn, Object... args) throws IOException {
        String url = apiBaseUrl + "/__aloft/call/" + target + "/" + fn;
        String payload = AloftJson.stringify(Arrays.asList(args));
        String body = postJson(url, payload);
        Object parsed = AloftJson.parse(body);
        if (parsed instanceof Map<?, ?> map) {
            if (Boolean.FALSE.equals(map.get("ok"))) {
                throw new IOException("Aloft RPC error: " + map.get("error"));
            }
            return map.get("result");
        }
        return parsed;
    }

    @SuppressWarnings("unchecked")
    public void invokeBackendUpdate(String owner, String fn, List<Object> args, AloftDomRegistry dom, AloftReactiveState state) throws IOException {
        String url = apiBaseUrl + "/__aloft/update/" + owner + "/" + fn;
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("args", args != null ? args : List.of());
        req.put("dom", dom != null ? dom.toDomSnapshotMap() : Map.of());
        req.put("state", state != null ? state.toStateMap() : Map.of());

        String body = postJson(url, AloftJson.stringify(req));
        Object parsed = AloftJson.parse(body);
        if (parsed instanceof Map<?, ?> map) {
            if (Boolean.FALSE.equals(map.get("ok"))) {
                throw new IOException("Aloft backend update error: " + map.get("error"));
            }
            if (state != null && map.get("state") instanceof Map<?, ?> stPatch) {
                state.applyStatePatch((Map<String, Object>) stPatch);
            }
            if (dom != null && map.get("dom") instanceof Map<?, ?> domPatch) {
                dom.applyDomPatch((Map<String, Object>) domPatch);
            }
        }
    }

    private String postJson(String endpoint, String jsonBody) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10_000);
        conn.setReadTimeout(20_000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Accept", "application/json");
        byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(bytes);
        }
        int status = conn.getResponseCode();
        InputStream is = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8);
        }
    }
}
