package io.extendedweb.aloft.lib;

import io.extendedweb.aloft.lib.application.cache.RouteCache;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.BuildConfig;
import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.tests.pages._TestProjectHome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Runtime entrypoint representation of a compiled {@code ::project} declaration.
 */
public class _AloftProject {

    private AppConfig config;
    private String projectId;
    private String projectName;
    private String context;
    private String version;
    private String mode;
    private String themeName;
    private AloftTheme theme;
    private String faviconPath;
    private List<String> routeGroups = Collections.emptyList();
    private List<String> modules = Collections.emptyList();
    private BuildConfig buildConfig;
    private _AloftObjects objects = new _AloftObjects();

    public _AloftProject(String[] args) {
        this.projectId = (args != null && args.length > 0 && args[0] != null) ? args[0] : "AloftProject";
        this.projectName = this.projectId;
        this.context = (args != null && args.length > 1 && args[1] != null) ? normalizeContext(args[1]) : "/";
    }

    public _AloftProject(
            String projectId,
            String projectName,
            String context,
            String version,
            String mode,
            String themeName,
            String faviconPath,
            List<String> routeGroups,
            List<String> modules,
            AppConfig config,
            RouteCache routeCache
    ) {
        this.projectId = (projectId == null || projectId.isBlank()) ? "AloftProject" : projectId;
        this.projectName = (projectName == null || projectName.isBlank()) ? this.projectId : projectName;
        this.context = normalizeContext(context);
        this.version = version;
        this.mode = mode;
        this.themeName = themeName;
        this.faviconPath = faviconPath;
        this.routeGroups = routeGroups == null ? Collections.emptyList() : List.copyOf(routeGroups);
        this.modules = modules == null ? Collections.emptyList() : List.copyOf(modules);
        this.config = config;
        if (routeCache != null) {
            for (Route r : routeCache.getRouteList().getAllRoutes()) {
                if (r != null) {
                    this.objects.routes.add(new _AloftRoute(r));
                }
            }
            if (this.config != null) {
                this.config.buildCache(routeCache);
            }
        }
    }

    public AppConfig getConfig() {
        return config;
    }

    public String getProjectId() {
        return projectId;
    }

    public String getProjectName() {
        return projectName;
    }

    public String getContext() {
        return context;
    }

    public String getVersion() {
        return version;
    }

    public String getMode() {
        return mode;
    }

    public String getThemeName() {
        return themeName;
    }

    public AloftTheme getTheme() {
        return theme;
    }

    public void setTheme(AloftTheme theme) {
        this.theme = theme;
        if (theme != null && (this.themeName == null || this.themeName.isBlank())) {
            this.themeName = theme.getName();
        }
    }

    public String getFaviconPath() {
        return faviconPath;
    }

    public List<String> getRouteGroups() {
        return routeGroups;
    }

    public List<String> getModules() {
        return modules;
    }

    public BuildConfig getBuildConfig() {
        if (buildConfig != null) return buildConfig;
        return config != null ? config.getBuildConfig() : new BuildConfig();
    }

    public void setBuildConfig(BuildConfig buildConfig) {
        this.buildConfig = buildConfig;
    }

    public _AloftObjects getObjects() {
        return objects;
    }

    public void buildObjects() throws Exception {
        buildPages();
        buildRoutes();
        if (config == null) {
            config = new AppConfig(objects.getRouteCache());
        } else {
            config.buildCache(objects.getRouteCache());
        }
        buildModels();
    }

    private void buildPages() throws Exception {
        objects.append(_TestProjectHome.class);
    }

    private void buildModels() throws Exception {
    }

    private void buildRoutes() throws Exception {
    }

    private static String normalizeContext(String raw) {
        if (raw == null || raw.isBlank() || "/".equals(raw.trim())) return "/";
        String c = raw.trim();
        if (!c.startsWith("/")) c = "/" + c;
        while (c.length() > 1 && c.endsWith("/")) {
            c = c.substring(0, c.length() - 1);
        }
        return c;
    }

}
