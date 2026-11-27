package io.extendedweb.aloft.lib.application.cache;

import io.extendedweb.aloft.lib.application.config.RouteList;
import io.extendedweb.aloft.lib.http.supporting.Route;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe O(1) static + fast dynamic route cache.
 */
public class RouteCache {

    private final RouteList routes;
    private final ConcurrentHashMap<String, Route> exactRoutes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, CopyOnWriteArrayList<Route>> dynamicRoutes = new ConcurrentHashMap<>();

    public RouteCache(ArrayList<Route> routes) {
        ArrayList<Route> safeRoutes = routes == null ? new ArrayList<>() : routes;
        this.routes = new RouteList(safeRoutes) {
            @Override
            public void onUpdate(ArrayList<Route> updated) {
                rebuildIndex(updated);
            }
        };
        rebuildIndex(safeRoutes);
    }

    public RouteList getRouteList() {
        return this.routes;
    }

    public void printCache() {
        this.routes.dumpList();
    }

    public Route lookup(String path, String requestType) {
        if (path == null || requestType == null) return null;
        String method = requestType.toUpperCase(Locale.ROOT);
        String normalized = normalizePath(path);
        Route exact = exactRoutes.get(method + ":" + normalized);
        if (exact != null) return exact;
        List<Route> dynamic = dynamicRoutes.get(method);
        if (dynamic != null) {
            for (Route candidate : dynamic) {
                if (candidate.getPath().matches(normalized)) return candidate;
            }
        }
        return null;
    }

    public int[] fetchRange(String path, String requestType) {
        ArrayList<Route> all = this.routes.getAllRoutes();
        return new int[]{0, all.size()};
    }

    private void rebuildIndex(ArrayList<Route> allRoutes) {
        exactRoutes.clear();
        dynamicRoutes.clear();
        if (allRoutes == null) return;
        for (Route route : allRoutes) {
            if (route == null || route.getPath() == null || route.getRequestTypeString() == null) continue;
            String method = route.getRequestTypeString().toUpperCase(Locale.ROOT);
            if (route.getPath().hasWildcard()) {
                dynamicRoutes.computeIfAbsent(method, k -> new CopyOnWriteArrayList<>()).add(route);
            } else {
                String normalized = normalizePath(route.getPath().getPathString());
                exactRoutes.put(method + ":" + normalized, route);
            }
        }
    }

    private static String normalizePath(String path) {
        if (path == null || path.isEmpty() || "/".equals(path)) return "/";
        String p = path;
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p.startsWith("/") ? p : "/" + p;
    }

}
