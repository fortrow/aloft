package io.extendedweb.aloft.lib.lang.structure;

import io.extendedweb.aloft.lib.DefaultModule;
import io.extendedweb.aloft.lib.IconsModule;
import io.extendedweb.aloft.lib.StyleModule;
import io.extendedweb.aloft.lib.colors.Color;
import io.extendedweb.aloft.lib.colors.Colors;
import io.extendedweb.aloft.lib.lang.base.BuildsJava;
import io.extendedweb.aloft.lib.lang.structure.style.AloftStyleClass;
import io.extendedweb.aloft.lib.lang.structure.style.AloftStyleClassBuilder;
import io.extendedweb.aloft.lib.lang.structure.style.AloftStyleHashList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class AloftTheme implements BuildsJava {

    private String name;
    private String extendsTheme;

    private AloftStyleClassBuilder classBuilder = new AloftStyleClassBuilder();
    private ArrayList<AloftStyleClass> classes = new ArrayList<>();

    private Colors colors;
    private final Map<String, String> customColors = new LinkedHashMap<>();
    private final Map<String, String> darkColors = new LinkedHashMap<>();
    private final Map<String, String> fonts = new LinkedHashMap<>();
    private final Map<String, String> customVars = new LinkedHashMap<>();
    private final Map<String, String> darkVars = new LinkedHashMap<>();
    private final Map<String, Map<String, String>> elementDefaults = new LinkedHashMap<>();

    private String fontFamily;
    private String iconsName;
    private String defaultMode = "light";
    private String cookieName = "aloft_theme";
    private boolean darkModeEnabled = true;
    private StyleModule module;

    private boolean useDefaultTheme = false;
    private boolean useDefaultIcons = false;
    private boolean useDefaultFont = false;

    public AloftTheme() { }

    public AloftTheme(String name) {
        this.name = name;
    }

    public AloftTheme(StyleModule module) {
        this.module = module;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getExtendsTheme() {
        return extendsTheme;
    }

    public void setExtendsTheme(String extendsTheme) {
        this.extendsTheme = extendsTheme;
    }

    public ArrayList<AloftStyleClass> mergeByHash(HashMap<String, ArrayList<AloftStyleHashList>> hashes) {
        ArrayList<AloftStyleClass> v = new ArrayList<>();
        for (String key : hashes.keySet()) {
            ArrayList<AloftStyleClass> c = this.classBuilder.merge(this.classes, hashes.get(key));
            v.addAll(c);
            for (AloftStyleClass n : c) {
                if (!this.classBuilder.globalExists(n)) {
                    this.classes.add(n);
                    this.classBuilder.appendGlobalClass(n);
                }
            }
        }
        return v;
    }

    private StyleModule ensureModule() {
        if (this.module == null) {
            this.module = new DefaultModule();
        }
        return this.module;
    }

    public void setUsesDefaultTheme() {
        useDefaultTheme = true;
        module = new DefaultModule();
    }

    public void setIconModule(IconsModule module) {
        ensureModule().setIcons(module);
    }

    public void setColors(Colors colors) {
        this.colors = colors;
        if (colors != null) {
            ensureModule().registerColors(colors);
        }
    }

    public Colors getColors() {
        return colors;
    }

    public void putCustomColor(String key, String hex) {
        if (key != null && hex != null) {
            customColors.put(key, hex);
        }
    }

    public Map<String, String> getCustomColors() {
        return Collections.unmodifiableMap(customColors);
    }

    public void putDarkColor(String key, String hex) {
        if (key != null && hex != null) {
            darkColors.put(key, hex);
            darkModeEnabled = true;
        }
    }

    public Map<String, String> getDarkColors() {
        return Collections.unmodifiableMap(darkColors);
    }

    public void putDarkVar(String key, String value) {
        if (key != null && value != null) {
            darkVars.put(key, value);
            darkModeEnabled = true;
        }
    }

    public Map<String, String> getDarkVars() {
        return Collections.unmodifiableMap(darkVars);
    }

    public boolean isDarkModeEnabled() { return darkModeEnabled; }
    public void setDarkModeEnabled(boolean enabled) { this.darkModeEnabled = enabled; }
    public String getDefaultMode() { return defaultMode; }
    public void setDefaultMode(String mode) {
        if (mode != null && !mode.isBlank()) this.defaultMode = mode.trim().toLowerCase();
    }
    public String getCookieName() { return cookieName; }
    public void setCookieName(String cookieName) {
        if (cookieName != null && !cookieName.isBlank()) this.cookieName = cookieName.trim();
    }

    public Color color(String key) {
        return color(key, Colors.Shade.DEFAULT);
    }

    public Color color(String key, Colors.Shade shade) {
        if (colors != null) {
            try {
                Color swatchColor = colors.get(key, shade);
                if (swatchColor != null) return swatchColor;
            } catch (NullPointerException ignored) {
                // Fall back to custom named color tokens
            }
        }
        String customHex = customColors.get(key);
        if (customHex != null) {
            return new Color(customHex);
        }
        return null;
    }

    public void setFontFamily(String fontFamily) {
        this.fontFamily = fontFamily;
    }

    public String getFontFamily() {
        return fontFamily;
    }

    public void putFont(String role, String value) {
        if (role != null && value != null) {
            fonts.put(role, value);
        }
    }

    public Map<String, String> getFonts() {
        return Collections.unmodifiableMap(fonts);
    }

    public void setIconsName(String iconsName) {
        this.iconsName = iconsName;
    }

    public String getIconsName() {
        return iconsName;
    }

    public void putVar(String key, String value) {
        if (key != null && value != null) {
            customVars.put(key, value);
        }
    }

    public Map<String, String> getCustomVars() {
        return Collections.unmodifiableMap(customVars);
    }

    public void putElementDefault(String elementName, String propName, String value) {
        if (elementName == null || propName == null || value == null) return;
        elementDefaults.computeIfAbsent(elementName, k -> new LinkedHashMap<>()).put(propName, value);
    }

    public Map<String, String> getElementDefaults(String elementName) {
        Map<String, String> defs = elementDefaults.get(elementName);
        return defs == null ? Collections.emptyMap() : Collections.unmodifiableMap(defs);
    }

    public Map<String, Map<String, String>> getAllElementDefaults() {
        Map<String, Map<String, String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, String>> entry : elementDefaults.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableMap(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    public String getRootCss() {
        Map<String, String> merged = new LinkedHashMap<>();
        if (fontFamily != null && !fontFamily.isBlank()) {
            merged.put("font-family", fontFamily);
        }
        for (Map.Entry<String, String> f : fonts.entrySet()) {
            merged.put("font-" + f.getKey(), f.getValue());
        }
        for (Map.Entry<String, String> c : customColors.entrySet()) {
            String key = c.getKey();
            // Do not clobber DaisyUI 5 OKLCH --color-* tokens with raw hex unless custom
            if (isCoreDaisyColor(key)) {
                merged.put("color-" + key, DefaultModule.toOklchFunction(c.getValue()));
            } else {
                merged.put("color-" + key, c.getValue());
            }
        }
        merged.putAll(customVars);

        StringBuilder sb = new StringBuilder();
        if (this.module != null) {
            String base = this.module.rootVars();
            if (base != null && !base.isBlank()) {
                sb.append(base);
            }
        }
        if (!merged.isEmpty()) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(":root, [data-theme=\"light\"] { ");
            for (Map.Entry<String, String> entry : merged.entrySet()) {
                sb.append("--").append(entry.getKey()).append(": ").append(entry.getValue()).append("; ");
            }
            sb.append('}');
        }
        String darkCss = getDarkCss();
        if (!darkCss.isEmpty()) {
            if (!sb.isEmpty()) sb.append('\n');
            sb.append(darkCss);
        }
        return sb.toString();
    }

    public String getDarkCss() {
        if (!darkModeEnabled || (darkColors.isEmpty() && darkVars.isEmpty())) {
            return "";
        }
        Map<String, String> resolved = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : darkColors.entrySet()) {
            String key = entry.getKey();
            String hex = entry.getValue();
            String oklch = DefaultModule.toOklchFunction(hex);
            switch (key) {
                case "primary", "secondary", "accent", "neutral", "info", "success", "warning", "error" -> {
                    resolved.put("color-" + key, oklch);
                    resolved.put(key, hex);
                }
                case "background", "base100", "base-100" -> resolved.put("color-base-100", oklch);
                case "surface", "base200", "base-200" -> resolved.put("color-base-200", oklch);
                case "border", "base300", "base-300" -> resolved.put("color-base-300", oklch);
                case "text", "content", "base-content" -> resolved.put("color-base-content", oklch);
                default -> resolved.put("color-" + key, hex);
            }
        }
        resolved.putAll(darkVars);

        StringBuilder sb = new StringBuilder();
        sb.append("[data-theme=\"dark\"] { color-scheme: dark; ");
        for (Map.Entry<String, String> entry : resolved.entrySet()) {
            sb.append("--").append(entry.getKey()).append(": ").append(entry.getValue()).append("; ");
        }
        sb.append('}');
        return sb.toString();
    }

    private static boolean isCoreDaisyColor(String key) {
        return switch (key) {
            case "primary", "secondary", "accent", "neutral", "info", "success", "warning", "error" -> true;
            default -> false;
        };
    }

    public boolean usesDefaultTheme() {
        return useDefaultTheme;
    }

    public void setUsesDefaultIcons() {
        useDefaultIcons = true;
    }

    public boolean usesDefaultIcons() {
        return useDefaultIcons;
    }

    public void setUsesDefaultFont() {
        useDefaultFont = true;
    }

    public boolean usesDefaultFont() {
        return useDefaultFont;
    }

    public StyleModule getStyleModule() {
        return this.module;
    }

}
