package io.extendedweb.aloft.lib.application.config;

import io.extendedweb.aloft.lib.BootstrapIcons;
import io.extendedweb.aloft.lib.application.cache.AppCache;
import io.extendedweb.aloft.lib.application.cache.RouteCache;
import io.extendedweb.aloft.lib.client.SessionManager;
import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.connectors.details.DbConnectionMysqlDetails;
import com.fortrow.jflux.db.connectors.details.DbConnectionRedisDetails;
import com.fortrow.jflux.db.connectors.details.DbConnectionSqlLiteDetails;
import io.extendedweb.aloft.lib.http.supporting.AloftRequestType;
import io.extendedweb.aloft.lib.http.supporting.RequestType;
import io.extendedweb.aloft.lib.http.supporting.RoutePath;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.BootstrapIcons;
import io.extendedweb.aloft.lib.colors.Colors;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.css.*;
import io.extendedweb.aloft.lib.html.elements.js.AppJavaScript;
import io.extendedweb.aloft.lib.html.elements.js.JavaScript;
import io.extendedweb.aloft.lib.html.elements.js.JavaScriptBuilder;
import io.extendedweb.aloft.lib.html.elements.js.JavaScriptWriterType;
import io.extendedweb.aloft.lib.http.middleware.base.ApplyToType;
import io.extendedweb.aloft.lib.http.middleware.types.HasHeaders;
import io.extendedweb.aloft.lib.http.supporting.Route;
import com.fortrow.jflux.output.json.JSON;
import com.fortrow.jflux.todash.__;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.net.URL;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicReference;

public class AppConfig {

    //SERVER CONFIGURATION
    private DebugServerConfig debugServer;
    private PublicServerConfig publicServer;
    private BuildConfig buildConfig = new BuildConfig();
    private LoadBalancingConfig loadBalancing;
    private ProxiesConfig proxies;
    private RoutesConfig routes;
    private HashMap<String, Db> dbs;
    private HashMap<String, HashMap<String, Object>> dbConfigs = new HashMap<>();
    private String defaultDbName;
    private SessionManager sessionManager;

    //APPLICATION CONFIGURATION
    private String name = "My App Name";
    private String key = "ajahfjiuhe";
    private String serverKey = "akdfjlka";
    private String pkg = "com.mine";
    private String version = "1.0.0.1";
    private String mode = "debug";
    private File entryPoint;
    private String projectRootPath;

    //MODULES
    private ModuleList modules;

    //APPLICATION CACHE
    private AppCache cache;

    //MIDDLEWARE
    private MiddlewareList middleware;

    //CLASSES AND STYLES
    private AloftTheme theme;

    //JAVASCRIPT AND STYLESHEETS;
    private JavaScriptEndpointList scriptEndpoints;
    private StylesheetEndpointList stylesheetEndpoints;
    private FontEndpointList fontEndpoints;

    private AppJavaScript appJs = new AppJavaScript();

    public MiddlewareList getMiddleware() { return this.middleware; }

    public AppConfig(RouteCache routes) {
        File cfg = resolveConfigFile(null, new File("."));
        if (cfg.exists()) {
            readConfig(cfg.getAbsolutePath());
        }
        MiddlewareList list = new MiddlewareList();
        HasHeaders m = new HasHeaders(new String[]{"X-Test-Header"});
        m.appendAppliesTo(ApplyToType.PUBLIC_API, new Route[]{new Route("/index/main", "GET")});
        list.appendAppMiddleware(m);
        this.middleware = list;
        theme = new AloftTheme();
        theme.setUsesDefaultTheme();
        theme.setColors(new Colors("#e03d3d", "#269447", "#3d7be0", "#f23737", "#727a8a"));
        theme.setUsesDefaultIcons();
        theme.setUsesDefaultFont();
        theme.setIconModule(new BootstrapIcons());
        buildCache(routes);
    }

    public AppConfig(String configPath) {
        System.out.println(configPath);
        readConfig(configPath);
        MiddlewareList list = new MiddlewareList();
        this.middleware = list;
        theme = new AloftTheme();
        theme.setUsesDefaultTheme();
        theme.setColors(new Colors("#e03d3d", "#269447", "#3d7be0", "#f23737", "#727a8a"));
        theme.setUsesDefaultIcons();
        theme.setUsesDefaultFont();
        theme.setIconModule(new BootstrapIcons());
    }

    public void buildCache(RouteCache routes) {
        cache = new AppCache(routes);
        scriptEndpoints = new JavaScriptEndpointList();
        stylesheetEndpoints = new StylesheetEndpointList();
        fontEndpoints = new FontEndpointList();
        if(theme.usesDefaultTheme() || theme.usesDefaultIcons() || true) {
            buildStaticJavaScript();
            cache.addStaticJavascript(scriptEndpoints);
            buildStaticStylesheets();
            cache.addStaticStylesheets(stylesheetEndpoints);
        }
        if(theme.usesDefaultIcons() || theme.usesDefaultFont() || true) {
            buildStaticFonts();
            cache.addStaticFonts(fontEndpoints);
        }
    }

    private void readConfig(String configPath) {
        File file = new File(configPath);
        if(!file.exists()) throw new RuntimeException("Config does not exist");
        this.projectRootPath = file.getParent();
        Scanner scnr = null;
        try {
            scnr = new Scanner(file);
        } catch (FileNotFoundException e) {
            throw new RuntimeException(e);
        }
        String content = "";
        while(scnr.hasNextLine()) content += scnr.nextLine();
        parseObjects(JSON.getObject(content));
    }

    public ArrayList<HtmlElement> getStaticFiles() {
        ArrayList<HtmlElement> staticFiles = new ArrayList<>();
        for(int i=0; i< scriptEndpoints.size(); i++) {
            System.out.println(i);
            staticFiles.add(scriptEndpoints.next().getTag());
        }
        for(int i=0; i< stylesheetEndpoints.size(); i++) {
            staticFiles.add(stylesheetEndpoints.next().getTag());
        }
        return staticFiles;
    }

    public String getName() { return name; }

    public String getKey() {
        return key;
    }

    public String getMode() {
        return mode;
    }

    public String getPkg() {
        return pkg;
    }

    public String getVersion() {
        return version;
    }

    public AtomicReference<AppJavaScript> getAppJs() {
        return new AtomicReference<AppJavaScript>(appJs);
    }

    public JavaScript getStaticJavaScript(String id) {
        return this.scriptEndpoints.get(id);
    }

    public Stylesheet getStaticStylesheet(String id) {
        return this.stylesheetEndpoints.get(id);
    }

    public Font getStaticFont(String id) {
        return this.fontEndpoints.get(id);
    }

    private void buildStaticJavaScript() {
        if(this.theme.usesDefaultTheme() || true) {
            ArrayList<File> DefaultThemeJs = getFileList(getDefaultThemeJsResources());
            for(int i=0; i< DefaultThemeJs.size(); i++){
                JavaScriptBuilder builder = new JavaScriptBuilder(getDefaultThemeJsResources().get(i)[1], DefaultThemeJs.get(i));
                JavaScript js = new JavaScript(JavaScriptWriterType.FILE, builder);
                scriptEndpoints.appendAppScriptEndpoints(js);
            }
        }

        ArrayList<File> aloftJs = getFileList(getAloftJsResources());
        for(int i=0; i< aloftJs.size(); i++){
            JavaScriptBuilder builder = new JavaScriptBuilder(getAloftJsResources().get(i)[1], aloftJs.get(i));
            JavaScript js = new JavaScript(JavaScriptWriterType.FILE, builder, true);
            scriptEndpoints.appendAppScriptEndpoints(js);
        }
    }

    private ArrayList<String[]> getDefaultThemeJsResources() {
        ArrayList<String[]> resources = new ArrayList<>();
        resources.add(new String[]{"/default-ui/aloft-ui.js", this.routes.javascript() + "/default.js"});
        return resources;
    }

    private ArrayList<String[]> getAloftJsResources() {
        ArrayList<String[]> resources = new ArrayList<>();
        resources.add(new String[]{"/js/aloft.bundle.js", this.routes.javascript() + "/client.js"});
        return resources;
    }

    private void buildStaticStylesheets() {
        ArrayList<String[]> paths = new ArrayList<>();
        if(this.theme.usesDefaultTheme() || true) {
            paths.addAll(getDefaultThemeCssResources());
            ArrayList<File> DefaultThemeCss = getFileList(getDefaultThemeCssResources());
            for(int i=0; i< DefaultThemeCss.size(); i++){
                StylesheetBuilder builder = new StylesheetBuilder(getDefaultThemeCssResources().get(i)[1], DefaultThemeCss.get(i));
                Stylesheet css = new Stylesheet(StylesheetWriterType.FILE, builder);
                stylesheetEndpoints.appendAppStylesheetEndpoints(css);
            }
        }
        paths.clear();
        if(this.theme.usesDefaultFont() || true) {
            paths.addAll(getDefaultFontCssResources());
            ArrayList<File> defaultFontCss = getFileList(getDefaultFontCssResources());
            for(int i=0; i< defaultFontCss.size(); i++){
                StylesheetBuilder builder = new StylesheetBuilder(getDefaultFontCssResources().get(i)[1], defaultFontCss.get(i));
                Stylesheet css = new Stylesheet(StylesheetWriterType.FILE, builder);
                stylesheetEndpoints.appendAppStylesheetEndpoints(css);
            }
        }
        paths.clear();
        if(this.theme.usesDefaultIcons() || true) {
            paths.addAll(getIconFontCssResources());
            ArrayList<File> iconCss = getFileList(getIconFontCssResources());
            for(int i=0; i< iconCss.size(); i++){
                StylesheetBuilder builder = new StylesheetBuilder(getIconFontCssResources().get(i)[1], iconCss.get(i));
                Stylesheet css = new Stylesheet(StylesheetWriterType.FILE, builder);
                stylesheetEndpoints.appendAppStylesheetEndpoints(css);
            }
        }
    }

    private void buildStaticFonts() {
        ArrayList<String[]> paths = new ArrayList<>();
        if(this.theme.usesDefaultFont() || true) {
            paths.addAll(getDefaultFontResources());
            ArrayList<File> defaultFont = getFileList(getDefaultFontResources());
            for(int i=0; i< defaultFont.size(); i++){
                FontBuilder builder = new FontBuilder(getDefaultFontResources().get(i)[1], defaultFont.get(i));
                Font font = new Font(builder);
                fontEndpoints.appendAppFontEndpoints(font);
            }
        }
        paths.clear();
        if(this.theme.usesDefaultIcons() || true) {
            paths.addAll(getIconFontResources());
            ArrayList<File> iconFont = getFileList(getIconFontResources());
            for(int i=0; i< iconFont.size(); i++){
                FontBuilder builder = new FontBuilder(getIconFontResources().get(i)[1], iconFont.get(i));
                Font font = new Font(builder);
                fontEndpoints.appendAppFontEndpoints(font);
            }
        }
    }

    private ArrayList<String[]> getIconFontResources() {
        ArrayList<String[]> resources = new ArrayList<>();
        resources.add(new String[]{"/default-ui/bootstrap-icons.woff", this.routes.stylesheets() + "/icons.woff"});
        return resources;
    }

    private ArrayList<String[]> getIconFontCssResources() {
        ArrayList<String[]> resources = new ArrayList<>();
        resources.add(new String[]{"/default-ui/icons.css", this.routes.stylesheets() + "/icons.css"});
        return resources;
    }

    private ArrayList<String[]> getDefaultFontResources() {
        ArrayList<String[]> resources = new ArrayList<>();
        resources.add(new String[]{"/fonts/default.woff", this.routes.stylesheets() + "/font.woff"});
        return resources;
    }

    private ArrayList<String[]> getDefaultFontCssResources() {
        ArrayList<String[]> resources = new ArrayList<>();
        resources.add(new String[]{"/fonts/default.css", this.routes.stylesheets() + "/font.css"});
        return resources;
    }

    private ArrayList<String[]> getDefaultThemeCssResources() {
        ArrayList<String[]> resources = new ArrayList<>();
        resources.add(new String[]{"/default-ui/aloft-themes.css", this.routes.stylesheets() + "/themes.css"});
        resources.add(new String[]{"/default-ui/aloft-ui.css", this.routes.stylesheets() + "/module.css"});
        return resources;
    }

    private ArrayList<File> getFileList(ArrayList<String[]> resources) {
        return getFiles(resources);
    }

    private ArrayList<File> getFiles(ArrayList<String[]> resources) {
        ArrayList<File> files = new ArrayList<>();
        for(int i=0; i< resources.size();i++) {
            try {
                URL url = this.getClass().getResource(resources.get(i)[0]);
                if (!__.isset(url)) continue;
                files.add(Paths.get(url.toURI()).toFile());
            } catch(Exception ignored) { }
        }
        return files;
    }

    public AloftTheme getTheme() {
        return this.theme;
    }

    public Route getRoute(String path, RequestType requestType) {
        return this.cache.fetchRoute(path, requestType.name());
    }

    public void addElementExtensions(AloftElement element) {
        cache.createExtensions(element);
    }

    public RoutesConfig getRoutesConfig() {
        return routes;
    }

    public RoutesConfig getRoutes() {
        return routes;
    }

    private void parseObjects(JSONObject json) {
        if (json == null) json = new JSONObject();
        JSONObject project = json.get("project") instanceof JSONObject p ? p : new JSONObject();
        JSONObject server = json.get("server") instanceof JSONObject s ? s : new JSONObject();
        project(project);
        server(server);
        JSONObject build = json.get("build") instanceof JSONObject b ? b : null;
        this.buildConfig = BuildConfig.fromJson(build, this.pkg, this.name);
        JSONArray databases = json.get("databases") instanceof JSONArray d ? d : new JSONArray();
        this.dbs = new HashMap<>();
        this.dbConfigs = new HashMap<>();
        loadDatabaseConfigs(databases);
        this.modules = ModuleList.fromJson(json.get("modules"), json.get("registry"));
    }

    public ModuleList getModules() {
        if (this.modules == null) this.modules = new ModuleList();
        return this.modules;
    }

    public BuildConfig getBuildConfig() {
        if (this.buildConfig == null) this.buildConfig = new BuildConfig();
        return this.buildConfig;
    }

    public java.util.Map<String, HashMap<String, Object>> getDbConfigs() {
        return java.util.Collections.unmodifiableMap(this.dbConfigs);
    }

    public static File resolveConfigFile(String explicitPath, File projectDir) {
        if (explicitPath != null && !explicitPath.isBlank()) {
            return new File(explicitPath);
        }
        File dir = projectDir != null ? projectDir : new File(".");
        File settings = new File(dir, "settings.json");
        if (settings.exists()) return settings;
        File fallback = new File(dir, "my-project.json");
        if (fallback.exists()) return fallback;
        return settings;
    }

    private void loadDatabaseConfigs(JSONArray dbConnections) {
        ArrayList<String> names = dbConnectionNames(dbConnections);
        for (String name : names) {
            if (name == null || name.isBlank()) continue;
            if (this.defaultDbName == null) this.defaultDbName = name;
            this.dbConfigs.put(name, dbConnectionDetails(dbConnections, name));
        }
    }

    public synchronized Db db(String connectionName) {
        if (this.dbs == null) this.dbs = new HashMap<>();
        String target = (connectionName == null || connectionName.isBlank() || "default".equals(connectionName))
                ? (this.dbs.containsKey("default") || this.dbConfigs.containsKey("default") ? "default" : this.defaultDbName)
                : connectionName;
        if (target == null) return null;
        if (this.dbs.containsKey(target)) return this.dbs.get(target);
        HashMap<String, Object> opts = this.dbConfigs.get(target);
        if (opts == null || opts.isEmpty()) return null;
        Db created = createConnection(target, opts);
        if (created != null) {
            this.dbs.put(target, created);
        }
        return created;
    }

    public Db getDefaultDb() {
        return db("default");
    }

    public synchronized void registerDb(String name, Db db) {
        if (this.dbs == null) this.dbs = new HashMap<>();
        if (name == null || name.isBlank() || db == null) return;
        if (this.defaultDbName == null) this.defaultDbName = name;
        this.dbs.put(name, db);
    }

    public synchronized void closeDbs() {
        if (this.dbs == null) return;
        for (Db db : this.dbs.values()) {
            if (db != null) {
                try { db.close(); } catch (Exception ignored) { }
            }
        }
        this.dbs.clear();
    }

    private void project(JSONObject json) {
        if (json.get("name") instanceof String n && !n.isBlank()) this.name = n;
        if (json.get("key") instanceof String k && !k.isBlank()) this.key = k;
        if (json.get("package") instanceof String p && !p.isBlank()) this.pkg = p;
        if (json.get("version") instanceof String v && !v.isBlank()) this.version = v;
        if (json.get("build-type") instanceof String m && !m.isBlank()) this.mode = m;
        if (json.get("project-file") instanceof String entryPointPath && !entryPointPath.isBlank()) {
            File file = new File(entryPointPath);
            if (!file.isAbsolute() && this.projectRootPath != null) {
                file = new File(this.projectRootPath, entryPointPath);
            }
            if (!file.exists()) {
                throw new RuntimeException("Project entry point does not exist: " + file.getAbsolutePath());
            }
            this.entryPoint = file;
        }
    }

    public void applyProjectOverrides(String name, String version, String mode) {
        if (name != null && !name.isBlank()) this.name = name;
        if (version != null && !version.isBlank()) this.version = version;
        if (mode != null && !mode.isBlank()) this.mode = mode;
    }

    private HashMap<String, Db> getConnectionsFromConfig(JSONArray dbConnections) {
        HashMap<String, Db> connections = new HashMap<>();
        ArrayList<String> names = dbConnectionNames(dbConnections);
        for(String name : names) {
            connections.put(name, createConnection(name, dbConnectionDetails(dbConnections, name)));
        }
        return connections;
    }

    private Db createConnection(String name, HashMap<String, Object> options) {
        if (options == null || options.isEmpty()) return null;
        String type = options.get("type") != null ? String.valueOf(options.get("type")).trim().toLowerCase() : "";
        switch (type) {
            case "sqlite":
            case "sqllite": {
                String path = options.get("path") != null ? String.valueOf(options.get("path"))
                        : (options.get("file") != null ? String.valueOf(options.get("file"))
                        : (options.get("database") != null ? String.valueOf(options.get("database")) : name + ".sqlite"));
                if (!":memory:".equals(path)) {
                    File f = new File(path);
                    if (!f.isAbsolute() && this.projectRootPath != null) {
                        f = new File(this.projectRootPath, path);
                    }
                    path = f.getAbsolutePath();
                }
                return new Db(new DbConnectionSqlLiteDetails(path));
            }
            case "mysql":
            case "mariadb": {
                String dbName = options.get("database") != null ? String.valueOf(options.get("database")) : name;
                String host = options.get("host") != null ? String.valueOf(options.get("host")) : "127.0.0.1";
                int port = options.get("port") instanceof Number n ? n.intValue() : 3306;
                String user = options.get("username") != null ? String.valueOf(options.get("username")) : "root";
                String pass = options.get("password") != null ? String.valueOf(options.get("password")) : "";
                return new Db(new DbConnectionMysqlDetails(dbName, host, port, user, pass));
            }
            case "redis": {
                String host = options.get("host") != null ? String.valueOf(options.get("host")) : "127.0.0.1";
                String pass = options.get("password") != null ? String.valueOf(options.get("password")) : "";
                int port = options.get("port") instanceof Number n ? n.intValue() : 6379;
                int index = options.get("index") instanceof Number n ? n.intValue() : 0;
                return new Db(new DbConnectionRedisDetails(host, pass, port, index));
            }
            default:
                return null;
        }
    }

    public ArrayList<String> dbConnectionNames(JSONArray dbConnections) {
        ArrayList<String> names = new ArrayList<>();
        for(int i=0; i<dbConnections.size(); i++) {
            JSONObject connection = (JSONObject) ((JSONObject) dbConnections.get(i)).get("connection");
            String name = (String) connection.get("name");
            names.add(name);
        }
        return names;
    }

    public HashMap<String, Object> dbConnectionDetails(JSONArray dbConnections, String connectionName) {
        HashMap<String, Object> map = new HashMap<>();
        for(int i=0; i<dbConnections.size(); i++) {
            JSONObject connection = (JSONObject) ((JSONObject) dbConnections.get(i)).get("connection");
            String name = (String) connection.get("name");
            if(__.same(connectionName, name)) {
                for(Object key : connection.keySet()) {
                    String str = String.valueOf(key);
                    Object v = connection.get(str);
                    map.put(str, v);
                }
                return map;
            }
        }
        return map;
    }

    private void server(JSONObject server) {
        if (server == null) server = new JSONObject();
        JSONObject routes = (server.containsKey("endpoints")) ? ((JSONObject) server.get("endpoints")) : new JSONObject();
        routes(routes);
        if (server.get("debug") instanceof JSONObject debugObj) {
            this.debugServer = new DebugServerConfig(debugObj);
        } else {
            this.debugServer = new DebugServerConfig(new JSONObject());
        }
        if (server.get("public") instanceof JSONObject publicObj) {
            this.publicServer = new PublicServerConfig(publicObj);
        } else {
            this.publicServer = new PublicServerConfig(new JSONObject());
        }
    }

    public DebugServerConfig getDebugServerConfig() {
        return debugServer;
    }

    public PublicServerConfig getPublicServerConfig() {
        return publicServer;
    }

    private void routes(JSONObject json) {
        this.routes = new RoutesConfig(json);
    }

    public File getEntryPoint() {
        return entryPoint;
    }

    public String getProjectRootPath() { return projectRootPath; }

}
