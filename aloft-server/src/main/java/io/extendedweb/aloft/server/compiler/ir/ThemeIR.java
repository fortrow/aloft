package io.extendedweb.aloft.server.compiler.ir;

import io.extendedweb.aloft.lib.DefaultModule;
import io.extendedweb.aloft.lib.ModuleElement;
import io.extendedweb.aloft.lib.ModuleElementAttributes;
import io.extendedweb.aloft.lib.StyleModule;
import io.extendedweb.aloft.lib.colors.Colors;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Target-neutral theme and CSS-framework style token table extracted from {@link AloftTheme}
 * and its active {@link StyleModule} (e.g., {@link DefaultModule} / DaisyUI 5.8.3 or a custom CSS module).
 */
public final class ThemeIR {

    private final String name;
    private final String defaultMode;
    private final String cookieName;
    private final boolean darkModeEnabled;
    private final String fontFamily;
    private final Map<String, String> lightPalette;
    private final Map<String, String> darkPalette;
    private final Map<String, Map<String, String>> elementBaseClasses;
    private final Map<String, Map<String, Map<String, String>>> elementSubclasses;

    public ThemeIR(
            String name,
            String defaultMode,
            String cookieName,
            boolean darkModeEnabled,
            String fontFamily,
            Map<String, String> lightPalette,
            Map<String, String> darkPalette,
            Map<String, Map<String, String>> elementBaseClasses,
            Map<String, Map<String, Map<String, String>>> elementSubclasses
    ) {
        this.name = name;
        this.defaultMode = defaultMode;
        this.cookieName = cookieName;
        this.darkModeEnabled = darkModeEnabled;
        this.fontFamily = fontFamily;
        this.lightPalette = Collections.unmodifiableMap(new LinkedHashMap<>(lightPalette));
        this.darkPalette = Collections.unmodifiableMap(new LinkedHashMap<>(darkPalette));
        this.elementBaseClasses = Collections.unmodifiableMap(elementBaseClasses);
        this.elementSubclasses = Collections.unmodifiableMap(elementSubclasses);
    }

    public static ThemeIR from(AloftTheme theme) {
        if (theme == null) {
            theme = new AloftTheme();
            theme.setUsesDefaultTheme();
        }
        String name = (theme.getName() != null && !theme.getName().isBlank()) ? theme.getName() : "AloftTheme";
        String defaultMode = theme.getDefaultMode() != null ? theme.getDefaultMode() : "light";
        String cookieName = theme.getCookieName() != null ? theme.getCookieName() : "aloft_theme";
        boolean darkEnabled = theme.isDarkModeEnabled();
        String font = theme.getFontFamily() != null ? theme.getFontFamily() : "system-ui, -apple-system, sans-serif";

        Map<String, String> light = new LinkedHashMap<>();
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

        Colors c = theme.getColors();
        if (c != null) {
            putIfHex(light, "primary", safeSwatchHex(c, "primary"));
            putIfHex(light, "secondary", safeSwatchHex(c, "secondary"));
            putIfHex(light, "accent", safeSwatchHex(c, "blue"));
            putIfHex(light, "error", safeSwatchHex(c, "red"));
            putIfHex(light, "success", safeSwatchHex(c, "green"));
        }
        for (Map.Entry<String, String> e : theme.getCustomColors().entrySet()) {
            putIfHex(light, normalizeTokenKey(e.getKey()), e.getValue());
        }

        Map<String, String> dark = new LinkedHashMap<>(light);
        dark.put("base100", "#0f172a");
        dark.put("base200", "#1e293b");
        dark.put("base300", "#334155");
        dark.put("baseContent", "#f1f5f9");
        dark.put("neutral", "#020617");
        dark.put("neutralContent", "#f8fafc");
        for (Map.Entry<String, String> e : theme.getDarkColors().entrySet()) {
            putIfHex(dark, normalizeTokenKey(e.getKey()), e.getValue());
        }

        StyleModule module = theme.getStyleModule();
        if (module == null) module = new DefaultModule();

        Map<String, Map<String, String>> baseClasses = new LinkedHashMap<>();
        Map<String, Map<String, Map<String, String>>> subclasses = new LinkedHashMap<>();
        for (Map.Entry<Class<?>, ModuleElement> entry : module.getElements().entrySet()) {
            String elemName = entry.getKey().getSimpleName().replace("AloftElement", "");
            ModuleElement modEl = entry.getValue();
            Map<String, String> keyClasses = new LinkedHashMap<>();
            Map<String, Map<String, String>> keySubs = new LinkedHashMap<>();
            for (String partKey : modEl.getKeys()) {
                ModuleElementAttributes attrs = modEl.fromKey(partKey);
                if (attrs == null) continue;
                keyClasses.put(partKey, attrs.getClassesString());
                if (!attrs.getSubclasses().isEmpty()) {
                    keySubs.put(partKey, new LinkedHashMap<>(attrs.getSubclasses()));
                }
            }
            baseClasses.put(elemName, Collections.unmodifiableMap(keyClasses));
            subclasses.put(elemName, Collections.unmodifiableMap(keySubs));
        }

        return new ThemeIR(name, defaultMode, cookieName, darkEnabled, font, light, dark, baseClasses, subclasses);
    }

    private static String safeSwatchHex(Colors c, String key) {
        try {
            var col = c.get(key);
            return col != null ? col.getHex() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void putIfHex(Map<String, String> map, String key, String val) {
        if (key != null && !key.isBlank() && val != null && !val.isBlank()) {
            map.put(key, val.trim());
        }
    }

    private static String normalizeTokenKey(String raw) {
        if (raw == null) return "";
        String t = raw.trim().replace("-", "");
        return switch (t.toLowerCase()) {
            case "base100", "surface", "background" -> "base100";
            case "base200", "surfacealt" -> "base200";
            case "base300", "border" -> "base300";
            case "basecontent", "foreground", "text" -> "baseContent";
            case "danger" -> "error";
            default -> raw.trim();
        };
    }

    public String getName() { return name; }
    public String getDefaultMode() { return defaultMode; }
    public String getCookieName() { return cookieName; }
    public boolean isDarkModeEnabled() { return darkModeEnabled; }
    public String getFontFamily() { return fontFamily; }
    public Map<String, String> getLightPalette() { return lightPalette; }
    public Map<String, String> getDarkPalette() { return darkPalette; }
    public Map<String, Map<String, String>> getElementBaseClasses() { return elementBaseClasses; }
    public Map<String, Map<String, Map<String, String>>> getElementSubclasses() { return elementSubclasses; }
}
