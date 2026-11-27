package io.extendedweb.aloft.bridge;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Per-screen registry of {@code #id} element references matching browser {@code document.getElementById}
 * and the {@code POST /__aloft/update/{owner}/{fn}} DOM snapshot/patch wire format.
 */
public final class AloftDomRegistry {

    private final Map<String, AloftElementRef> elements = new LinkedHashMap<>();

    public AloftElementRef register(String id, String tagName) {
        String key = normalizeId(id);
        return elements.computeIfAbsent(key, k -> new AloftElementRef(k, tagName));
    }

    public AloftElementRef get(String id) {
        String key = normalizeId(id);
        return elements.computeIfAbsent(key, k -> new AloftElementRef(k, "div"));
    }

    public boolean has(String id) {
        return elements.containsKey(normalizeId(id));
    }

    public Map<String, AloftElementRef> all() {
        return Collections.unmodifiableMap(elements);
    }

    public Map<String, Map<String, Object>> toDomSnapshotMap() {
        Map<String, Map<String, Object>> snap = new LinkedHashMap<>();
        for (Map.Entry<String, AloftElementRef> e : elements.entrySet()) {
            snap.put(e.getKey(), e.getValue().toSnapshot());
        }
        return snap;
    }

    @SuppressWarnings("unchecked")
    public void applyDomPatch(Map<String, ?> domPatch) {
        if (domPatch == null) return;
        for (Map.Entry<String, ?> entry : domPatch.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> props) {
                get(entry.getKey()).applyPatch((Map<String, Object>) props);
            }
        }
    }

    private static String normalizeId(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        return t.startsWith("#") ? t.substring(1) : t;
    }
}
