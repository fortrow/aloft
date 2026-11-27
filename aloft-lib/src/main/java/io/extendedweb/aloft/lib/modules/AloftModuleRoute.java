package io.extendedweb.aloft.lib.modules;

import java.util.*;

/**
 * Dynamic HTTP endpoint contributed by an {@link AloftModule} — ideal for serving verification
 * manifests (such as {@code /.well-known/apple-app-site-association} and
 * {@code /.well-known/assetlinks.json} for App Links), OAuth callbacks, webhook receivers, or
 * custom module APIs.
 */
public final class AloftModuleRoute {

    @FunctionalInterface
    public interface Handler {
        RouteResponse handle(RouteRequest request, AloftModuleContext context) throws Exception;
    }

    public record RouteRequest(
            String method,
            String path,
            Map<String, String> headers,
            Map<String, String> queryParams,
            byte[] body,
            String sessionId,
            String userId
    ) {}

    public record RouteResponse(
            int status,
            String contentType,
            byte[] body,
            Map<String, String> headers
    ) {
        public static RouteResponse json(int status, String jsonBody) {
            return new RouteResponse(status, "application/json; charset=utf-8",
                    (jsonBody == null ? "{}" : jsonBody).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    Map.of());
        }

        public static RouteResponse okJson(String jsonBody) {
            return json(200, jsonBody);
        }

        public static RouteResponse text(int status, String textBody) {
            return new RouteResponse(status, "text/plain; charset=utf-8",
                    (textBody == null ? "" : textBody).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    Map.of());
        }
    }

    private final String method;
    private final String path;
    private final Handler handler;

    public AloftModuleRoute(String method, String path, Handler handler) {
        this.method = (method == null || method.isBlank()) ? "GET" : method.trim().toUpperCase(Locale.ROOT);
        this.path = Objects.requireNonNull(path, "route path");
        this.handler = Objects.requireNonNull(handler, "route handler");
    }

    public String getMethod() { return method; }
    public String getPath() { return path; }
    public Handler getHandler() { return handler; }

    public static AloftModuleRoute get(String path, Handler handler) {
        return new AloftModuleRoute("GET", path, handler);
    }

    public static AloftModuleRoute post(String path, Handler handler) {
        return new AloftModuleRoute("POST", path, handler);
    }
}
