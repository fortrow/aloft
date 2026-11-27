package io.extendedweb.aloft.lib.http.supporting;

import com.fortrow.jflux.output.json.JSON;
import com.sun.net.httpserver.HttpExchange;
import org.json.simple.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class Response {

    private final HttpExchange t;
    private final int code;
    private final byte[] payload;
    private final HeaderList headers = new HeaderList();

    public Response(HttpExchange t, String content, int code) {
        this.t = t;
        this.code = code;
        this.payload = content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8);
    }

    public Response(HttpExchange t, byte[] bytes, int code) {
        this.t = t;
        this.code = code;
        this.payload = bytes == null ? new byte[0] : bytes;
    }

    public Response(HttpExchange t, String[] content, int code) {
        this.t = t;
        this.code = code;
        this.payload = strFromArr(content).getBytes(StandardCharsets.UTF_8);
    }

    public Response(HttpExchange t, JSONObject content, int code) {
        this.t = t;
        this.code = code;
        String serialized = content == null ? "{}" : JSON.getString(content);
        this.payload = serialized.getBytes(StandardCharsets.UTF_8);
        addHeader("Content-Type", "application/json; charset=utf-8");
    }

    public boolean send() {
        try {
            headers.appendResponse(t.getResponseHeaders());
            boolean isHead = "HEAD".equalsIgnoreCase(t.getRequestMethod());
            if (isHead || payload.length == 0) {
                t.sendResponseHeaders(code, -1);
                t.close();
                return true;
            }
            t.sendResponseHeaders(code, payload.length);
            try (OutputStream os = t.getResponseBody()) {
                os.write(payload);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void addHeader(String key, String value) {
        headers.addHeader(new Header(key, value));
    }

    public void addHeader(String key, List<String> value) {
        headers.addHeader(new Header(key, value, value.size()));
    }

    private String strFromArr(String[] arr) {
        if (arr == null) return "";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < arr.length; i++) {
            builder.append(" [ ").append(i + 1).append(" ]   ").append(arr[i]).append("\n");
        }
        return builder.toString();
    }

}
