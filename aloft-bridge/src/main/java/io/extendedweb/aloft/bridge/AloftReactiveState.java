package io.extendedweb.aloft.bridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;

/**
 * Reactive component state store mirroring Aloft's JS reactivity model on Desktop and Android.
 */
public final class AloftReactiveState {

    private final Map<String, Object> values = new LinkedHashMap<>();
    private final Map<String, Object> staticValues = new LinkedHashMap<>();
    private final java.util.Set<String> staticKeys = new java.util.LinkedHashSet<>();
    private final List<BiConsumer<String, Object>> listeners = new ArrayList<>();
    private final List<Map<String, String>> pendingMounts = new ArrayList<>();
    private final Map<String, Object> pendingSlots = new LinkedHashMap<>();
    private final List<Map<String, String>> pendingToasts = new ArrayList<>();
    private String pendingTitle;
    private String pendingNavigate;
    private Object pendingLoginUser;
    private boolean pendingLogout;

    public void queueLogin(Object user) {
        this.pendingLoginUser = user;
        this.pendingLogout = false;
    }

    public Object getPendingLoginUser() {
        return pendingLoginUser;
    }

    public void queueLogout() {
        this.pendingLogout = true;
        this.pendingLoginUser = null;
    }

    public boolean isPendingLogout() {
        return pendingLogout;
    }

    public void markStaticKeys(java.util.Collection<String> keys) {
        if (keys != null) staticKeys.addAll(keys);
    }

    public void setStatic(String key, Object value) {
        if (key == null || key.isBlank()) return;
        staticKeys.add(key);
        staticValues.put(key, value);
        set(key, value);
    }

    public void mergeStatic(Map<String, Object> entries) {
        if (entries == null || entries.isEmpty()) return;
        for (Map.Entry<String, Object> e : entries.entrySet()) {
            setStatic(e.getKey(), e.getValue());
        }
    }

    public Map<String, Object> getStaticState() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(staticValues));
    }

    public boolean hasStaticState() {
        return !staticValues.isEmpty();
    }

    public void queueMount(String target, String component) {
        if (component == null || component.isBlank()) return;
        String cleanComp = component.trim();
        String cleanTarget = (target == null || target.isBlank()) ? "#aloft-app" : target.trim();
        Map<String, String> entry = new LinkedHashMap<>();
        entry.put("action", "mount");
        entry.put("target", cleanTarget);
        entry.put("component", cleanComp);
        pendingMounts.add(entry);
    }

    public void queueUnmount(String target) {
        String cleanTarget = (target == null || target.isBlank()) ? "#aloft-app" : target.trim();
        Map<String, String> entry = new LinkedHashMap<>();
        entry.put("action", "unmount");
        entry.put("target", cleanTarget);
        pendingMounts.add(entry);
    }

    public void queueSlot(String slotName, Object content) {
        if (slotName == null || slotName.isBlank()) return;
        pendingSlots.put(slotName.trim(), content);
    }

    public void queueClearSlot(String slotName) {
        if (slotName == null || slotName.isBlank()) return;
        pendingSlots.put(slotName.trim(), "");
    }

    public Map<String, Object> getPendingSlots() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(pendingSlots));
    }

    public void queueToast(String title, String message, String variant) {
        Map<String, String> t = new LinkedHashMap<>();
        t.put("title", title == null ? "" : title);
        t.put("message", message == null ? "" : message);
        t.put("variant", (variant == null || variant.isBlank()) ? "info" : variant);
        pendingToasts.add(t);
    }

    public List<Map<String, String>> getPendingToasts() {
        return Collections.unmodifiableList(new ArrayList<>(pendingToasts));
    }

    public void queueTitle(String title) {
        this.pendingTitle = title;
    }

    public String getPendingTitle() {
        return pendingTitle;
    }

    public List<Map<String, String>> getPendingMounts() {
        return Collections.unmodifiableList(new ArrayList<>(pendingMounts));
    }

    public void queueNavigate(String route) {
        if (route != null && !route.isBlank()) {
            this.pendingNavigate = route.trim();
        }
    }

    public String getPendingNavigate() {
        return pendingNavigate;
    }

    public Object get(String key) {
        return values.get(key);
    }

    public String getString(String key, String fallback) {
        Object v = values.get(key);
        return v == null ? fallback : String.valueOf(v);
    }

    public boolean getBool(String key, boolean fallback) {
        Object v = values.get(key);
        if (v instanceof Boolean b) return b;
        if (v == null) return fallback;
        return "true".equalsIgnoreCase(String.valueOf(v));
    }

    public void set(String key, Object value) {
        if (key == null) return;
        Object prev = values.put(key, value);
        if (staticKeys.contains(key)) {
            staticValues.put(key, value);
        }
        if (!Objects.equals(prev, value)) {
            for (BiConsumer<String, Object> l : new ArrayList<>(listeners)) {
                l.accept(key, value);
            }
        }
    }

    public void subscribe(BiConsumer<String, Object> listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public Map<String, Object> toStateMap() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public void applyStatePatch(Map<String, Object> patch) {
        if (patch == null) return;
        for (Map.Entry<String, Object> e : patch.entrySet()) {
            set(e.getKey(), e.getValue());
        }
    }
}
