package io.extendedweb.aloft.bridge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves CSS-framework class strings (DaisyUI 5 / Tailwind utilities by default, plus any
 * registered {@link StyleFrameworkAdapter}s) and inline CSS properties into a native {@link AloftComputedStyle}.
 */
public final class AloftStyleResolver {

    private final AloftThemeTokens theme;
    private final List<StyleFrameworkAdapter> adapters = new ArrayList<>();
    private final Map<String, String> elementDefaults = new LinkedHashMap<>();

    public AloftStyleResolver(AloftThemeTokens theme) {
        this.theme = theme != null ? theme : new AloftThemeTokens();
        this.adapters.add(new AloftUiAdapter());
    }

    public AloftThemeTokens getTheme() { return theme; }

    public void registerAdapter(StyleFrameworkAdapter adapter) {
        if (adapter != null) adapters.add(0, adapter);
    }

    public void registerElementDefaultClasses(String elementAndKey, String classes) {
        if (elementAndKey != null && classes != null) {
            elementDefaults.put(elementAndKey, classes);
        }
    }

    public String defaultClassesFor(String elementAndKey) {
        return elementDefaults.getOrDefault(elementAndKey, "");
    }

    public AloftComputedStyle resolve(String className) {
        return resolve(className, Collections.emptyMap());
    }

    public AloftComputedStyle resolve(String className, Map<String, String> inlineStyles) {
        AloftComputedStyle style = new AloftComputedStyle();
        style.textColor = theme.color("baseContent", "#111827");

        if (className != null && !className.isBlank()) {
            for (String rawToken : className.trim().split("\\s+")) {
                String token = stripResponsivePrefix(rawToken);
                if (token.isEmpty()) continue;
                for (StyleFrameworkAdapter adapter : adapters) {
                    if (adapter.applyToken(token, theme, style)) break;
                }
            }
        }

        if (inlineStyles != null) {
            for (Map.Entry<String, String> e : inlineStyles.entrySet()) {
                applyInlineStyle(e.getKey(), e.getValue(), style);
            }
        }
        return style;
    }

    private static String stripResponsivePrefix(String token) {
        int colon = token.lastIndexOf(':');
        if (colon > 0 && colon < token.length() - 1) {
            String prefix = token.substring(0, colon);
            if (prefix.equals("sm") || prefix.equals("md") || prefix.equals("lg") || prefix.equals("xl") || prefix.equals("2xl")) {
                return token.substring(colon + 1);
            }
        }
        return token;
    }

    private static void applyInlineStyle(String prop, String val, AloftComputedStyle s) {
        if (prop == null || val == null) return;
        String k = prop.trim().toLowerCase(Locale.ROOT);
        String v = val.trim();
        switch (k) {
            case "display" -> { if ("none".equalsIgnoreCase(v)) s.visible = false; else s.visible = true; }
            case "background-color", "background" -> { if (v.startsWith("#")) s.backgroundColor = v; }
            case "color" -> { if (v.startsWith("#")) s.textColor = v; }
            case "border-color" -> { if (v.startsWith("#")) s.borderColor = v; }
            case "border-radius" -> s.cornerRadiusDp = parsePxOrDp(v, s.cornerRadiusDp);
            case "padding" -> s.setPaddingAll(parsePxOrDp(v, s.paddingTopDp));
            case "font-size" -> s.fontSizeSp = parsePxOrDp(v, s.fontSizeSp);
            case "opacity" -> { try { s.opacity = Float.parseFloat(v); } catch (NumberFormatException ignored) { } }
            case "user-select" -> s.textSelectable = !"none".equalsIgnoreCase(v);
            default -> { }
        }
    }

    private static int parsePxOrDp(String raw, int fallback) {
        String digits = raw.replaceAll("[^0-9.]", "");
        if (digits.isEmpty()) return fallback;
        try {
            double d = Double.parseDouble(digits);
            if (raw.endsWith("rem") || raw.endsWith("em")) return (int) Math.round(d * 16.0);
            return (int) Math.round(d);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    /**
     * Built-in adapter for Aloft OS UI (Radix 12-step semantic tokens + flat Tailwind-style selectors).
     */
    public static final class AloftUiAdapter implements StyleFrameworkAdapter {
        @Override public String frameworkName() { return "aloft-ui"; }

        @Override
        public boolean applyToken(String t, AloftThemeTokens theme, AloftComputedStyle s) {
            // Visibility & text selection
            if ("hidden".equals(t)) { s.visible = false; return true; }
            if ("block".equals(t) || "flex".equals(t) || "inline-flex".equals(t) || "grid".equals(t)) {
                s.visible = true;
                return true;
            }
            if ("select-none".equals(t)) { s.textSelectable = false; return true; }
            if ("select-text".equals(t) || "select-all".equals(t)) { s.textSelectable = true; return true; }

            // Semantic DaisyUI components
            switch (t) {
                case "btn" -> {
                    s.cornerRadiusDp = 8;
                    s.setPaddingXY(16, 10);
                    s.fontSemiBold = true;
                    s.textSelectable = false;
                    s.backgroundColor = theme.color("base200", "#f3f4f6");
                    s.textColor = theme.color("baseContent", "#111827");
                    return true;
                }
                case "btn-primary" -> { s.backgroundColor = theme.color("primary", "#2563eb"); s.textColor = theme.color("primaryContent", "#ffffff"); return true; }
                case "btn-secondary" -> { s.backgroundColor = theme.color("secondary", "#7c3aed"); s.textColor = theme.color("secondaryContent", "#ffffff"); return true; }
                case "btn-accent" -> { s.backgroundColor = theme.color("accent", "#0ea5e9"); s.textColor = theme.color("accentContent", "#ffffff"); return true; }
                case "btn-neutral" -> { s.backgroundColor = theme.color("neutral", "#1f2937"); s.textColor = theme.color("neutralContent", "#f9fafb"); return true; }
                case "btn-info" -> { s.backgroundColor = theme.color("info", "#0284c7"); s.textColor = "#ffffff"; return true; }
                case "btn-success" -> { s.backgroundColor = theme.color("success", "#16a34a"); s.textColor = "#ffffff"; return true; }
                case "btn-warning" -> { s.backgroundColor = theme.color("warning", "#d97706"); s.textColor = "#ffffff"; return true; }
                case "btn-error" -> { s.backgroundColor = theme.color("error", "#dc2626"); s.textColor = "#ffffff"; return true; }
                case "btn-ghost" -> { s.backgroundColor = null; s.textColor = theme.color("baseContent", "#111827"); return true; }
                case "btn-outline" -> { s.backgroundColor = null; s.borderWidthDp = 1; s.borderColor = theme.color("base300", "#d1d5db"); return true; }
                case "btn-block" -> { s.fullWidth = true; return true; }
                case "btn-sm" -> { s.fontSizeSp = 13; s.setPaddingXY(12, 6); return true; }
                case "btn-lg" -> { s.fontSizeSp = 16; s.setPaddingXY(22, 12); return true; }
                case "btn-circle" -> { s.cornerRadiusDp = 999; return true; }

                case "card" -> {
                    s.backgroundColor = theme.color("base100", "#ffffff");
                    s.cornerRadiusDp = 12;
                    s.elevationDp = 2;
                    return true;
                }
                case "card-border", "bordered" -> {
                    s.borderWidthDp = 1;
                    s.borderColor = theme.color("base300", "#e5e7eb");
                    return true;
                }
                case "card-body" -> { s.setPaddingAll(20); s.gapDp = 12; return true; }
                case "card-title" -> { s.fontSizeSp = 18; s.fontBold = true; return true; }

                case "alert" -> {
                    s.cornerRadiusDp = 10;
                    s.setPaddingXY(16, 12);
                    s.backgroundColor = theme.color("base200", "#f3f4f6");
                    s.textColor = theme.color("baseContent", "#111827");
                    return true;
                }
                case "alert-info" -> { s.backgroundColor = theme.color("info", "#0284c7"); s.textColor = "#ffffff"; return true; }
                case "alert-success" -> { s.backgroundColor = theme.color("success", "#16a34a"); s.textColor = "#ffffff"; return true; }
                case "alert-warning" -> { s.backgroundColor = theme.color("warning", "#d97706"); s.textColor = "#ffffff"; return true; }
                case "alert-error" -> { s.backgroundColor = theme.color("error", "#dc2626"); s.textColor = "#ffffff"; return true; }

                case "badge" -> {
                    s.cornerRadiusDp = 999;
                    s.setPaddingXY(10, 4);
                    s.fontSizeSp = 12;
                    s.fontSemiBold = true;
                    s.backgroundColor = theme.color("base200", "#f3f4f6");
                    return true;
                }
                case "badge-primary" -> { s.backgroundColor = theme.color("primary", "#2563eb"); s.textColor = "#ffffff"; return true; }
                case "badge-secondary" -> { s.backgroundColor = theme.color("secondary", "#7c3aed"); s.textColor = "#ffffff"; return true; }
                case "badge-accent" -> { s.backgroundColor = theme.color("accent", "#0ea5e9"); s.textColor = "#ffffff"; return true; }
                case "badge-success" -> { s.backgroundColor = theme.color("success", "#16a34a"); s.textColor = "#ffffff"; return true; }
                case "badge-error" -> { s.backgroundColor = theme.color("error", "#dc2626"); s.textColor = "#ffffff"; return true; }

                case "input", "select", "textarea" -> {
                    s.backgroundColor = theme.color("base100", "#ffffff");
                    s.textColor = theme.color("baseContent", "#111827");
                    s.borderWidthDp = 1;
                    s.borderColor = theme.color("base300", "#d1d5db");
                    s.cornerRadiusDp = 8;
                    s.setPaddingXY(12, 8);
                    return true;
                }
                case "input-primary", "select-primary" -> { s.borderColor = theme.color("primary", "#2563eb"); return true; }
                case "input-error", "select-error" -> { s.borderColor = theme.color("error", "#dc2626"); return true; }
                case "input-success", "select-success" -> { s.borderColor = theme.color("success", "#16a34a"); return true; }

                case "navbar" -> {
                    s.flexDirection = "row";
                    s.alignItems = "center";
                    s.justifyContent = "between";
                    s.backgroundColor = theme.color("base100", "#ffffff");
                    s.borderWidthDp = 1;
                    s.borderColor = theme.color("base300", "#e5e7eb");
                    s.setPaddingXY(20, 12);
                    return true;
                }
                case "footer" -> {
                    s.backgroundColor = theme.color("base200", "#f3f4f6");
                    s.setPaddingAll(24);
                    return true;
                }
                case "mockup-code" -> {
                    s.backgroundColor = theme.color("neutral", "#1f2937");
                    s.textColor = theme.color("neutralContent", "#f9fafb");
                    s.cornerRadiusDp = 12;
                    s.setPaddingAll(16);
                    s.fontMono = true;
                    return true;
                }
                default -> { }
            }

            // Colors (bg-*, text-*, border-*)
            if (t.startsWith("bg-")) {
                String c = resolveColorToken(t.substring(3), theme);
                if (c != null) { s.backgroundColor = c; return true; }
            }
            if (t.startsWith("text-")) {
                String sub = t.substring(5);
                switch (sub) {
                    case "xs" -> { s.fontSizeSp = 12; return true; }
                    case "sm" -> { s.fontSizeSp = 13; return true; }
                    case "base" -> { s.fontSizeSp = 15; return true; }
                    case "lg" -> { s.fontSizeSp = 18; return true; }
                    case "xl" -> { s.fontSizeSp = 20; return true; }
                    case "2xl" -> { s.fontSizeSp = 24; return true; }
                    case "3xl" -> { s.fontSizeSp = 30; return true; }
                    case "4xl" -> { s.fontSizeSp = 36; return true; }
                    case "5xl" -> { s.fontSizeSp = 44; return true; }
                    case "left" -> { s.textAlign = "left"; return true; }
                    case "center" -> { s.textAlign = "center"; return true; }
                    case "right" -> { s.textAlign = "right"; return true; }
                    default -> {
                        String c = resolveColorToken(sub, theme);
                        if (c != null) { s.textColor = c; return true; }
                    }
                }
            }
            if (t.startsWith("border-")) {
                String c = resolveColorToken(t.substring(7), theme);
                if (c != null) { s.borderColor = c; s.borderWidthDp = Math.max(1, s.borderWidthDp); return true; }
            }
            if ("border".equals(t)) { s.borderWidthDp = 1; if (s.borderColor == null) s.borderColor = theme.color("base300", "#e5e7eb"); return true; }

            // Layout & sizing
            if ("w-full".equals(t)) { s.fullWidth = true; return true; }
            if ("min-h-screen".equals(t)) { s.minHeightScreen = true; return true; }
            if ("flex-row".equals(t)) { s.flexDirection = "row"; return true; }
            if ("flex-col".equals(t)) { s.flexDirection = "column"; return true; }
            if ("flex-wrap".equals(t)) { s.flexWrap = true; return true; }
            if ("justify-start".equals(t)) { s.justifyContent = "start"; return true; }
            if ("justify-center".equals(t)) { s.justifyContent = "center"; return true; }
            if ("justify-end".equals(t)) { s.justifyContent = "end"; return true; }
            if ("justify-between".equals(t)) { s.justifyContent = "between"; return true; }
            if ("items-start".equals(t)) { s.alignItems = "start"; return true; }
            if ("items-center".equals(t)) { s.alignItems = "center"; return true; }
            if ("items-end".equals(t)) { s.alignItems = "end"; return true; }
            if ("items-stretch".equals(t)) { s.alignItems = "stretch"; return true; }
            if (t.startsWith("grid-cols-")) {
                try { s.gridColumns = Math.max(1, Integer.parseInt(t.substring(10))); return true; } catch (NumberFormatException ignored) { }
            }
            if (t.startsWith("max-w-")) {
                switch (t.substring(6)) {
                    case "md" -> { s.maxWidthDp = 448; return true; }
                    case "lg" -> { s.maxWidthDp = 512; return true; }
                    case "xl" -> { s.maxWidthDp = 576; return true; }
                    case "2xl" -> { s.maxWidthDp = 672; return true; }
                    case "3xl" -> { s.maxWidthDp = 768; return true; }
                    case "6xl" -> { s.maxWidthDp = 1152; return true; }
                    case "7xl" -> { s.maxWidthDp = 1280; return true; }
                    default -> { }
                }
            }

            // Typography & effects
            if ("font-bold".equals(t) || "font-extrabold".equals(t)) { s.fontBold = true; return true; }
            if ("font-semibold".equals(t) || "font-medium".equals(t)) { s.fontSemiBold = true; return true; }
            if ("font-mono".equals(t)) { s.fontMono = true; return true; }
            if (t.startsWith("rounded")) {
                if ("rounded-full".equals(t)) s.cornerRadiusDp = 999;
                else if ("rounded-box".equals(t) || "rounded-xl".equals(t)) s.cornerRadiusDp = 12;
                else if ("rounded-lg".equals(t)) s.cornerRadiusDp = 8;
                else s.cornerRadiusDp = 6;
                return true;
            }
            if (t.startsWith("shadow")) {
                s.elevationDp = "shadow-xl".equals(t) ? 8 : ("shadow-md".equals(t) ? 4 : 2);
                return true;
            }
            if (t.startsWith("opacity-")) {
                try { s.opacity = Math.max(0f, Math.min(1f, Integer.parseInt(t.substring(8)) / 100f)); return true; } catch (NumberFormatException ignored) { }
            }

            // Spacing (p-*, px-*, py-*, m-*, mb-*, mt-*, gap-*)
            if (t.startsWith("gap-")) { int dp = tailwindSpace(t.substring(4)); if (dp >= 0) { s.gapDp = dp; return true; } }
            if (t.startsWith("p-")) { int dp = tailwindSpace(t.substring(2)); if (dp >= 0) { s.setPaddingAll(dp); return true; } }
            if (t.startsWith("px-")) { int dp = tailwindSpace(t.substring(3)); if (dp >= 0) { s.paddingLeftDp = dp; s.paddingRightDp = dp; return true; } }
            if (t.startsWith("py-")) { int dp = tailwindSpace(t.substring(3)); if (dp >= 0) { s.paddingTopDp = dp; s.paddingBottomDp = dp; return true; } }
            if (t.startsWith("m-")) { int dp = tailwindSpace(t.substring(2)); if (dp >= 0) { s.marginTopDp = s.marginRightDp = s.marginBottomDp = s.marginLeftDp = dp; return true; } }
            if (t.startsWith("mt-")) { int dp = tailwindSpace(t.substring(3)); if (dp >= 0) { s.marginTopDp = dp; return true; } }
            if (t.startsWith("mb-")) { int dp = tailwindSpace(t.substring(3)); if (dp >= 0) { s.marginBottomDp = dp; return true; } }

            return false;
        }

        private static String resolveColorToken(String raw, AloftThemeTokens theme) {
            int slash = raw.indexOf('/');
            String name = slash > 0 ? raw.substring(0, slash) : raw;
            return switch (name) {
                case "primary" -> theme.color("primary", "#2563eb");
                case "primary-content" -> theme.color("primaryContent", "#ffffff");
                case "secondary" -> theme.color("secondary", "#7c3aed");
                case "secondary-content" -> theme.color("secondaryContent", "#ffffff");
                case "accent" -> theme.color("accent", "#0ea5e9");
                case "accent-content" -> theme.color("accentContent", "#ffffff");
                case "neutral" -> theme.color("neutral", "#1f2937");
                case "neutral-content" -> theme.color("neutralContent", "#f9fafb");
                case "base-100" -> theme.color("base100", "#ffffff");
                case "base-200" -> theme.color("base200", "#f3f4f6");
                case "base-300" -> theme.color("base300", "#e5e7eb");
                case "base-content" -> theme.color("baseContent", "#111827");
                case "info" -> theme.color("info", "#0284c7");
                case "success" -> theme.color("success", "#16a34a");
                case "warning" -> theme.color("warning", "#d97706");
                case "error" -> theme.color("error", "#dc2626");
                default -> null;
            };
        }

        private static int tailwindSpace(String n) {
            try { return Integer.parseInt(n) * 4; } catch (NumberFormatException ignored) { return -1; }
        }
    }
}
