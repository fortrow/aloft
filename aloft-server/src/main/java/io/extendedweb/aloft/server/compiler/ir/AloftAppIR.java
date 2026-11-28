package io.extendedweb.aloft.server.compiler.ir;

import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.application.cache.RouteCache;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.BuildConfig;
import io.extendedweb.aloft.lib.application.config.RoutesConfig;
import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.AloftFunctionContainer;
import io.extendedweb.aloft.server.compiler.compile.base.objects.*;
import io.extendedweb.aloft.server.compiler.compile.base.register.CompiledObjectsRegister;
import io.extendedweb.aloft.server.compiler.compile.supporting.AloftVariable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Canonical cross-target Intermediate Representation produced once from a compiled Aloft project.
 * Consumed by every compilation backend: AOT Java Backend/Web, Docker, Desktop (Windows/Linux),
 * Native Android Java, and Native Apple SwiftUI (iOS + macOS).
 */
public final class AloftAppIR {

    public static final class ComponentIR {
        private final String name;
        private final boolean layout;
        private final List<AloftVariable> declaredVars;
        private final UiNodeIR rootNode;
        private final List<AloftFunctionContainer> frontendUpdates;
        private final List<AloftFunctionContainer> backendUpdates;
        private final List<AloftFunctionContainer> callableFunctions;
        private final List<AloftFunctionContainer> helperFunctions;
        private final ComponentAloftObject source;

        public ComponentIR(ComponentAloftObject comp, CompiledObjectsRegister register) {
            this.name = comp.getName();
            this.layout = comp.isLayout();
            this.declaredVars = comp.getDeclaredVariables();
            this.rootNode = UiNodeIR.from(comp.getMountNode(), register);
            List<AloftFunctionContainer> fe = new ArrayList<>();
            List<AloftFunctionContainer> be = new ArrayList<>();
            List<AloftFunctionContainer> call = new ArrayList<>();
            List<AloftFunctionContainer> help = new ArrayList<>();
            for (AloftFunctionContainer fn : comp.getFunctionContainers()) {
                if (fn.isFrontendUpdate()) fe.add(fn);
                else if (fn.isBackendUpdate()) be.add(fn);
                else if (fn.isCallable()) call.add(fn);
                else help.add(fn);
            }
            this.frontendUpdates = Collections.unmodifiableList(fe);
            this.backendUpdates = Collections.unmodifiableList(be);
            this.callableFunctions = Collections.unmodifiableList(call);
            this.helperFunctions = Collections.unmodifiableList(help);
            this.source = comp;
        }

        public String getName() { return name; }
        public boolean isLayout() { return layout; }
        public List<AloftVariable> getDeclaredVars() { return declaredVars; }
        public UiNodeIR getRootNode() { return rootNode; }
        public List<AloftFunctionContainer> getFrontendUpdates() { return frontendUpdates; }
        public List<AloftFunctionContainer> getBackendUpdates() { return backendUpdates; }
        public List<AloftFunctionContainer> getCallableFunctions() { return callableFunctions; }
        public List<AloftFunctionContainer> getHelperFunctions() { return helperFunctions; }
        public ComponentAloftObject getSource() { return source; }
    }

    public static final class PageIR {
        private final String name;
        private final String title;
        private final String favicon;
        private final String layoutName;
        private final String themeName;
        private final Map<String, String> meta;
        private final List<String> middlewareNames;
        private final UiNodeIR childNode;
        private final UiNodeIR wrappedNode;
        private final List<AloftFunctionContainer> frontendUpdates;
        private final List<AloftFunctionContainer> backendUpdates;
        private final PageAloftObject source;

        public PageIR(PageAloftObject page, Map<String, ComponentIR> components, CompiledObjectsRegister register) {
            this.name = page.getName();
            this.title = page.getTitle() != null ? page.getTitle() : page.getName();
            this.favicon = page.getFavicon();
            this.layoutName = page.getLayoutName();
            this.themeName = page.getThemeName();
            this.meta = page.getMeta();
            this.middlewareNames = page.getMiddlewareNames();
            this.childNode = UiNodeIR.from(page.getMountNode(), register);
            UiNodeIR wrapped = this.childNode;
            if (this.layoutName != null && components.containsKey(this.layoutName)) {
                UiNodeIR layoutRoot = components.get(this.layoutName).getRootNode();
                if (layoutRoot != null) {
                    wrapped = layoutRoot.injectIntoSlot(this.childNode);
                }
            }
            this.wrappedNode = wrapped;
            List<AloftFunctionContainer> fe = new ArrayList<>();
            List<AloftFunctionContainer> be = new ArrayList<>();
            for (AloftFunctionContainer fn : page.getFunctionContainers()) {
                if (fn.isFrontendUpdate()) fe.add(fn);
                else if (fn.isBackendUpdate()) be.add(fn);
            }
            this.frontendUpdates = Collections.unmodifiableList(fe);
            this.backendUpdates = Collections.unmodifiableList(be);
            this.source = page;
        }

        public String getName() { return name; }
        public String getTitle() { return title; }
        public String getFavicon() { return favicon; }
        public String getLayoutName() { return layoutName; }
        public String getThemeName() { return themeName; }
        public Map<String, String> getMeta() { return meta; }
        public List<String> getMiddlewareNames() { return middlewareNames; }
        public UiNodeIR getChildNode() { return childNode; }
        public UiNodeIR getWrappedNode() { return wrappedNode; }
        public List<AloftFunctionContainer> getFrontendUpdates() { return frontendUpdates; }
        public List<AloftFunctionContainer> getBackendUpdates() { return backendUpdates; }
        public PageAloftObject getSource() { return source; }
    }

    public static final class RouteIR {
        private final String method;
        private final String path;
        private final Route.RouteTargetType targetType;
        private final String targetName;
        private final String routeGroup;

        public RouteIR(Route route) {
            this.method = route.getRequestTypeString();
            this.path = route.getPath().getPathString();
            this.targetType = route.getTargetType();
            this.targetName = route.getTargetName();
            this.routeGroup = route.getRouteGroup();
        }

        public String getMethod() { return method; }
        public String getPath() { return path; }
        public Route.RouteTargetType getTargetType() { return targetType; }
        public String getTargetName() { return targetName; }
        public String getRouteGroup() { return routeGroup; }
    }

    private final String projectId;
    private final String displayName;
    private final String packageName;
    private final String version;
    private final String contextPath;
    private final BuildConfig buildConfig;
    private final ThemeIR theme;
    private final AloftTheme runtimeTheme;
    private final List<ModelAloftObject> models;
    private final List<QueryAloftObject> queries;
    private final List<ClassAloftObject> allClasses;
    private final List<ClassAloftObject> frontendClasses;
    private final List<CallableAloftObject> callables;
    private final Map<String, ComponentIR> components;
    private final Map<String, PageIR> pages;
    private final List<RouteIR> routes;
    private final String precompiledClassesJs;
    private final String precompiledUpdatesJs;
    private final Map<String, HashMap<String, Object>> dbConfigs;
    private final CompiledObjectsRegister register;
    private final RoutesConfig endpoints;
    private final AloftModuleRegistry moduleRegistry;

    private AloftAppIR(
            String projectId,
            String displayName,
            String packageName,
            String version,
            String contextPath,
            BuildConfig buildConfig,
            ThemeIR theme,
            AloftTheme runtimeTheme,
            List<ModelAloftObject> models,
            List<QueryAloftObject> queries,
            List<ClassAloftObject> allClasses,
            List<ClassAloftObject> frontendClasses,
            List<CallableAloftObject> callables,
            Map<String, ComponentIR> components,
            Map<String, PageIR> pages,
            List<RouteIR> routes,
            String precompiledClassesJs,
            String precompiledUpdatesJs,
            Map<String, HashMap<String, Object>> dbConfigs,
            CompiledObjectsRegister register,
            RoutesConfig endpoints,
            AloftModuleRegistry moduleRegistry
    ) {
        this.projectId = projectId;
        this.displayName = displayName;
        this.packageName = packageName;
        this.version = version;
        this.contextPath = contextPath;
        this.buildConfig = buildConfig;
        this.theme = theme;
        this.runtimeTheme = runtimeTheme;
        this.models = Collections.unmodifiableList(models);
        this.queries = Collections.unmodifiableList(queries);
        this.allClasses = Collections.unmodifiableList(allClasses);
        this.frontendClasses = Collections.unmodifiableList(frontendClasses);
        this.callables = Collections.unmodifiableList(callables);
        this.components = Collections.unmodifiableMap(components);
        this.pages = Collections.unmodifiableMap(pages);
        this.routes = Collections.unmodifiableList(routes);
        this.precompiledClassesJs = precompiledClassesJs;
        this.precompiledUpdatesJs = precompiledUpdatesJs;
        this.dbConfigs = Collections.unmodifiableMap(dbConfigs);
        this.register = register;
        this.endpoints = endpoints != null ? endpoints : new RoutesConfig(new org.json.simple.JSONObject());
        this.moduleRegistry = moduleRegistry != null ? moduleRegistry : new AloftModuleRegistry();
    }

    public static AloftAppIR from(AloftCompiler compiler) {
        return from(compiler, (ProjectAloftObject) null);
    }

    /** Builds target-specific IR using the {@code ::project} declared for {@code targetBuildType} (e.g. {@code web}, {@code desktop}, {@code android}, {@code ios}). */
    public static AloftAppIR from(AloftCompiler compiler, String targetBuildType) {
        ProjectAloftObject targetProj = compiler.getRegister() != null
                ? compiler.getRegister().getProjectForTarget(targetBuildType)
                : compiler.getProjectObject();
        return from(compiler, targetProj);
    }

    public static AloftAppIR from(AloftCompiler compiler, ProjectAloftObject projectOverride) {
        CompiledObjectsRegister reg = compiler.getRegister();
        AppConfig cfg = compiler.getConfig();
        ProjectAloftObject projObj = projectOverride != null ? projectOverride : compiler.getProjectObject();
        _AloftProject runtimeProj = (projectOverride == null || projectOverride == compiler.getProjectObject())
                ? compiler.getProject()
                : null;

        String projectId = projObj != null ? projObj.getName()
                : (cfg != null ? cfg.getName() : "AloftApp");
        String displayName = projObj != null ? projObj.getDisplayName()
                : (cfg != null ? cfg.getName() : "AloftApp");
        String pkg = (cfg != null && cfg.getPkg() != null && !cfg.getPkg().isBlank())
                ? cfg.getPkg() : "com.aloft.generated";
        String version = (projObj != null && projObj.getVersion() != null && !projObj.getVersion().isBlank())
                ? projObj.getVersion() : (cfg != null && cfg.getVersion() != null ? cfg.getVersion() : "1.0.0");
        String contextPath = projObj != null ? projObj.getContextPath() : "/";

        BuildConfig buildConfig = projObj != null
                ? projObj.resolveBuildConfig(cfg)
                : (cfg != null ? cfg.getBuildConfig() : new BuildConfig());

        AloftTheme resolvedTheme = null;
        if (runtimeProj != null && runtimeProj.getTheme() != null) {
            resolvedTheme = runtimeProj.getTheme();
        } else if (projObj != null && projObj.getResolvedTheme() != null) {
            resolvedTheme = projObj.getResolvedTheme().buildTheme();
        } else if (!reg.getAllThemes().isEmpty()) {
            resolvedTheme = reg.getAllThemes().iterator().next().buildTheme();
        }
        if (resolvedTheme == null) {
            resolvedTheme = new AloftTheme();
            resolvedTheme.setUsesDefaultTheme();
        } else if (resolvedTheme.getStyleModule() == null) {
            resolvedTheme.setUsesDefaultTheme();
        }
        ThemeIR themeIr = ThemeIR.from(resolvedTheme);

        Map<String, ComponentIR> compMap = new LinkedHashMap<>();
        for (ComponentAloftObject c : reg.getAllComponents()) {
            compMap.put(c.getName(), new ComponentIR(c, reg));
        }

        Map<String, PageIR> pageMap = new LinkedHashMap<>();
        for (PageAloftObject p : reg.getAllPages()) {
            pageMap.put(p.getName(), new PageIR(p, compMap, reg));
        }

        List<RouteIR> routeList = new ArrayList<>();
        RouteCache rc = projObj != null ? projObj.buildRouteCache() : reg.getRouteCache();
        if (rc != null && rc.getRouteList() != null) {
            for (Route r : rc.getRouteList().getAllRoutes()) {
                if (r != null && r.getPath() != null) {
                    routeList.add(new RouteIR(r));
                }
            }
        }

        Map<String, HashMap<String, Object>> dbs = cfg != null ? new LinkedHashMap<>(cfg.getDbConfigs()) : new LinkedHashMap<>();

        RoutesConfig endpoints = (cfg != null && cfg.getRoutes() != null)
                ? cfg.getRoutes()
                : new RoutesConfig(new org.json.simple.JSONObject());

        return new AloftAppIR(
                projectId,
                displayName,
                pkg,
                version,
                contextPath,
                buildConfig,
                themeIr,
                resolvedTheme,
                new ArrayList<>(reg.getAllModels()),
                new ArrayList<>(reg.getAllQueries()),
                new ArrayList<>(reg.getAllClasses()),
                new ArrayList<>(reg.getFrontendClasses()),
                new ArrayList<>(reg.getAllCallables()),
                compMap,
                pageMap,
                routeList,
                reg.buildFrontendClassesJs(),
                reg.buildUpdatesJs(),
                dbs,
                reg,
                endpoints,
                compiler.getModuleRegistry()
        );
    }

    public AloftModuleRegistry getModuleRegistry() { return moduleRegistry; }

    public String getProjectId() { return projectId; }
    public String getDisplayName() { return displayName; }
    public String getPackageName() { return packageName; }
    public String getVersion() { return version; }
    public String getContextPath() { return contextPath; }
    public BuildConfig getBuildConfig() { return buildConfig; }
    public ThemeIR getTheme() { return theme; }
    public AloftTheme getRuntimeTheme() { return runtimeTheme; }
    public List<ModelAloftObject> getModels() { return models; }
    public List<QueryAloftObject> getQueries() { return queries; }
    public List<ClassAloftObject> getAllClasses() { return allClasses; }
    public List<ClassAloftObject> getFrontendClasses() { return frontendClasses; }
    public List<CallableAloftObject> getCallables() { return callables; }
    public Map<String, ComponentIR> getComponents() { return components; }
    public Map<String, PageIR> getPages() { return pages; }
    public List<RouteIR> getRoutes() { return routes; }
    public String getPrecompiledClassesJs() { return precompiledClassesJs; }
    public String getPrecompiledUpdatesJs() { return precompiledUpdatesJs; }
    public Map<String, HashMap<String, Object>> getDbConfigs() { return dbConfigs; }
    public CompiledObjectsRegister getRegister() { return register; }
    public RoutesConfig getEndpoints() { return endpoints; }
}
