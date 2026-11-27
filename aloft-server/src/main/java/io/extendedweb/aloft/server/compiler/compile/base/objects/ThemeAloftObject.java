package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib.BootstrapIcons;
import io.extendedweb.aloft.lib.colors.Colors;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObject;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObjectProperty;
import io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Compiled representation of a {@code theme Name [extends ParentTheme] { ... }} declaration.
 *
 * <p>Supported properties:
 * <ul>
 *   <li>{@code primary}, {@code secondary}, {@code red}, {@code green}, {@code blue}: base palette hex colors</li>
 *   <li>{@code colors}: object literal of named hex color tokens (also overrides base palette keys)</li>
 *   <li>{@code font}: primary font family string or {@code default}</li>
 *   <li>{@code fonts}: object literal of named font families ({@code sans}, {@code mono}, etc.)</li>
 *   <li>{@code icons}: {@code default} or icon pack name (e.g., {@code "bootstrap"})</li>
 *   <li>{@code style} / {@code base}: {@code default} or style module name</li>
 *   <li>{@code vars}: object literal of CSS custom properties ({@code --key: value})</li>
 *   <li>{@code defaults}: object literal mapping element names to default property maps</li>
 * </ul>
 */
public class ThemeAloftObject extends AloftObject {

    private static final String DEFAULT_RED = "#ef4444";
    private static final String DEFAULT_GREEN = "#22c55e";
    private static final String DEFAULT_BLUE = "#3b82f6";
    private static final String DEFAULT_PRIMARY = "#2563eb";
    private static final String DEFAULT_SECONDARY = "#64748b";
    private static final Pattern HEX_COLOR = Pattern.compile("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$");

    private String extendsThemeName;
    private String redHex;
    private String greenHex;
    private String blueHex;
    private String primaryHex;
    private String secondaryHex;
    private String fontFamily;
    private String iconsName;
    private String styleModuleName;
    private boolean useDefaultTheme;
    private boolean useDefaultFont;
    private boolean useDefaultIcons;
    private boolean darkModeEnabled;
    private String defaultMode;
    private String cookieName;
    private Map<String, String> customColors;
    private Map<String, String> darkColors;
    private Map<String, String> fonts;
    private Map<String, String> customVars;
    private Map<String, String> darkVars;
    private Map<String, Map<String, String>> elementDefaults;

    public ThemeAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static ThemeAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.ThemeContext themeCtx = root.get(index).theme();
        if (!__.isset(themeCtx)) return null;
        return new ThemeAloftObject(themeCtx, register, file);
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) { }

    @Override
    public boolean allowsWildcardProperties() {
        return false;
    }

    @Override
    public String namedVar() {
        return "var_name";
    }

    @Override
    public void compile(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        this.extendsThemeName = null;
        this.redHex = DEFAULT_RED;
        this.greenHex = DEFAULT_GREEN;
        this.blueHex = DEFAULT_BLUE;
        this.primaryHex = DEFAULT_PRIMARY;
        this.secondaryHex = DEFAULT_SECONDARY;
        this.fontFamily = null;
        this.iconsName = null;
        this.styleModuleName = "default";
        this.useDefaultTheme = true;
        this.useDefaultFont = true;
        this.useDefaultIcons = false;
        this.darkModeEnabled = true;
        this.defaultMode = "light";
        this.cookieName = "aloft_theme";
        this.customColors = new LinkedHashMap<>();
        this.darkColors = new LinkedHashMap<>();
        this.fonts = new LinkedHashMap<>();
        this.customVars = new LinkedHashMap<>();
        this.darkVars = new LinkedHashMap<>();
        this.elementDefaults = new LinkedHashMap<>();

        AloftParser.ThemeContext themeCtx = (AloftParser.ThemeContext) ctx;
        if (themeCtx.var_name().size() > 1) {
            this.extendsThemeName = themeCtx.var_name(1).getText();
            if (this.extendsThemeName.equals(getName())) {
                new ContextContainer(themeCtx, file).e(
                        "Theme '" + getName() + "' cannot extend itself.",
                        CompilerException.ExceptionType.CRITICAL
                );
            }
            ThemeAloftObject parent = register.getTheme(this.extendsThemeName);
            if (parent == null) {
                new ContextContainer(themeCtx, file).e(
                        "Theme '" + getName() + "' extends unknown theme '" + this.extendsThemeName + "'.",
                        CompilerException.ExceptionType.CRITICAL
                );
            } else {
                inheritFrom(parent);
            }
        }

        parseVariables(syntax, register);
        parseProperties(syntax, register);

        register.registerTheme(this, new ContextContainer(ctx, file));
        register.register(ThemeAloftObject.class, this, new ContextContainer(ctx, file));
    }

    private void inheritFrom(ThemeAloftObject parent) {
        this.redHex = parent.redHex;
        this.greenHex = parent.greenHex;
        this.blueHex = parent.blueHex;
        this.primaryHex = parent.primaryHex;
        this.secondaryHex = parent.secondaryHex;
        this.fontFamily = parent.fontFamily;
        this.iconsName = parent.iconsName;
        this.styleModuleName = parent.styleModuleName;
        this.useDefaultTheme = parent.useDefaultTheme;
        this.useDefaultFont = parent.useDefaultFont;
        this.useDefaultIcons = parent.useDefaultIcons;
        this.darkModeEnabled = parent.darkModeEnabled;
        this.defaultMode = parent.defaultMode;
        this.cookieName = parent.cookieName;
        this.customColors.putAll(parent.customColors);
        this.darkColors.putAll(parent.darkColors);
        this.fonts.putAll(parent.fonts);
        this.customVars.putAll(parent.customVars);
        this.darkVars.putAll(parent.darkVars);
        for (Map.Entry<String, Map<String, String>> entry : parent.elementDefaults.entrySet()) {
            this.elementDefaults.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
        }
    }

    @Override
    public void parseProperties(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        Set<String> seen = new LinkedHashSet<>();
        for (AloftParser.SyntaxContext stmt : syntax) {
            if (__.isset(stmt.STATEMENT_END())) continue;
            AloftParser.PropertyContext pCtx = stmt.property();
            if (!__.isset(pCtx)) continue;

            String propName = pCtx.property_name().getText();
            AloftParser.Property_valueContext valCtx = pCtx.property_value();
            ContextContainer errCtx = new ContextContainer(pCtx, file);

            if (!seen.add(propName)) {
                errCtx.e("Duplicate property '" + propName + "' in theme " + getName() + ".", CompilerException.ExceptionType.CRITICAL);
                continue;
            }

            switch (propName) {
                case "primary" -> {
                    this.primaryHex = requireHexColor(valCtx, errCtx, "primary");
                    this.customColors.put("primary", this.primaryHex);
                }
                case "secondary" -> {
                    this.secondaryHex = requireHexColor(valCtx, errCtx, "secondary");
                    this.customColors.put("secondary", this.secondaryHex);
                }
                case "red" -> {
                    this.redHex = requireHexColor(valCtx, errCtx, "red");
                    this.customColors.put("red", this.redHex);
                }
                case "green" -> {
                    this.greenHex = requireHexColor(valCtx, errCtx, "green");
                    this.customColors.put("green", this.greenHex);
                }
                case "blue" -> {
                    this.blueHex = requireHexColor(valCtx, errCtx, "blue");
                    this.customColors.put("blue", this.blueHex);
                }
                case "colors" -> parseColorsObject(valCtx, errCtx);
                case "dark" -> parseDarkColorsObject(valCtx, errCtx);
                case "darkVars" -> {
                    this.darkModeEnabled = true;
                    parseStringMapObject(valCtx, errCtx, "darkVars", this.darkVars);
                }
                case "darkMode" -> this.darkModeEnabled = Boolean.parseBoolean(requireScalar(valCtx, errCtx, "darkMode"));
                case "defaultMode" -> {
                    String m = requireScalar(valCtx, errCtx, "defaultMode").toLowerCase();
                    if (!m.equals("light") && !m.equals("dark") && !m.equals("system")) {
                        errCtx.e("Theme 'defaultMode' must be 'light', 'dark', or 'system'; got: " + m, CompilerException.ExceptionType.CRITICAL);
                    } else {
                        this.defaultMode = m;
                    }
                }
                case "cookieName" -> this.cookieName = requireScalar(valCtx, errCtx, "cookieName");
                case "font" -> {
                    if (__.isset(valCtx.DEFAULT_KEYWORD())) {
                        this.useDefaultFont = true;
                        this.fontFamily = null;
                    } else {
                        this.useDefaultFont = false;
                        this.fontFamily = requireScalar(valCtx, errCtx, "font");
                    }
                }
                case "fonts" -> parseStringMapObject(valCtx, errCtx, "fonts", this.fonts);
                case "icons" -> {
                    if (__.isset(valCtx.DEFAULT_KEYWORD())) {
                        this.useDefaultIcons = true;
                        this.iconsName = "default";
                    } else {
                        this.iconsName = requireScalar(valCtx, errCtx, "icons");
                        this.useDefaultIcons = "default".equalsIgnoreCase(this.iconsName) || "bootstrap".equalsIgnoreCase(this.iconsName);
                    }
                }
                case "style", "base" -> {
                    if (__.isset(valCtx.DEFAULT_KEYWORD())) {
                        this.useDefaultTheme = true;
                        this.styleModuleName = "default";
                    } else {
                        this.styleModuleName = requireScalar(valCtx, errCtx, propName);
                        this.useDefaultTheme = "default".equalsIgnoreCase(this.styleModuleName);
                    }
                }
                case "vars" -> parseStringMapObject(valCtx, errCtx, "vars", this.customVars);
                case "defaults" -> parseElementDefaults(valCtx, errCtx);
                default -> errCtx.e(
                        "Unknown property '" + propName + "' in theme " + getName() + ".",
                        CompilerException.ExceptionType.CRITICAL
                );
            }
        }
    }

    private void parseColorsObject(AloftParser.Property_valueContext valCtx, ContextContainer errCtx) throws CompilerException {
        if (!__.isset(valCtx.object_literal())) {
            errCtx.e("Property 'colors' in theme " + getName() + " must be an object literal { key: \"#hex\" }.", CompilerException.ExceptionType.CRITICAL);
            return;
        }
        for (AloftParser.Object_entryContext entry : valCtx.object_literal().object_entry()) {
            String key = extractEntryKey(entry);
            String hex = requireHexColor(entry.property_value(), new ContextContainer(entry, file), "colors." + key);
            this.customColors.put(key, hex);
            switch (key) {
                case "primary" -> this.primaryHex = hex;
                case "secondary" -> this.secondaryHex = hex;
                case "red" -> this.redHex = hex;
                case "green" -> this.greenHex = hex;
                case "blue" -> this.blueHex = hex;
                default -> { }
            }
        }
    }

    private void parseDarkColorsObject(AloftParser.Property_valueContext valCtx, ContextContainer errCtx) throws CompilerException {
        if (!__.isset(valCtx.object_literal())) {
            errCtx.e("Property 'dark' in theme " + getName() + " must be an object literal { key: \"#hex\" }.", CompilerException.ExceptionType.CRITICAL);
            return;
        }
        this.darkModeEnabled = true;
        for (AloftParser.Object_entryContext entry : valCtx.object_literal().object_entry()) {
            String key = extractEntryKey(entry);
            String hex = requireHexColor(entry.property_value(), new ContextContainer(entry, file), "dark." + key);
            this.darkColors.put(key, hex);
        }
    }

    private void parseStringMapObject(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName, Map<String, String> target) throws CompilerException {
        if (!__.isset(valCtx.object_literal())) {
            errCtx.e("Property '" + propName + "' in theme " + getName() + " must be an object literal.", CompilerException.ExceptionType.CRITICAL);
            return;
        }
        for (AloftParser.Object_entryContext entry : valCtx.object_literal().object_entry()) {
            String key = extractEntryKey(entry);
            String val = requireScalar(entry.property_value(), new ContextContainer(entry, file), propName + "." + key);
            target.put(key, val);
        }
    }

    private void parseElementDefaults(AloftParser.Property_valueContext valCtx, ContextContainer errCtx) throws CompilerException {
        if (!__.isset(valCtx.object_literal())) {
            errCtx.e("Property 'defaults' in theme " + getName() + " must be an object literal mapping element names to property maps.", CompilerException.ExceptionType.CRITICAL);
            return;
        }
        for (AloftParser.Object_entryContext entry : valCtx.object_literal().object_entry()) {
            String elementName = extractEntryKey(entry);
            AloftParser.Property_valueContext nested = entry.property_value();
            if (!__.isset(nested.object_literal())) {
                new ContextContainer(entry, file).e(
                        "Theme default entry '" + elementName + "' must be an object literal of property defaults.",
                        CompilerException.ExceptionType.CRITICAL
                );
                continue;
            }
            Map<String, String> propMap = this.elementDefaults.computeIfAbsent(elementName, k -> new LinkedHashMap<>());
            for (AloftParser.Object_entryContext propEntry : nested.object_literal().object_entry()) {
                String k = extractEntryKey(propEntry);
                String v = requireScalar(propEntry.property_value(), new ContextContainer(propEntry, file), "defaults." + elementName + "." + k);
                propMap.put(k, v);
            }
        }
    }

    public AloftTheme buildTheme() {
        AloftTheme theme = new AloftTheme(getName());
        theme.setExtendsTheme(this.extendsThemeName);
        if (this.useDefaultTheme) {
            theme.setUsesDefaultTheme();
        }
        if (this.useDefaultFont) {
            theme.setUsesDefaultFont();
        }
        if (this.useDefaultIcons) {
            theme.setUsesDefaultIcons();
            theme.setIconModule(new BootstrapIcons());
        }
        if (this.fontFamily != null) {
            theme.setFontFamily(this.fontFamily);
        }
        if (this.iconsName != null) {
            theme.setIconsName(this.iconsName);
        }
        theme.setColors(new Colors(this.redHex, this.greenHex, this.blueHex, this.primaryHex, this.secondaryHex));
        theme.setDarkModeEnabled(this.darkModeEnabled);
        theme.setDefaultMode(this.defaultMode);
        theme.setCookieName(this.cookieName);
        for (Map.Entry<String, String> c : this.customColors.entrySet()) {
            theme.putCustomColor(c.getKey(), c.getValue());
        }
        for (Map.Entry<String, String> dc : this.darkColors.entrySet()) {
            theme.putDarkColor(dc.getKey(), dc.getValue());
        }
        for (Map.Entry<String, String> f : this.fonts.entrySet()) {
            theme.putFont(f.getKey(), f.getValue());
        }
        for (Map.Entry<String, String> v : this.customVars.entrySet()) {
            theme.putVar(v.getKey(), v.getValue());
        }
        for (Map.Entry<String, String> dv : this.darkVars.entrySet()) {
            theme.putDarkVar(dv.getKey(), dv.getValue());
        }
        for (Map.Entry<String, Map<String, String>> e : this.elementDefaults.entrySet()) {
            for (Map.Entry<String, String> prop : e.getValue().entrySet()) {
                theme.putElementDefault(e.getKey(), prop.getKey(), prop.getValue());
            }
        }
        return theme;
    }

    public String getExtendsThemeName() { return extendsThemeName; }
    public String getPrimaryHex() { return primaryHex; }
    public String getSecondaryHex() { return secondaryHex; }
    public String getRedHex() { return redHex; }
    public String getGreenHex() { return greenHex; }
    public String getBlueHex() { return blueHex; }
    public String getFontFamily() { return fontFamily; }
    public String getIconsName() { return iconsName; }
    public String getStyleModuleName() { return styleModuleName; }
    public Map<String, String> getCustomColors() { return Collections.unmodifiableMap(customColors); }
    public Map<String, String> getDarkColors() { return Collections.unmodifiableMap(darkColors); }
    public Map<String, String> getDarkVars() { return Collections.unmodifiableMap(darkVars); }
    public boolean isDarkModeEnabled() { return darkModeEnabled; }
    public String getDefaultMode() { return defaultMode; }
    public String getCookieName() { return cookieName; }
    public Map<String, String> getFonts() { return Collections.unmodifiableMap(fonts); }
    public Map<String, String> getCustomVars() { return Collections.unmodifiableMap(customVars); }
    public Map<String, Map<String, String>> getElementDefaults() { return Collections.unmodifiableMap(elementDefaults); }

    @Override
    public ArrayList<String> imports() {
        ArrayList<String> list = new ArrayList<>();
        list.add("io.extendedweb.aloft.lib.lang.structure.AloftTheme");
        return list;
    }

    @Override
    public String extendsClassName() {
        return "AloftTheme";
    }

    @Override
    public String[] constructorArgs() {
        return new String[0];
    }

    public static String getMethod() { return "theme"; }
    public static Class<?> getContextClass() { return AloftParser.ThemeContext.class; }
    public static Class<?> getObjectClass() { return AloftTheme.class; }

    private static String extractEntryKey(AloftParser.Object_entryContext entry) {
        if (__.isset(entry.property_name())) {
            return entry.property_name().getText();
        }
        return unquote(entry.string().getText());
    }

    private static String requireHexColor(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName) throws CompilerException {
        String raw = extractScalar(valCtx);
        if (raw == null || !HEX_COLOR.matcher(raw.trim()).matches()) {
            errCtx.e("Theme color '" + propName + "' must be a valid hex color (#RGB, #RRGGBB, or #RRGGBBAA); got: " + valCtx.getText(),
                    CompilerException.ExceptionType.CRITICAL);
            return DEFAULT_PRIMARY;
        }
        return raw.trim();
    }

    private static String requireScalar(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName) throws CompilerException {
        String val = extractScalar(valCtx);
        if (val == null || val.isBlank()) {
            errCtx.e("Property '" + propName + "' expects a scalar value (string, number, boolean, or identifier).",
                    CompilerException.ExceptionType.CRITICAL);
            return "";
        }
        return val;
    }

    private static String extractScalar(AloftParser.Property_valueContext valCtx) {
        if (!__.isset(valCtx)) return null;
        if (__.isset(valCtx.DEFAULT_KEYWORD())) return valCtx.DEFAULT_KEYWORD().getText();
        if (__.isset(valCtx.path())) return valCtx.path().getText();
        if (__.isset(valCtx.expression()) && valCtx.expression() instanceof AloftParser.PrimaryExprContext p) {
            AloftParser.PrimaryContext primary = p.primary();
            if (__.isset(primary.literal())) {
                if (__.isset(primary.literal().string())) return unquote(primary.literal().string().getText());
                return primary.literal().getText();
            }
            if (__.isset(primary.html_element())) {
                // Allows unquoted hex colors like #ff00aa that lex as HTML_ELEMENT
                return primary.html_element().getText();
            }
            if (__.isset(primary.var_name())) {
                return primary.var_name().getText();
            }
        }
        return null;
    }

    private static String unquote(String raw) {
        if (raw == null || raw.length() < 2) return raw;
        char first = raw.charAt(0);
        char last = raw.charAt(raw.length() - 1);
        if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
            return raw.substring(1, raw.length() - 1);
        }
        return raw;
    }
}
