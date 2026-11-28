package io.extendedweb.aloft.server.compiler.compile.base.objects;

import com.fortrow.jflux.todash.__;
import org.antlr.v4.runtime.ParserRuleContext;
import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.application.cache.RouteCache;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.BuildConfig;
import io.extendedweb.aloft.lib.lang.types.t.NamedT;
import io.extendedweb.aloft.lib.lang.types.t.PathT;
import io.extendedweb.aloft.lib.lang.types.t.StringT;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObject;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftObjectProperty;
import io.extendedweb.aloft.server.compiler.compile.supporting.ContextContainer;
import io.extendedweb.aloft.server.compiler.exceptions.CompilerException;
import io.extendedweb.aloft.server.grammar.antlr.AloftParser;

import java.io.File;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Compiled representation of the singleton {@code ::project} entrypoint block.
 *
 * <p>Supported properties:
 * <ul>
 *   <li>{@code name}: display name string (defaults to the {@code ::project} identifier)</li>
 *   <li>{@code routes}: single route group identifier or array of route group identifiers</li>
 *   <li>{@code context}: base URL context path (defaults to {@code "/"})</li>
 *   <li>{@code theme}: default theme identifier or name</li>
 *   <li>{@code version}: project version string</li>
 *   <li>{@code mode}: runtime mode ({@code "debug"} / {@code "production"})</li>
 *   <li>{@code favicon}: default favicon path</li>
 *   <li>{@code modules}: single module identifier or array of module identifiers</li>
 * </ul>
 */
public class ProjectAloftObject extends AloftObject {

    private String displayName;
    private String buildType;
    private String contextPath;
    private String version;
    private String mode;
    private String themeName;
    private String faviconPath;
    private String settingsPath;
    private String styleFramework;
    private String backendMode;
    private Boolean mobileWebOverride;
    private List<String> routeGroupNames;
    private List<String> moduleNames;
    private List<String> declaredTargets;
    private Map<String, Object> backendOverrides;
    private Map<String, Object> webOverrides;
    private Map<String, Object> dockerOverrides;
    private Map<String, Object> desktopOverrides;
    private Map<String, Object> androidOverrides;
    private Map<String, Object> iosOverrides;

    public ProjectAloftObject(ParserRuleContext ctx, CompiledObjectsRegister register, File file) throws CompilerException {
        super(ctx, register, file);
    }

    public static ProjectAloftObject createIf(List<AloftParser.SyntaxContext> root, CompiledObjectsRegister register, int index, File file) throws CompilerException {
        AloftParser.ProjectContext projectCtx = root.get(index).project();
        if (!__.isset(projectCtx)) return null;
        return new ProjectAloftObject(projectCtx, register, file);
    }

    @Override
    public void properties(ArrayList<AloftObjectProperty> properties) {
        properties.add(new AloftObjectProperty("name", new StringT(), register, false));
        properties.add(new AloftObjectProperty("routes", new NamedT(), register, false));
        properties.add(new AloftObjectProperty("context", new PathT(), register, false));
        properties.add(new AloftObjectProperty("theme", new NamedT(), register, false));
        properties.add(new AloftObjectProperty("version", new StringT(), register, false));
        properties.add(new AloftObjectProperty("mode", new StringT(), register, false));
        properties.add(new AloftObjectProperty("favicon", new PathT(), register, false));
        properties.add(new AloftObjectProperty("modules", new NamedT(), register, false));
    }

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
        this.displayName = getName();
        this.buildType = null;
        this.contextPath = "/";
        this.settingsPath = null;
        this.styleFramework = null;
        this.backendMode = null;
        this.mobileWebOverride = null;
        this.routeGroupNames = new ArrayList<>();
        this.moduleNames = new ArrayList<>();
        this.declaredTargets = new ArrayList<>();
        this.backendOverrides = new LinkedHashMap<>();
        this.webOverrides = new LinkedHashMap<>();
        this.dockerOverrides = new LinkedHashMap<>();
        this.desktopOverrides = new LinkedHashMap<>();
        this.androidOverrides = new LinkedHashMap<>();
        this.iosOverrides = new LinkedHashMap<>();

        parseVariables(syntax, register);
        parseFunctions(syntax, register);
        parseProperties(syntax, register);

        // Validate referenced route groups exist in the compile register
        for (String groupName : this.routeGroupNames) {
            if (!register.hasRouteGroup(groupName)) {
                new ContextContainer(ctx, file).e(
                        "Project '" + getName() + "' references unknown route group '" + groupName + "'.",
                        CompilerException.ExceptionType.CRITICAL
                );
            }
        }

        register.registerProject(this, new ContextContainer(ctx, file));
        register.register(ProjectAloftObject.class, this, new ContextContainer(ctx, file));
    }

    @Override
    public void parseProperties(List<AloftParser.SyntaxContext> syntax, CompiledObjectsRegister register) throws CompilerException {
        Set<String> seen = new LinkedHashSet<>();
        for (AloftParser.SyntaxContext stmt : syntax) {
            AloftParser.PropertyContext pCtx = stmt.property();
            if (!__.isset(pCtx)) continue;

            String propName = pCtx.property_name().getText();
            AloftParser.Property_valueContext valCtx = pCtx.property_value();
            ContextContainer container = new ContextContainer(pCtx, file);

            if (!seen.add(propName)) {
                container.e("Duplicate property '" + propName + "' in ::project " + getName() + ".", CompilerException.ExceptionType.CRITICAL);
                continue;
            }

            switch (propName) {
                case "name" -> this.displayName = requireStringOrIdent(valCtx, container, "name");
                case "target", "buildType", "build-type" -> {
                    String rawType = requireStringOrIdent(valCtx, container, propName);
                    String norm = rawType == null ? "" : rawType.trim().toLowerCase(java.util.Locale.ROOT);
                    if ("docker".equals(norm)) {
                        container.e(
                                "Docker is a rapid deployment export of the Java server build (use `aloft build --targets backend,docker`), not a separate ::project build type.",
                                CompilerException.ExceptionType.CRITICAL
                        );
                    } else if (!Set.of("default", "web", "backend", "desktop", "android", "ios", "mobile").contains(norm)) {
                        container.e(
                                "Unknown build type '" + rawType + "' in ::project " + getName()
                                        + ". Supported build types: web, backend, desktop, android, ios, mobile, default.",
                                CompilerException.ExceptionType.CRITICAL
                        );
                    } else {
                        this.buildType = norm;
                    }
                }
                case "context" -> this.contextPath = normalizeContext(requirePathOrString(valCtx, container, "context"));
                case "version" -> this.version = requireStringOrIdent(valCtx, container, "version");
                case "mode" -> this.mode = requireStringOrIdent(valCtx, container, "mode");
                case "theme" -> this.themeName = requireStringOrIdent(valCtx, container, "theme");
                case "favicon" -> this.faviconPath = requirePathOrString(valCtx, container, "favicon");
                case "settings" -> this.settingsPath = requirePathOrString(valCtx, container, "settings");
                case "styleFramework", "style" -> this.styleFramework = requireStringOrIdent(valCtx, container, propName);
                case "backendMode" -> this.backendMode = requireStringOrIdent(valCtx, container, "backendMode");
                case "mobileWeb" -> this.mobileWebOverride = Boolean.parseBoolean(requireStringOrIdent(valCtx, container, "mobileWeb"));
                case "routes" -> this.routeGroupNames.addAll(extractIdentifierList(valCtx, container, "routes"));
                case "modules" -> this.moduleNames.addAll(extractIdentifierList(valCtx, container, "modules"));
                case "targets" -> this.declaredTargets.addAll(extractIdentifierList(valCtx, container, "targets"));
                case "backend" -> this.backendOverrides.putAll(extractObjectLiteral(valCtx));
                case "web" -> this.webOverrides.putAll(extractObjectLiteral(valCtx));
                case "docker" -> this.dockerOverrides.putAll(extractObjectLiteral(valCtx));
                case "desktop" -> this.desktopOverrides.putAll(extractObjectLiteral(valCtx));
                case "android" -> this.androidOverrides.putAll(extractObjectLiteral(valCtx));
                case "ios" -> this.iosOverrides.putAll(extractObjectLiteral(valCtx));
                default -> container.e(
                        "Unknown property '" + propName + "' in ::project " + getName() + ".",
                        CompilerException.ExceptionType.CRITICAL
                );
            }
        }
    }

    public RouteCache buildRouteCache() {
        if (!routeGroupNames.isEmpty()) {
            return register.getRouteCache(routeGroupNames);
        }
        return register.getRouteCache();
    }

    public BuildConfig resolveBuildConfig(AppConfig config) {
        BuildConfig bc = config != null ? config.getBuildConfig() : new BuildConfig();
        if (this.styleFramework != null && !this.styleFramework.isBlank()) {
            bc.setStyleFramework(this.styleFramework);
        }
        if (this.declaredTargets != null && !this.declaredTargets.isEmpty()) {
            bc.selectTargets(this.declaredTargets);
        }
        if (this.backendMode != null && !this.backendMode.isBlank()) {
            bc.getBackend().setMode(this.backendMode);
        }
        if (this.mobileWebOverride != null) {
            bc.getWeb().setMobileWeb(this.mobileWebOverride);
            if (this.mobileWebOverride) bc.getWeb().setPwa(true);
        }
        if (this.backendOverrides != null && !this.backendOverrides.isEmpty()) bc.applyBackendMap(this.backendOverrides);
        if (this.webOverrides != null && !this.webOverrides.isEmpty()) bc.applyWebMap(this.webOverrides);
        if (this.dockerOverrides != null && !this.dockerOverrides.isEmpty()) bc.applyDockerMap(this.dockerOverrides);
        if (this.desktopOverrides != null && !this.desktopOverrides.isEmpty()) bc.applyDesktopMap(this.desktopOverrides);
        if (this.androidOverrides != null && !this.androidOverrides.isEmpty()) bc.applyAndroidMap(this.androidOverrides);
        if (this.iosOverrides != null && !this.iosOverrides.isEmpty()) bc.applyIosMap(this.iosOverrides);
        return bc;
    }

    public _AloftProject buildProject(AppConfig config) {
        if (config != null) {
            config.applyProjectOverrides(displayName, version, mode);
        }
        BuildConfig resolvedBuild = resolveBuildConfig(config);
        RouteCache routeCache = buildRouteCache();
        _AloftProject built = new _AloftProject(
                getName(),
                displayName,
                contextPath,
                version,
                mode,
                themeName,
                faviconPath,
                routeGroupNames,
                moduleNames,
                config,
                routeCache
        );
        built.setBuildConfig(resolvedBuild);
        ThemeAloftObject themeObj = getResolvedTheme();
        if (themeObj != null) {
            built.setTheme(themeObj.buildTheme());
        }
        return built;
    }

    public String getSettingsPath() { return settingsPath; }
    public List<String> getDeclaredTargets() { return declaredTargets == null ? Collections.emptyList() : Collections.unmodifiableList(declaredTargets); }

    private static Map<String, Object> extractObjectLiteral(AloftParser.Property_valueContext valCtx) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (!__.isset(valCtx) || !__.isset(valCtx.object_literal())) return map;
        for (AloftParser.Object_entryContext entry : valCtx.object_literal().object_entry()) {
            String key = __.isset(entry.property_name()) ? entry.property_name().getText() : unquote(entry.string().getText());
            AloftParser.Property_valueContext ev = entry.property_value();
            if (__.isset(ev.array())) {
                List<String> list = new ArrayList<>();
                for (AloftParser.Property_valueContext item : ev.array().property_value()) {
                    String s = extractAnyScalar(item);
                    if (s != null) list.add(s);
                }
                map.put(key, list);
            } else if (__.isset(ev.object_literal())) {
                map.put(key, extractObjectLiteral(ev));
            } else {
                String scalar = extractAnyScalar(ev);
                if (scalar != null) map.put(key, scalar);
            }
        }
        return map;
    }

    private static String extractAnyScalar(AloftParser.Property_valueContext valCtx) {
        String s = extractSingleScalar(valCtx);
        if (s != null) return s;
        if (__.isset(valCtx) && __.isset(valCtx.expression()) && valCtx.expression() instanceof AloftParser.PrimaryExprContext p) {
            if (__.isset(p.primary().literal())) {
                return unquote(p.primary().literal().getText());
            }
        }
        return __.isset(valCtx) ? unquote(valCtx.getText()) : null;
    }

    public ThemeAloftObject getResolvedTheme() {
        if (themeName == null || register == null) return null;
        return register.getTheme(themeName);
    }

    public String getDisplayName() { return displayName; }
    public String getBuildType() { return buildType; }
    public String getNormalizedBuildType() {
        return (buildType == null || buildType.isBlank()) ? "default" : buildType.trim().toLowerCase(java.util.Locale.ROOT);
    }
    public String getContextPath() { return contextPath; }
    public String getVersion() { return version; }
    public String getMode() { return mode; }
    public String getThemeName() { return themeName; }
    public String getFaviconPath() { return faviconPath; }
    public List<String> getRouteGroupNames() { return Collections.unmodifiableList(routeGroupNames); }
    public List<String> getModuleNames() { return Collections.unmodifiableList(moduleNames); }

    @Override
    public ArrayList<String> imports() {
        ArrayList<String> imports = new ArrayList<>();
        imports.add("io.extendedweb.aloft.lib._AloftProject");
        imports.add("io.extendedweb.aloft.lib.application.config.AppConfig");
        return imports;
    }

    @Override
    public String extendsClassName() {
        return "_AloftProject";
    }

    @Override
    public String[] constructorArgs() {
        return new String[]{
                "new String[]{\"" + escape(displayName) + "\", \"" + escape(contextPath) + "\"}"
        };
    }

    public static String getMethod() {
        return "project";
    }

    public static Class<?> getContextClass() {
        return AloftParser.ProjectContext.class;
    }

    public static Class<?> getObjectClass() {
        return _AloftProject.class;
    }

    private static String requireStringOrIdent(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName) throws CompilerException {
        String extracted = extractSingleScalar(valCtx);
        if (extracted == null || extracted.isBlank()) {
            errCtx.e("Property '" + propName + "' expects a string or identifier value.", CompilerException.ExceptionType.CRITICAL);
        }
        return extracted;
    }

    private static String requirePathOrString(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName) throws CompilerException {
        if (__.isset(valCtx.path())) {
            return valCtx.path().getText();
        }
        String extracted = extractSingleScalar(valCtx);
        if (extracted == null || extracted.isBlank()) {
            errCtx.e("Property '" + propName + "' expects a path or string value.", CompilerException.ExceptionType.CRITICAL);
        }
        return extracted;
    }

    private static List<String> extractIdentifierList(AloftParser.Property_valueContext valCtx, ContextContainer errCtx, String propName) throws CompilerException {
        List<String> items = new ArrayList<>();
        if (__.isset(valCtx.array())) {
            for (AloftParser.Property_valueContext elem : valCtx.array().property_value()) {
                String v = extractSingleScalar(elem);
                if (v == null || v.isBlank()) {
                    errCtx.e("Property '" + propName + "' array contains an invalid entry.", CompilerException.ExceptionType.CRITICAL);
                }
                items.add(v);
            }
            return items;
        }
        String single = extractSingleScalar(valCtx);
        if (single == null || single.isBlank()) {
            errCtx.e("Property '" + propName + "' expects an identifier or array of identifiers.", CompilerException.ExceptionType.CRITICAL);
        }
        items.add(single);
        return items;
    }

    private static String extractSingleScalar(AloftParser.Property_valueContext valCtx) {
        if (!__.isset(valCtx)) return null;
        if (__.isset(valCtx.DEFAULT_KEYWORD())) {
            return valCtx.DEFAULT_KEYWORD().getText();
        }
        if (__.isset(valCtx.path())) {
            return valCtx.path().getText();
        }
        if (__.isset(valCtx.expression()) && valCtx.expression() instanceof AloftParser.PrimaryExprContext p) {
            AloftParser.PrimaryContext primary = p.primary();
            if (__.isset(primary.literal()) && __.isset(primary.literal().string())) {
                return unquote(primary.literal().string().getText());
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

    private static String normalizeContext(String raw) {
        if (raw == null || raw.isBlank() || "/".equals(raw.trim())) return "/";
        String c = raw.trim();
        if (!c.startsWith("/")) c = "/" + c;
        while (c.length() > 1 && c.endsWith("/")) c = c.substring(0, c.length() - 1);
        return c;
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

}
