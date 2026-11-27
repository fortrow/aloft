package io.extendedweb.aloft.lib.modules;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Extension point for custom route / API / state middleware supplied by an {@link AloftModule}.
 *
 * <p>Once registered by a module, the middleware can be attached to any {@code ::page} or {@code ::routes}
 * group in {@code .aloft} using {@code through <name>} (for example {@code through rateLimit},
 * {@code through jwtAuth}, or {@code through encryptedEnvelope}), or globally via {@link #isGlobal()}.
 */
public interface AloftModuleMiddleware {

    /**
     * Unique middleware name referenced in {@code .aloft} {@code through <name>} clauses.
     */
    String getName();

    /**
     * Execution order (lower runs earlier). Defaults to {@code 100}.
     */
    default int getOrder() {
        return 100;
    }

    /**
     * If {@code true}, runs on every incoming HTTP / {@code /state} request even when not explicitly
     * named in a route's {@code through} list.
     */
    default boolean isGlobal() {
        return false;
    }

    /**
     * Inspects an incoming request and returns {@link Outcome#allow()}, {@link Outcome#deny(int, String)},
     * or {@link Outcome#redirect(String)}. May also attach response headers or request attributes.
     */
    Outcome handle(RequestContext request);

    /**
     * Optional post-processing hook invoked before sending the response back to the client.
     */
    default void afterResponse(RequestContext request, Map<String, String> responseHeaders) {
    }

    /**
     * Lightweight request view passed to module middleware without coupling modules to Jetty internals.
     */
    final class RequestContext {
        private final String method;
        private final String path;
        private final String sessionId;
        private final String userId;
        private final String userRole;
        private final boolean authenticated;
        private final boolean stateRequest;
        private final Map<String, String> headers;
        private final Map<String, String> queryParams;
        private final Map<String, Object> attributes = new LinkedHashMap<>();

        public RequestContext(String method,
                              String path,
                              String sessionId,
                              String userId,
                              String userRole,
                              boolean authenticated,
                              boolean stateRequest,
                              Map<String, String> headers,
                              Map<String, String> queryParams) {
            this.method = method != null ? method : "GET";
            this.path = path != null ? path : "/";
            this.sessionId = sessionId;
            this.userId = userId;
            this.userRole = userRole;
            this.authenticated = authenticated;
            this.stateRequest = stateRequest;
            this.headers = headers == null ? Collections.emptyMap() : Collections.unmodifiableMap(headers);
            this.queryParams = queryParams == null ? Collections.emptyMap() : Collections.unmodifiableMap(queryParams);
        }

        public String getMethod() { return method; }
        public String getPath() { return path; }
        public String getSessionId() { return sessionId; }
        public String getUserId() { return userId; }
        public String getUserRole() { return userRole; }
        public boolean isAuthenticated() { return authenticated; }
        public boolean isStateRequest() { return stateRequest; }
        public Map<String, String> getHeaders() { return headers; }
        public Map<String, String> getQueryParams() { return queryParams; }
        public String getHeader(String name) {
            if (name == null) return null;
            String exact = headers.get(name);
            if (exact != null) return exact;
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if (e.getKey().equalsIgnoreCase(name)) return e.getValue();
            }
            return null;
        }
        public void setAttribute(String key, Object value) { attributes.put(key, value); }
        public Object getAttribute(String key) { return attributes.get(key); }
        public Map<String, Object> getAttributes() { return Collections.unmodifiableMap(attributes); }
    }

    /**
     * Decision returned by {@link #handle(RequestContext)}.
     */
    final class Outcome {
        private final boolean allowed;
        private final int statusCode;
        private final String errorMessage;
        private final String redirectLocation;
        private final Map<String, String> responseHeaders;

        private Outcome(boolean allowed, int statusCode, String errorMessage, String redirectLocation, Map<String, String> responseHeaders) {
            this.allowed = allowed;
            this.statusCode = statusCode;
            this.errorMessage = errorMessage;
            this.redirectLocation = redirectLocation;
            this.responseHeaders = responseHeaders == null
                    ? Collections.emptyMap()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(responseHeaders));
        }

        public static Outcome allow() {
            return new Outcome(true, 200, null, null, null);
        }

        public static Outcome allowWithHeaders(Map<String, String> headers) {
            return new Outcome(true, 200, null, null, headers);
        }

        public static Outcome deny(int statusCode, String message) {
            return new Outcome(false, statusCode, message, null, null);
        }

        public static Outcome redirect(String location) {
            return new Outcome(false, 302, "Redirect", location, null);
        }

        public boolean isAllowed() { return allowed; }
        public int getStatusCode() { return statusCode; }
        public String getErrorMessage() { return errorMessage; }
        public String getRedirectLocation() { return redirectLocation; }
        public Map<String, String> getResponseHeaders() { return responseHeaders; }
    }
}
