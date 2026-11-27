package io.extendedweb.aloft.bridge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Client-side route navigation stack shared by Desktop Java and Android Java builds.
 */
public final class AloftRouter<V> {

    private final Map<String, Supplier<V>> routes = new LinkedHashMap<>();
    private final Deque<String> history = new ArrayDeque<>();
    private final List<Consumer<String>> listeners = new ArrayList<>();
    private String currentPath = "/";

    public void register(String path, Supplier<V> screenFactory) {
        if (path != null && screenFactory != null) {
            routes.put(normalize(path), screenFactory);
        }
    }

    public V navigate(String path) {
        String norm = normalize(path);
        Supplier<V> factory = routes.get(norm);
        if (factory == null) return null;
        if (!norm.equals(currentPath)) {
            history.push(currentPath);
            currentPath = norm;
        }
        V view = factory.get();
        for (Consumer<String> l : new ArrayList<>(listeners)) l.accept(currentPath);
        return view;
    }

    public V back() {
        if (history.isEmpty()) return null;
        currentPath = history.pop();
        Supplier<V> factory = routes.get(currentPath);
        V view = factory != null ? factory.get() : null;
        for (Consumer<String> l : new ArrayList<>(listeners)) l.accept(currentPath);
        return view;
    }

    public String currentPath() { return currentPath; }

    public void onNavigate(Consumer<String> listener) {
        if (listener != null) listeners.add(listener);
    }

    private static String normalize(String path) {
        if (path == null || path.isBlank()) return "/";
        String t = path.trim();
        return t.startsWith("/") ? t : "/" + t;
    }
}
