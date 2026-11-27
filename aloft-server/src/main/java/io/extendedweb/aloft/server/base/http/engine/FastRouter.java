package io.extendedweb.aloft.server.base.http.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lock-free O(1) exact-route router with a zero-regex segment-trie fallback for
 * parameterized ({@code :id} / {@code {id}}) and wildcard ({@code *}) routes.
 */
public final class FastRouter {

    private final ConcurrentHashMap<String, Map<String, AloftHttpHandler>> exactByPath = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<DynamicRoute> dynamicRoutes = new CopyOnWriteArrayList<>();
    private volatile AloftHttpHandler fallbackHandler;

    public FastRouter route(String method, String path, AloftHttpHandler handler) {
        if (method == null || path == null || handler == null) {
            throw new IllegalArgumentException("method, path, and handler are required");
        }
        String m = method.toUpperCase(Locale.ROOT);
        String normalized = normalizePath(path);
        if (isDynamic(normalized)) {
            dynamicRoutes.add(new DynamicRoute(m, normalized, parseSegments(normalized), handler));
        } else {
            exactByPath.computeIfAbsent(normalized, k -> new ConcurrentHashMap<>()).put(m, handler);
        }
        return this;
    }

    public FastRouter get(String path, AloftHttpHandler handler) { return route("GET", path, handler); }
    public FastRouter post(String path, AloftHttpHandler handler) { return route("POST", path, handler); }
    public FastRouter put(String path, AloftHttpHandler handler) { return route("PUT", path, handler); }
    public FastRouter patch(String path, AloftHttpHandler handler) { return route("PATCH", path, handler); }
    public FastRouter delete(String path, AloftHttpHandler handler) { return route("DELETE", path, handler); }
    public FastRouter options(String path, AloftHttpHandler handler) { return route("OPTIONS", path, handler); }

    public FastRouter fallback(AloftHttpHandler handler) {
        this.fallbackHandler = handler;
        return this;
    }

    public MatchResult match(String method, String path) {
        String m = method.toUpperCase(Locale.ROOT);
        String normalized = normalizePath(path);

        // 1. O(1) exact path match
        Map<String, AloftHttpHandler> methods = exactByPath.get(normalized);
        if (methods != null) {
            AloftHttpHandler handler = methods.get(m);
            if (handler == null && "HEAD".equals(m)) {
                handler = methods.get("GET");
            }
            if (handler != null) {
                return MatchResult.found(handler, Collections.emptyMap());
            }
            Set<String> allowed = new LinkedHashSet<>(methods.keySet());
            if (allowed.contains("GET")) allowed.add("HEAD");
            return MatchResult.methodNotAllowed(allowed);
        }

        // 2. Dynamic/wildcard segment scan (no regex)
        if (!dynamicRoutes.isEmpty()) {
            String[] incoming = splitSegments(normalized);
            Set<String> matchedMethods = null;
            for (DynamicRoute candidate : dynamicRoutes) {
                Map<String, String> params = candidate.matchParams(incoming);
                if (params != null) {
                    if (candidate.method.equals(m) || ("HEAD".equals(m) && "GET".equals(candidate.method))) {
                        return MatchResult.found(candidate.handler, params);
                    }
                    if (matchedMethods == null) matchedMethods = new LinkedHashSet<>();
                    matchedMethods.add(candidate.method);
                    if ("GET".equals(candidate.method)) matchedMethods.add("HEAD");
                }
            }
            if (matchedMethods != null) {
                return MatchResult.methodNotAllowed(matchedMethods);
            }
        }

        // 3. Fallback handler (e.g., Aloft compiled route bridge)
        AloftHttpHandler fb = this.fallbackHandler;
        if (fb != null) {
            return MatchResult.found(fb, Collections.emptyMap());
        }
        return MatchResult.notFound();
    }

    public static String normalizePath(String path) {
        if (path == null || path.isEmpty() || "/".equals(path)) return "/";
        String p = path.startsWith("/") ? path : "/" + path;
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    private static boolean isDynamic(String path) {
        return path.contains("*") || path.contains("/:") || path.contains("{");
    }

    private static String[] splitSegments(String normalized) {
        if ("/".equals(normalized)) return new String[0];
        return normalized.substring(1).split("/");
    }

    private static List<Segment> parseSegments(String normalized) {
        String[] raw = splitSegments(normalized);
        List<Segment> segments = new ArrayList<>(raw.length);
        for (String part : raw) {
            if ("*".equals(part)) {
                segments.add(new Segment(SegmentType.WILDCARD, "*"));
            } else if (part.startsWith(":") && part.length() > 1) {
                segments.add(new Segment(SegmentType.PARAM, part.substring(1)));
            } else if (part.startsWith("{") && part.endsWith("}") && part.length() > 2) {
                segments.add(new Segment(SegmentType.PARAM, part.substring(1, part.length() - 1)));
            } else {
                segments.add(new Segment(SegmentType.LITERAL, part));
            }
        }
        return segments;
    }

    public record MatchResult(Status status, AloftHttpHandler handler, Map<String, String> params, Set<String> allowedMethods) {
        public enum Status { FOUND, NOT_FOUND, METHOD_NOT_ALLOWED }

        static MatchResult found(AloftHttpHandler handler, Map<String, String> params) {
            return new MatchResult(Status.FOUND, handler, params, Collections.emptySet());
        }

        static MatchResult notFound() {
            return new MatchResult(Status.NOT_FOUND, null, Collections.emptyMap(), Collections.emptySet());
        }

        static MatchResult methodNotAllowed(Set<String> allowed) {
            return new MatchResult(Status.METHOD_NOT_ALLOWED, null, Collections.emptyMap(), Collections.unmodifiableSet(allowed));
        }
    }

    private enum SegmentType { LITERAL, PARAM, WILDCARD }
    private record Segment(SegmentType type, String name) { }

    private static final class DynamicRoute {
        final String method;
        final String pattern;
        final List<Segment> segments;
        final AloftHttpHandler handler;

        DynamicRoute(String method, String pattern, List<Segment> segments, AloftHttpHandler handler) {
            this.method = method;
            this.pattern = pattern;
            this.segments = segments;
            this.handler = handler;
        }

        Map<String, String> matchParams(String[] incoming) {
            if (incoming.length != segments.size()) return null;
            Map<String, String> params = null;
            for (int i = 0; i < segments.size(); i++) {
                Segment seg = segments.get(i);
                switch (seg.type) {
                    case LITERAL -> {
                        if (!seg.name.equals(incoming[i])) return null;
                    }
                    case PARAM -> {
                        if (params == null) params = new LinkedHashMap<>();
                        params.put(seg.name, incoming[i]);
                    }
                    case WILDCARD -> {
                        // matches any single segment
                    }
                }
            }
            return params == null ? Collections.emptyMap() : params;
        }
    }
}
