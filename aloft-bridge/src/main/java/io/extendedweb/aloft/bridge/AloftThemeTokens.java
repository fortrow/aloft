package io.extendedweb.aloft.bridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Light and dark color palette tokens + live mode switching for native targets.
 */
public final class AloftThemeTokens {

    private String mode = "light";
    private final Map<String, String> light = new LinkedHashMap<>();
    private final Map<String, String> dark = new LinkedHashMap<>();
    private final List<Consumer<String>> modeListeners = new ArrayList<>();

    public AloftThemeTokens() {
        light.put("primary", "#2563eb");
        light.put("primaryContent", "#ffffff");
        light.put("secondary", "#7c3aed");
        light.put("secondaryContent", "#ffffff");
        light.put("accent", "#0ea5e9");
        light.put("accentContent", "#ffffff");
        light.put("neutral", "#1f2937");
        light.put("neutralContent", "#f9fafb");
        light.put("base100", "#ffffff");
        light.put("base200", "#f3f4f6");
        light.put("base300", "#e5e7eb");
        light.put("baseContent", "#111827");
        light.put("info", "#0284c7");
        light.put("success", "#16a34a");
        light.put("warning", "#d97706");
        light.put("error", "#dc2626");

        dark.putAll(light);
        dark.put("base100", "#0f172a");
        dark.put("base200", "#1e293b");
        dark.put("base300", "#334155");
        dark.put("baseContent", "#f1f5f9");
        dark.put("neutral", "#020617");
        dark.put("neutralContent", "#f8fafc");
    }

    public void setLightPalette(Map<String, String> palette) {
        if (palette != null) light.putAll(palette);
    }

    public void setDarkPalette(Map<String, String> palette) {
        if (palette != null) dark.putAll(palette);
    }

    public String getMode() { return mode; }
    public boolean isDark() { return "dark".equalsIgnoreCase(mode); }

    public void setMode(String nextMode) {
        String normalized = "dark".equalsIgnoreCase(nextMode) ? "dark" : "light";
        if (!normalized.equals(this.mode)) {
            this.mode = normalized;
            for (Consumer<String> l : new ArrayList<>(modeListeners)) {
                l.accept(this.mode);
            }
        }
    }

    public void toggleMode() {
        setMode(isDark() ? "light" : "dark");
    }

    public void onModeChanged(Consumer<String> listener) {
        if (listener != null && !modeListeners.contains(listener)) {
            modeListeners.add(listener);
        }
    }

    public String color(String token, String fallback) {
        Map<String, String> active = isDark() ? dark : light;
        return active.getOrDefault(token, fallback);
    }

    public Map<String, String> activePalette() {
        return Collections.unmodifiableMap(isDark() ? dark : light);
    }
}
