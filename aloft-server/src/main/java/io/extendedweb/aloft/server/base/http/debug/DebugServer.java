package io.extendedweb.aloft.server.base.http.debug;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.connectors.details.DbConnectionSqlLiteDetails;
import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.lib.DefaultModule;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib._AloftPage;
import io.extendedweb.aloft.lib._AloftProject;
import io.extendedweb.aloft.lib.application.cache.RouteCache;
import io.extendedweb.aloft.lib.application.config.RoutesConfig;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.style.AloftStyleCss;
import io.extendedweb.aloft.lib.lang.supporting.MountableComponent;
import io.extendedweb.aloft.lib.http.supporting.Route;
import io.extendedweb.aloft.lib.modules.AloftClientAsset;
import io.extendedweb.aloft.lib.modules.AloftModuleContext;
import io.extendedweb.aloft.lib.modules.AloftModuleLoader;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;
import io.extendedweb.aloft.lib.modules.AloftTransport;
import io.extendedweb.aloft.server.base.http.engine.AloftHttpRequest;
import io.extendedweb.aloft.server.base.http.engine.AloftHttpResponse;
import io.extendedweb.aloft.server.base.http.engine.AloftHttpServer;
import io.extendedweb.aloft.server.base.http.engine.AloftSecurityPolicy;
import io.extendedweb.aloft.server.base.http.engine.AloftServerConfig;
import io.extendedweb.aloft.server.base.http.engine.AloftSessionManager;
import io.extendedweb.aloft.server.base.http.engine.FastRouter;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ComponentAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ProjectAloftObject;
import io.extendedweb.aloft.server.compiler.compile.base.objects.ThemeAloftObject;
import io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime;
import io.extendedweb.aloft.server.modules.AloftWebSocketModule;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * High-speed local development server powered by {@link AloftHttpServer}.
 * Serves compiled Aloft {@code ::page}, {@code callable}, and {@code model} routes
 * alongside the built-in DaisyUI 5.8.3 + Tailwind v4 default UI resources.
 */
public class DebugServer {

    private static final String DEBUG_CSP =
            "default-src 'self'; " +
            "script-src 'self' 'unsafe-inline' 'unsafe-eval'; " +
            "style-src 'self' 'unsafe-inline'; " +
            "font-src 'self' data:; " +
            "img-src 'self' data:; " +
            "connect-src 'self' ws: wss:; " +
            "object-src 'none'; " +
            "frame-ancestors 'none'; " +
            "base-uri 'self'";

    private record PageRouteEntry(String path, String pageName, _AloftPage page, AloftTheme theme) {}

    private final AloftHttpServer server;
    private final AloftCompiler compiler;
    private final FastRouter router;
    private final RoutesConfig endpoints;
    private final AloftSessionManager sessionManager = new AloftSessionManager();
    private volatile AloftModuleRegistry moduleRegistry = new AloftModuleRegistry();
    private final Map<String, PageRouteEntry> pageRoutesByPath = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong hmrVersion = new java.util.concurrent.atomic.AtomicLong(1L);
    private volatile AloftTheme defaultTheme;
    private volatile String frontendClassesJs = "";
    private volatile String updatesJs = "";
    private Db debugDb;
    private volatile AloftCallableRuntime callableRuntime;

    public DebugServer(AloftCompiler compiler, int port, boolean secure, boolean localhostOnly) throws IOException {
        this.compiler = compiler;
        this.endpoints = (compiler != null && compiler.getConfig() != null && compiler.getConfig().getRoutes() != null)
                ? compiler.getConfig().getRoutes()
                : new RoutesConfig(new JSONObject());
        this.router = new FastRouter();
        router.get("/health", (req, res) -> res.json("{\"status\":\"ok\",\"mode\":\"debug\"}"));
        router.get("/__aloft/hmr", (req, res) -> {
            List<String> errs = compiler != null ? compiler.getErrors() : List.of();
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("version", hmrVersion.get());
            out.put("ok", errs.isEmpty());
            out.put("errors", errs);
            out.put("timestamp", System.currentTimeMillis());
            res.json(AloftCallableRuntime.serializeToJson(out));
        });

        initializeModules(compiler);
        initializeRuntimeAndDatabase(compiler);
        registerBuiltInAssets(router);
        registerModuleAssets(router);
        registerFrontendBundlesAndRpc(router, compiler);
        registerStatusEndpoint(router, compiler);
        registerCompiledRoutes(router, compiler);
        registerStateEndpoints(router, compiler);

        if (compiler != null) {
            compiler.setOnReload(this::reload);
        }

        AloftServerConfig.Builder builder = AloftServerConfig.builder()
                .localhostOnly(localhostOnly)
                .http2Enabled(true)
                .virtualThreadsEnabled(true)
                .securityPolicy(AloftSecurityPolicy.builder()
                        .disableRateLimit()
                        .contentSecurityPolicy(DEBUG_CSP)
                        .build());

        if (secure) {
            builder.disableHttp()
                    .httpsPort(port)
                    .autoSelfSignedTls(true)
                    .tlsHostname("localhost");
        } else {
            builder.httpPort(port);
        }

        try {
            this.server = new AloftHttpServer(builder.build(), router);
            mountModuleTransports(this.server);
            this.moduleRegistry.startAll();
            this.server.start();
            String scheme = secure ? "https" : "http";
            int boundPort = secure ? server.getHttpsLocalPort() : server.getHttpLocalPort();
            __.printPrettyLn("Debug server running at " + scheme + "://localhost:" + boundPort);
        } catch (Exception e) {
            throw new IOException("Failed to start DebugServer", e);
        }
    }

    private void initializeModules(AloftCompiler compiler) {
        if (compiler != null && compiler.getModuleRegistry() != null) {
            this.moduleRegistry = compiler.getModuleRegistry();
        } else {
            try {
                this.moduleRegistry = new AloftModuleLoader().loadAll(null, null);
            } catch (Exception ignored) {
                this.moduleRegistry = new AloftModuleRegistry();
            }
        }
        this.sessionManager.attachModuleRegistry(this.moduleRegistry);
        for (AloftModuleRegistry.LoadedModule lm : this.moduleRegistry.getLoadedModules()) {
            if (lm.module() instanceof AloftWebSocketModule wsMod) {
                wsMod.bindToSessionManager(this.sessionManager);
            }
        }
    }

    private void mountModuleTransports(AloftHttpServer httpServer) {
        if (httpServer == null || this.moduleRegistry == null) return;
        for (AloftTransport transport : this.moduleRegistry.getTransports()) {
            if (transport.supportsServerPush() && transport.getEndpointPath() != null && !transport.getEndpointPath().isBlank()) {
                httpServer.mountWebSocket(transport.getEndpointPath(), transport, this.sessionManager);
            }
        }
    }

    private void registerModuleAssets(FastRouter router) {
        if (this.moduleRegistry == null) return;
        AloftModuleContext fallbackCtx = new AloftModuleContext(
                compiler != null ? compiler.getConfig() : null, null, Map.of(), moduleRegistry.getSharedServices(), null);
        for (AloftClientAsset asset : this.moduleRegistry.getClientAssets()) {
            if (asset.getMountPath() == null || asset.getMountPath().isBlank()) continue;
            AloftModuleContext assetCtx = resolveAssetContext(asset, fallbackCtx);
            router.get(asset.getMountPath(), (req, res) -> {
                String rendered = asset.render(assetCtx);
                res.bytes(rendered.getBytes(StandardCharsets.UTF_8), asset.getType().getMimeType());
            });
        }
        // Mount dynamic module HTTP endpoints (e.g., /.well-known/apple-app-site-association, /.well-known/assetlinks.json)
        for (AloftModuleRegistry.RegisteredRoute rr : this.moduleRegistry.getModuleRoutes()) {
            var route = rr.route();
            router.route(route.getMethod(), route.getPath(), (req, res) -> {
                AloftSessionManager.AloftSession sess = sessionManager.getExisting(req);
                var mReq = new io.extendedweb.aloft.lib.modules.AloftModuleRoute.RouteRequest(
                        req.method(), req.path(), extractHeaderMap(req), req.queryParams(),
                        req.bodyBytes(),
                        sess != null ? sess.getId() : null,
                        sess != null && sess.getUserId() != null ? String.valueOf(sess.getUserId()) : null
                );
                try {
                    var mRes = route.getHandler().handle(mReq, rr.context() != null ? rr.context() : fallbackCtx);
                    if (mRes != null) {
                        if (mRes.headers() != null) mRes.headers().forEach(res::header);
                        res.status(mRes.status()).bytes(mRes.body(), mRes.contentType());
                    }
                } catch (Exception e) {
                    res.status(500).json("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
                }
            });
        }
        // Dynamic capability introspection endpoint for browsers, A.IDE, and native clients
        router.get("/__aloft/capabilities", (req, res) -> {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("ok", true);
            out.put("capabilities", this.moduleRegistry.describeCapabilities());
            res.json(AloftCallableRuntime.serializeToJson(out));
        });
    }

    private AloftModuleContext resolveAssetContext(AloftClientAsset asset, AloftModuleContext fallback) {
        for (AloftModuleRegistry.LoadedModule lm : this.moduleRegistry.getLoadedModules()) {
            if (lm.module() != null && lm.context() != null) {
                for (AloftClientAsset a : lm.module().getClientAssets(lm.context())) {
                    if (a != null && asset.getId().equals(a.getId())) return lm.context();
                }
            }
        }
        return fallback;
    }

    public AloftModuleRegistry getModuleRegistry() {
        return moduleRegistry;
    }

    private void registerBuiltInAssets(FastRouter router) {
        registerClasspathAsset(router, DefaultModule.DEFAULT_UI_CSS, DefaultModule.DEFAULT_UI_CSS, "text/css; charset=utf-8");
        registerClasspathAsset(router, DefaultModule.DEFAULT_UI_THEMES_CSS, DefaultModule.DEFAULT_UI_THEMES_CSS, "text/css; charset=utf-8");
        registerClasspathAsset(router, DefaultModule.DEFAULT_UI_JS, DefaultModule.DEFAULT_UI_JS, "application/javascript; charset=utf-8");
        registerClasspathAsset(router, DefaultModule.DEFAULT_FONT_CSS, DefaultModule.DEFAULT_FONT_CSS, "text/css; charset=utf-8");
        String jsEp = normalizeEndpoint(endpoints.javascript(), "/js");
        byte[] baseBundle = readResource("/js/aloft.bundle.js");
        router.get(jsEp + "/client.js", (req, res) -> {
            StringBuilder full = new StringBuilder();
            if (baseBundle != null) full.append(new String(baseBundle, StandardCharsets.UTF_8));
            AloftModuleContext fallbackCtx = new AloftModuleContext(
                    compiler != null ? compiler.getConfig() : null, null, Map.of(), moduleRegistry.getSharedServices(), null);
            for (AloftClientAsset asset : moduleRegistry.getClientAssets()) {
                if (asset.getPlacement() == AloftClientAsset.Placement.INLINE_BUNDLE
                        && asset.getType() != AloftClientAsset.AssetType.STYLESHEET) {
                    String snippet = asset.render(resolveAssetContext(asset, fallbackCtx));
                    if (snippet != null && !snippet.isBlank()) {
                        full.append("\n/* module:").append(asset.getId()).append(" */\n").append(snippet).append("\n");
                    }
                }
            }
            res.bytes(full.toString().getBytes(StandardCharsets.UTF_8), "application/javascript; charset=utf-8");
        });
        registerClasspathAsset(router, "/fonts/font.woff", "/fonts/default.woff", "font/woff");
        registerClasspathAsset(router, "/fonts/default.woff", "/fonts/default.woff", "font/woff");
        registerClasspathAsset(router, "/images/aloft-favicon.png", "/images/aloft-favicon.png", "image/png");
        registerClasspathAsset(router, "/favicon.ico", "/images/aloft-favicon.png", "image/png");
    }

    private void initializeRuntimeAndDatabase(AloftCompiler compiler) {
        if (compiler == null || compiler.getRegister() == null) return;
        Db db = null;
        if (compiler.getConfig() != null) {
            try {
                db = compiler.getConfig().getDefaultDb();
            } catch (Exception ignored) { }
        }
        if (db == null && !compiler.getRegister().getAllModels().isEmpty()) {
            String root = (compiler.getConfig() != null && compiler.getConfig().getProjectRootPath() != null)
                    ? compiler.getConfig().getProjectRootPath()
                    : System.getProperty("java.io.tmpdir");
            File dbFile = new File(root, "aloft-debug.sqlite");
            db = new Db(new DbConnectionSqlLiteDetails(dbFile.getAbsolutePath()));
        }
        this.debugDb = db;
        this.callableRuntime = new AloftCallableRuntime(compiler.getRegister(), db, sessionManager, moduleRegistry);
        if (db != null) {
            this.callableRuntime.migrateAllModels();
            seedDemoUserIfApplicable();
        }
    }

    public synchronized void reload() {
        if (compiler == null || compiler.getRegister() == null) return;
        String js = compiler.getRegister().buildFrontendClassesJs();
        this.frontendClassesJs = js != null ? js : "";
        String upd = compiler.getRegister().buildUpdatesJs();
        this.updatesJs = upd != null ? upd : "";
        this.callableRuntime = new AloftCallableRuntime(compiler.getRegister(), this.debugDb, sessionManager, moduleRegistry);
        if (this.debugDb != null) {
            try { this.callableRuntime.migrateAllModels(); } catch (Exception ignored) { }
        }
        this.pageRoutesByPath.clear();
        registerCompiledRoutes(this.router, compiler);
        long v = hmrVersion.incrementAndGet();
        __.printPrettyLn("[hmr] Reloaded Aloft app (v" + v + ")", __.TextColor.CYAN);
    }

    public long getHmrVersion() {
        return hmrVersion.get();
    }

    public AloftSessionManager getSessionManager() {
        return sessionManager;
    }

    private void seedDemoUserIfApplicable() {
        _AloftModel userModel = this.callableRuntime.getModel("User");
        if (userModel != null && userModel.count() == 0) {
            try {
                userModel.create(Map.of(
                        "name", "Demo Developer",
                        "email", "demo@aloft.dev",
                        "password", "aloft123",
                        "role", "admin"
                ));
            } catch (Exception ignored) { }
        }
    }

    private void registerFrontendBundlesAndRpc(FastRouter router, AloftCompiler compiler) {
        if (compiler == null || compiler.getRegister() == null) return;
        String js = compiler.getRegister().buildFrontendClassesJs();
        this.frontendClassesJs = js != null ? js : "";
        router.get("/__aloft/classes.js", (req, res) -> res.bytes(
                this.frontendClassesJs.getBytes(StandardCharsets.UTF_8),
                "application/javascript; charset=utf-8"));

        String upd = compiler.getRegister().buildUpdatesJs();
        this.updatesJs = upd != null ? upd : "";
        router.get("/__aloft/updates.js", (req, res) -> res.bytes(
                this.updatesJs.getBytes(StandardCharsets.UTF_8),
                "application/javascript; charset=utf-8"));

        router.post("/__aloft/update/:owner/:fn", (req, res) -> {
            if (this.callableRuntime == null) {
                res.status(503).json("{\"ok\":false,\"error\":\"Runtime unavailable\"}");
                return;
            }
            AloftSessionManager.AloftSession sess = sessionManager.resolveOrCreate(req, res);
            String owner = req.pathParam("owner");
            String fn = req.pathParam("fn");
            try {
                String rawBody = new String(req.bodyBytes(), StandardCharsets.UTF_8);
                List<Object> args = new ArrayList<>();
                Map<String, Map<String, Object>> domInput = new java.util.LinkedHashMap<>();
                Map<String, Object> stateInput = new java.util.LinkedHashMap<>();
                if (!rawBody.isBlank()) {
                    Object parsed = new JSONParser().parse(rawBody);
                    if (parsed instanceof org.json.simple.JSONObject rootObj) {
                        if (rootObj.get("args") instanceof JSONArray arr) {
                            for (Object o : arr) args.add(o);
                        }
                        if (rootObj.get("dom") instanceof org.json.simple.JSONObject domObj) {
                            for (Object k : domObj.keySet()) {
                                Object entry = domObj.get(k);
                                if (entry instanceof org.json.simple.JSONObject propsObj) {
                                    Map<String, Object> pm = new java.util.LinkedHashMap<>();
                                    for (Object pk : propsObj.keySet()) pm.put(String.valueOf(pk), propsObj.get(pk));
                                    domInput.put(String.valueOf(k), pm);
                                }
                            }
                        }
                        if (rootObj.get("state") instanceof org.json.simple.JSONObject stObj) {
                            for (Object k : stObj.keySet()) stateInput.put(String.valueOf(k), stObj.get(k));
                        }
                    }
                }
                String json = this.callableRuntime.invokeUpdateJson(owner, fn, args, domInput, stateInput, sessionManager, sess);
                res.json(json);
            } catch (IllegalArgumentException e) {
                res.status(404).json("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            } catch (Exception e) {
                res.status(500).json("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()) + "\"}");
            }
        });

        router.post("/__aloft/call/:target/:fn", (req, res) -> {
            if (this.callableRuntime == null) {
                res.status(503).json("{\"ok\":false,\"error\":\"Runtime unavailable\"}");
                return;
            }
            AloftSessionManager.AloftSession sess = sessionManager.resolveOrCreate(req, res);
            AloftSessionManager.setActiveSession(sess);
            String target = req.pathParam("target");
            String fn = req.pathParam("fn");
            try {
                List<Object> args = parseJsonArgs(new String(req.bodyBytes(), StandardCharsets.UTF_8));
                String json = this.callableRuntime.invokeJson(target, fn, args);
                res.json(json);
            } catch (IllegalArgumentException e) {
                res.status(404).json("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage()) + "\"}");
            } catch (Exception e) {
                res.status(500).json("{\"ok\":false,\"error\":\"" + escapeJson(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()) + "\"}");
            } finally {
                AloftSessionManager.clearActiveSession();
            }
        });
    }

    private static List<Object> parseJsonArgs(String body) {
        List<Object> list = new ArrayList<>();
        if (body == null || body.isBlank()) return list;
        try {
            Object parsed = new JSONParser().parse(body);
            if (parsed instanceof JSONArray arr) {
                for (Object o : arr) list.add(o);
            } else if (parsed != null) {
                list.add(parsed);
            }
        } catch (Exception ignored) { }
        return list;
    }

    public AloftCallableRuntime getCallableRuntime() {
        return callableRuntime;
    }

    private void registerClasspathAsset(FastRouter router, String urlPath, String resourcePath, String contentType) {
        byte[] cached = readResource(resourcePath);
        if (cached == null) return;
        router.get(urlPath, (req, res) -> res.bytes(cached, contentType).cacheable("asset:" + urlPath));
    }

    private void registerStatusEndpoint(FastRouter router, AloftCompiler compiler) {
        router.get("/__aloft/status", (req, res) -> {
            ProjectAloftObject proj = compiler == null ? null : compiler.getProjectObject();
            String projectName = proj != null ? proj.getDisplayName() : "unknown";
            int routeCount = proj != null ? proj.buildRouteCache().getRouteList().getAllRoutes().size() : 0;
            int themeCount = compiler != null ? compiler.getRegister().getAllThemes().size() : 0;
            int elementCount = compiler != null ? compiler.getRegister().getAllElements().size() : 0;
            int componentCount = compiler != null ? compiler.getRegister().getAllComponents().size() : 0;
            int pageCount = compiler != null ? compiler.getRegister().getAllPages().size() : 0;
            int modelCount = compiler != null ? compiler.getRegister().getAllModels().size() : 0;
            int queryCount = compiler != null ? compiler.getRegister().getAllQueries().size() : 0;
            int frontendClassCount = compiler != null ? compiler.getRegister().getFrontendClasses().size() : 0;
            String json = "{"
                    + "\"status\":\"ok\","
                    + "\"mode\":\"debug\","
                    + "\"aloftUi\":\"" + DefaultModule.ALOFT_UI_VERSION + "\","
                    + "\"project\":\"" + escapeJson(projectName) + "\","
                    + "\"themes\":" + themeCount + ","
                    + "\"elements\":" + elementCount + ","
                    + "\"components\":" + componentCount + ","
                    + "\"pages\":" + pageCount + ","
                    + "\"models\":" + modelCount + ","
                    + "\"queries\":" + queryCount + ","
                    + "\"frontendClasses\":" + frontendClassCount + ","
                    + "\"routes\":" + routeCount
                    + "}";
            res.json(json);
        });
    }

    private void registerCompiledRoutes(FastRouter router, AloftCompiler compiler) {
        if (compiler == null) return;
        ProjectAloftObject projObj = compiler.getProjectObject();
        _AloftProject runtimeProject = compiler.getProject();
        RouteCache cache = projObj != null ? projObj.buildRouteCache() : compiler.getRegister().getRouteCache();
        if (cache == null || cache.getRouteList() == null) return;

        this.defaultTheme = resolveDefaultTheme(runtimeProject);

        List<Route> allRoutes = cache.getRouteList().getAllRoutes();
        for (Route route : allRoutes) {
            if (route == null || route.getPath() == null) continue;
            String path = route.getPath().getPathString();
            String method = route.getRequestTypeString();

            if (route.getTargetType() == Route.RouteTargetType.PAGE && route.getInstantiated() instanceof _AloftPage page) {
                AloftTheme pageTheme = resolvePageTheme(compiler, page, defaultTheme);
                String normPath = normalizeEndpoint(path, "/");
                pageRoutesByPath.put(normPath, new PageRouteEntry(normPath, route.getTargetName(), page, pageTheme));
                router.route(method, path, (req, res) -> {
                    AloftSessionManager.AloftSession sess = sessionManager.resolveOrCreate(req, res);
                    PageRouteEntry live = pageRoutesByPath.get(normPath);
                    _AloftPage activePage = live != null ? live.page : page;
                    AloftTheme activeTheme = live != null ? live.theme : pageTheme;
                    AloftSessionManager.MiddlewareDecision mw = sessionManager.checkMiddleware(activePage.getMiddlewareNames(), sess, req);
                    if (mw.responseHeaders() != null) {
                        mw.responseHeaders().forEach(res::header);
                    }
                    if (!mw.allowed()) {
                        if (mw.redirectTo() != null) { res.redirect(mw.redirectTo()); return; }
                        res.status(mw.statusCode()).text(mw.message() != null ? mw.message() : "Forbidden");
                        return;
                    }
                    String cookieName = activeTheme != null ? activeTheme.getCookieName() : "aloft_theme";
                    String activeMode = resolveActiveThemeMode(req.cookie(cookieName), activeTheme);
                    String html = renderPageDocument(activePage, live != null ? live.pageName : route.getTargetName(), normPath, activeTheme, compiler.getConfig(), activeMode);
                    res.html(html);
                });
            } else {
                router.route(method, path, (req, res) -> {
                    String payload = "{"
                            + "\"route\":\"" + escapeJson(path) + "\","
                            + "\"method\":\"" + escapeJson(method) + "\","
                            + "\"target\":\"" + escapeJson(route.getTargetName()) + "\","
                            + "\"targetType\":\"" + route.getTargetType().name() + "\","
                            + "\"group\":\"" + escapeJson(route.getRouteGroup()) + "\""
                            + "}";
                    res.json(payload);
                });
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void registerStateEndpoints(FastRouter router, AloftCompiler compiler) {
        String stateEp = normalizeEndpoint(endpoints.state(), "/state");
        String jsEp = normalizeEndpoint(endpoints.javascript(), "/js");

        router.get(stateEp + "/manifest", (req, res) -> {
            Map<String, Object> manifest = new LinkedHashMap<>();
            manifest.put("ok", true);
            manifest.put("stateEndpoint", stateEp);
            manifest.put("jsEndpoint", jsEp);
            Map<String, Object> routesMeta = new LinkedHashMap<>();
            for (PageRouteEntry entry : pageRoutesByPath.values()) {
                String body = renderPageBodyHtml(entry.page, entry.theme, compiler != null ? compiler.getConfig() : null, new AloftStyleCss());
                Map<String, Object> rm = new LinkedHashMap<>();
                rm.put("page", entry.pageName);
                rm.put("title", entry.page.getTitle() != null ? entry.page.getTitle() : entry.pageName);
                rm.put("hash", shortSha256(body));
                routesMeta.put(entry.path, rm);
            }
            manifest.put("routes", routesMeta);
            Map<String, String> compHashes = new LinkedHashMap<>();
            if (compiler != null && compiler.getRegister() != null) {
                for (ComponentAloftObject comp : compiler.getRegister().getAllComponents()) {
                    String html = renderComponentHtml(comp, defaultTheme, compiler.getConfig());
                    compHashes.put(comp.getName(), shortSha256(html));
                }
            }
            manifest.put("components", compHashes);
            if (callableRuntime != null) {
                manifest.put("staticVersions", callableRuntime.getStaticVersions());
            }
            res.json(AloftCallableRuntime.serializeToJson(manifest));
        });

        router.get(stateEp, (req, res) -> {
            AloftSessionManager.AloftSession sess = sessionManager.resolveOrCreate(req, res);
            Map<String, Object> payload = new LinkedHashMap<>();
            String m = req.queryParam("mount");
            if (m != null && !m.isBlank()) payload.put("mount", m);
            String r = req.queryParam("route");
            if (r != null && !r.isBlank()) payload.put("route", r);
            String t = req.queryParam("target");
            if (t != null && !t.isBlank()) payload.put("target", t);
            String h = req.queryParam("hash");
            if (h != null && !h.isBlank()) {
                Map<String, Object> cached = new LinkedHashMap<>();
                if (m != null && !m.isBlank()) cached.put("comp:" + m, h);
                else cached.put("route:" + (r != null ? r : "/"), h);
                payload.put("cached", cached);
            }
            handleStatePayload(payload, compiler, sess, req, res);
        });

        router.post(stateEp, (req, res) -> {
            AloftSessionManager.AloftSession sess = sessionManager.resolveOrCreate(req, res);
            byte[] bodyBytes = req.bodyBytes();
            AloftTransport encTransport = findEncryptedTransport();
            Map<String, String> reqHeaders = extractHeaderMap(req);
            if (encTransport != null && bodyBytes.length > 0) {
                try {
                    bodyBytes = encTransport.decodeInbound(bodyBytes, reqHeaders, sess.getId());
                } catch (Exception e) {
                    res.status(400).json("{\"ok\":false,\"error\":\"Encrypted payload decode failed\"}");
                    return;
                }
            }
            String rawBody = new String(bodyBytes, StandardCharsets.UTF_8);
            Map<String, Object> payload = new LinkedHashMap<>();
            if (!rawBody.isBlank()) {
                try {
                    Object parsed = new JSONParser().parse(rawBody);
                    if (parsed instanceof Map<?, ?> m) {
                        for (Map.Entry<?, ?> e : m.entrySet()) payload.put(String.valueOf(e.getKey()), e.getValue());
                    }
                } catch (Exception ignored) { }
            }
            handleStatePayload(payload, compiler, sess, req, res);
            if (encTransport != null && res.body() != null && res.body().length > 0) {
                try {
                    byte[] encoded = encTransport.encodeOutbound(res.body(), reqHeaders, sess.getId());
                    res.bytes(encoded, res.contentType());
                } catch (Exception ignored) { }
            }
        });
    }

    private AloftTransport findEncryptedTransport() {
        if (moduleRegistry == null) return null;
        for (AloftTransport t : moduleRegistry.getTransports()) {
            if (!t.supportsServerPush() && (t.getEndpointPath() == null || "/state".equals(t.getEndpointPath()))) {
                return t;
            }
        }
        return null;
    }

    private static Map<String, String> extractHeaderMap(AloftHttpRequest req) {
        Map<String, String> hdrs = new LinkedHashMap<>();
        if (req != null && req.headers() != null) {
            for (var f : req.headers()) hdrs.put(f.getName(), f.getValue());
        }
        return hdrs;
    }

    @SuppressWarnings("unchecked")
    private void handleStatePayload(Map<String, Object> payload, AloftCompiler compiler,
                                    AloftSessionManager.AloftSession sess,
                                    AloftHttpRequest req, AloftHttpResponse res) {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> cached = payload.get("cached") instanceof Map<?, ?> cm ? (Map<String, Object>) cm : Map.of();
        Map<String, Object> clientState = payload.get("state") instanceof Map<?, ?> sm ? (Map<String, Object>) sm : Map.of();
        Map<String, Object> clientVersions = payload.get("staticVersions") instanceof Map<?, ?> vm ? (Map<String, Object>) vm : Map.of();

        // Per-session model static revision check (0 DB hits when unchanged!)
        Map<String, Object> staticSync = callableRuntime != null
                ? sessionManager.buildSessionStaticSync(sess, callableRuntime.getModels(), clientVersions)
                : Map.of("staticCacheHit", true);

        // 1. Component mount() request (strictly components)
        String mountComp = payload.get("mount") != null ? String.valueOf(payload.get("mount")).trim() : "";
        if (!mountComp.isEmpty()) {
            ComponentAloftObject comp = (compiler != null && compiler.getRegister() != null)
                    ? compiler.getRegister().getComponentObject(mountComp) : null;
            if (comp == null) {
                out.put("ok", false);
                out.put("error", "Unknown component: " + mountComp);
                res.status(404).json(AloftCallableRuntime.serializeToJson(out));
                return;
            }
            String html = renderComponentHtml(comp, defaultTheme, compiler.getConfig());
            String hash = shortSha256(html);
            String target = payload.get("target") != null ? String.valueOf(payload.get("target")) : "#aloft-app";
            boolean hit = hash.equals(String.valueOf(cached.get("comp:" + mountComp)));
            out.put("ok", true);
            out.put("component", mountComp);
            out.put("target", target);
            out.put("hash", hash);
            out.put("cacheHit", hit);
            if (!hit) out.put("html", html);
            out.put("state", clientState);
            out.put("authenticated", sess != null && sess.isAuthenticated());
            out.putAll(staticSync);
            res.json(AloftCallableRuntime.serializeToJson(out));
            return;
        }

        // 2. Page route transition (goto / Link) with middleware enforcement
        String rawRoute = payload.get("route") != null ? String.valueOf(payload.get("route")).trim() : "/";
        String normRoute = normalizeEndpoint(rawRoute, "/");
        PageRouteEntry entry = pageRoutesByPath.get(normRoute);
        if (entry == null) {
            out.put("ok", false);
            out.put("error", "Unknown route: " + normRoute);
            res.status(404).json(AloftCallableRuntime.serializeToJson(out));
            return;
        }
        AloftSessionManager.MiddlewareDecision mw = sessionManager.checkMiddleware(entry.page.getMiddlewareNames(), sess, req);
        if (mw.responseHeaders() != null) {
            mw.responseHeaders().forEach(res::header);
        }
        if (!mw.allowed()) {
            out.put("ok", false);
            out.put("error", mw.message() != null ? mw.message() : "Unauthorized");
            if (mw.redirectTo() != null) out.put("redirect", mw.redirectTo());
            res.status(mw.statusCode()).json(AloftCallableRuntime.serializeToJson(out));
            return;
        }
        String html = renderPageBodyHtml(entry.page, entry.theme, compiler != null ? compiler.getConfig() : null, new AloftStyleCss());
        String hash = shortSha256(html);
        boolean hit = hash.equals(String.valueOf(cached.get("route:" + normRoute)));
        out.put("ok", true);
        out.put("route", normRoute);
        out.put("page", entry.pageName);
        out.put("title", entry.page.getTitle() != null ? entry.page.getTitle() : entry.pageName);
        out.put("hash", hash);
        out.put("cacheHit", hit);
        if (!hit) out.put("html", html);
        out.put("state", clientState);
        out.put("authenticated", sess != null && sess.isAuthenticated());
        out.putAll(staticSync);
        res.json(AloftCallableRuntime.serializeToJson(out));
    }

    private String renderPageBodyHtml(_AloftPage page, AloftTheme theme,
                                      io.extendedweb.aloft.lib.application.config.AppConfig appConfig,
                                      AloftStyleCss css) {
        MountableComponent root = page != null ? page.root() : null;
        if (root == null) return "";
        ElementMapper mapper = new ElementMapper(true, appConfig);
        HtmlElement el = root.html(theme, mapper);
        root.appendCss(css);
        return el != null ? el.getHtml() : "";
    }

    private String renderComponentHtml(ComponentAloftObject comp, AloftTheme theme,
                                       io.extendedweb.aloft.lib.application.config.AppConfig appConfig) {
        AloftComponent mountComp = comp != null ? comp.getMountComponent() : null;
        if (mountComp == null) return "";
        ElementMapper mapper = new ElementMapper(true, appConfig);
        HtmlElement el = mountComp.html(theme, mapper);
        return el != null ? el.getHtml() : "";
    }
    private AloftTheme resolveDefaultTheme(_AloftProject runtimeProject) {
        if (runtimeProject != null && runtimeProject.getTheme() != null) {
            return runtimeProject.getTheme();
        }
        AloftTheme fallback = new AloftTheme("Default");
        fallback.setUsesDefaultTheme();
        return fallback;
    }

    private AloftTheme resolvePageTheme(AloftCompiler compiler, _AloftPage page, AloftTheme fallback) {
        if (page.getThemeName() != null && compiler != null) {
            ThemeAloftObject themeObj = compiler.getRegister().getTheme(page.getThemeName());
            if (themeObj != null) {
                return themeObj.buildTheme();
            }
        }
        return fallback;
    }

    private static String resolveActiveThemeMode(String cookieValue, AloftTheme theme) {
        if (cookieValue != null && (cookieValue.equals("light") || cookieValue.equals("dark"))) {
            return cookieValue;
        }
        String def = theme != null ? theme.getDefaultMode() : "light";
        return "dark".equals(def) ? "dark" : "light";
    }

    private String renderPageDocument(_AloftPage page, String pageName, String routePath, AloftTheme theme, io.extendedweb.aloft.lib.application.config.AppConfig appConfig, String initialThemeMode) {
        AloftStyleCss css = new AloftStyleCss();
        String bodyHtml = renderPageBodyHtml(page, theme, appConfig, css);
        String bodyHash = shortSha256(bodyHtml);

        String cookieName = theme != null ? theme.getCookieName() : "aloft_theme";
        String defaultMode = theme != null ? theme.getDefaultMode() : "light";
        String safeInitial = "dark".equals(initialThemeMode) ? "dark" : "light";
        String jsEp = normalizeEndpoint(endpoints.javascript(), "/js");

        StringBuilder sb = new StringBuilder(2048);
        sb.append("<!DOCTYPE html>\n");
        sb.append("<html lang=\"en\" data-theme=\"").append(safeInitial).append("\">\n");
        sb.append("<head>\n");
        sb.append("  <meta charset=\"utf-8\">\n");
        sb.append("  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n");
        for (Map.Entry<String, String> entry : page.getMeta().entrySet()) {
            String key = entry.getKey();
            if ("charset".equalsIgnoreCase(key) || "viewport".equalsIgnoreCase(key)) continue;
            sb.append("  <meta name=\"").append(escapeHtml(key)).append("\" content=\"").append(escapeHtml(entry.getValue())).append("\">\n");
        }
        sb.append("  <title>").append(escapeHtml(page.getTitle() != null ? page.getTitle() : "Aloft App")).append("</title>\n");
        String favicon = page.getFavicon() != null ? page.getFavicon() : "/images/aloft-favicon.png";
        sb.append("  <link rel=\"icon\" href=\"").append(escapeHtml(favicon)).append("\">\n");
        sb.append("  <link rel=\"stylesheet\" href=\"").append(DefaultModule.DEFAULT_UI_CSS).append("\">\n");
        sb.append("  <link rel=\"stylesheet\" href=\"").append(DefaultModule.DEFAULT_UI_THEMES_CSS).append("\">\n");
        sb.append("  <link rel=\"stylesheet\" href=\"").append(DefaultModule.DEFAULT_FONT_CSS).append("\">\n");
        sb.append("  <script>window.__aloftEndpoints=").append(buildEndpointsJson()).append(";window.__aloftDev=true;window.__aloftHmrVersion=").append(hmrVersion.get()).append(";</script>\n");
        sb.append("  <script src=\"").append(DefaultModule.DEFAULT_UI_JS).append("\"></script>\n");
        sb.append("  <script src=\"").append(jsEp).append("/client.js\"></script>\n");
        if (this.frontendClassesJs != null && !this.frontendClassesJs.isBlank()) {
            sb.append("  <script src=\"/__aloft/classes.js\"></script>\n");
        }
        if (this.updatesJs != null && !this.updatesJs.isBlank()) {
            sb.append("  <script src=\"/__aloft/updates.js\"></script>\n");
        }
        if (this.moduleRegistry != null) {
            for (AloftClientAsset asset : this.moduleRegistry.getClientAssetsForRoute(routePath)) {
                if (asset.getPlacement() == AloftClientAsset.Placement.HEAD && asset.getMountPath() != null) {
                    if (asset.getType() == AloftClientAsset.AssetType.STYLESHEET) {
                        sb.append("  <link rel=\"stylesheet\" href=\"").append(escapeHtml(asset.getMountPath())).append("\">\n");
                    } else {
                        String typeAttr = asset.getType() == AloftClientAsset.AssetType.ES_MODULE ? " type=\"module\"" : "";
                        sb.append("  <script").append(typeAttr).append(" src=\"").append(escapeHtml(asset.getMountPath())).append("\"></script>\n");
                    }
                }
            }
        }
        sb.append("  <style>\n");
        if (theme != null) {
            String rootVars = theme.getRootCss();
            if (rootVars != null && !rootVars.isBlank()) {
                sb.append("    ").append(rootVars).append("\n");
            }
        }
        String compiledCss = css.css("");
        if (compiledCss != null && !compiledCss.isBlank()) {
            sb.append("    ").append(compiledCss).append("\n");
        }
        sb.append("    html, body { margin: 0; min-height: 100%; }\n");
        sb.append("  </style>\n");
        sb.append("</head>\n");
        sb.append("<body class=\"bg-gray-1 text-gray-12 antialiased\">\n");
        sb.append("<div id=\"aloft-app\" data-aloft-page=\"").append(escapeHtml(pageName != null ? pageName : ""))
                .append("\" data-aloft-route=\"").append(escapeHtml(routePath != null ? routePath : "/"))
                .append("\" data-aloft-hash=\"").append(escapeHtml(bodyHash)).append("\">\n");
        sb.append(bodyHtml).append("\n");
        sb.append("</div>\n");
        sb.append("<script>\n");
        sb.append("(function(){\n");
        sb.append("  var defaultCookie = '").append(escapeJson(cookieName)).append("';\n");
        sb.append("  var defaultMode = '").append(escapeJson(defaultMode)).append("';\n");
        sb.append("  function readCookie(name){\n");
        sb.append("    var m = document.cookie.match(new RegExp('(?:^|; )' + name.replace(/[.*+?^${}()|[\\]\\\\]/g,'\\\\$&') + '=([^;]*)'));\n");
        sb.append("    return m ? decodeURIComponent(m[1]) : null;\n");
        sb.append("  }\n");
        sb.append("  function writeCookie(name, val){\n");
        sb.append("    document.cookie = name + '=' + encodeURIComponent(val) + '; path=/; max-age=31536000; SameSite=Lax';\n");
        sb.append("  }\n");
        sb.append("  function resolveMode(val, lightT, darkT){\n");
        sb.append("    if (val === 'system') return window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? darkT : lightT;\n");
        sb.append("    return (val === darkT || val === lightT) ? val : (defaultMode === 'dark' ? darkT : lightT);\n");
        sb.append("  }\n");
        sb.append("  function syncControls(rawVal, effective, darkT){\n");
        sb.append("    document.querySelectorAll('[data-aloft-theme-control]').forEach(function(el){\n");
        sb.append("      var kind = el.getAttribute('data-aloft-theme-control');\n");
        sb.append("      if (kind === 'toggle') el.checked = (effective === darkT);\n");
        sb.append("      else if (kind === 'select') el.value = rawVal || effective;\n");
        sb.append("    });\n");
        sb.append("  }\n");
        sb.append("  function applyTheme(cookieName, rawVal, lightT, darkT){\n");
        sb.append("    var effective = resolveMode(rawVal, lightT, darkT);\n");
        sb.append("    document.documentElement.setAttribute('data-theme', effective);\n");
        sb.append("    writeCookie(cookieName, rawVal);\n");
        sb.append("    syncControls(rawVal, effective, darkT);\n");
        sb.append("  }\n");
        sb.append("  var saved = readCookie(defaultCookie) || defaultMode;\n");
        sb.append("  var eff = resolveMode(saved, 'light', 'dark');\n");
        sb.append("  document.documentElement.setAttribute('data-theme', eff);\n");
        sb.append("  syncControls(saved, eff, 'dark');\n");
        sb.append("  document.querySelectorAll('[data-aloft-theme-control]').forEach(function(el){\n");
        sb.append("    var kind = el.getAttribute('data-aloft-theme-control');\n");
        sb.append("    var cName = el.getAttribute('data-aloft-theme-cookie') || defaultCookie;\n");
        sb.append("    var lightT = el.getAttribute('data-aloft-light') || 'light';\n");
        sb.append("    var darkT = el.getAttribute('data-aloft-dark') || 'dark';\n");
        sb.append("    if (kind === 'toggle') {\n");
        sb.append("      el.addEventListener('change', function(){ applyTheme(cName, el.checked ? darkT : lightT, lightT, darkT); });\n");
        sb.append("    } else if (kind === 'select') {\n");
        sb.append("      el.addEventListener('change', function(){ applyTheme(cName, el.value, lightT, darkT); });\n");
        sb.append("    } else if (kind === 'button') {\n");
        sb.append("      el.addEventListener('click', function(){\n");
        sb.append("        var cur = document.documentElement.getAttribute('data-theme');\n");
        sb.append("        applyTheme(cName, cur === darkT ? lightT : darkT, lightT, darkT);\n");
        sb.append("      });\n");
        sb.append("    }\n");
        sb.append("  });\n");
        sb.append("})();\n");
        sb.append("</script>\n");
        if (this.moduleRegistry != null) {
            for (AloftClientAsset asset : this.moduleRegistry.getClientAssetsForRoute(routePath)) {
                if (asset.getPlacement() == AloftClientAsset.Placement.BODY_END && asset.getMountPath() != null
                        && asset.getType() != AloftClientAsset.AssetType.STYLESHEET) {
                    String typeAttr = asset.getType() == AloftClientAsset.AssetType.ES_MODULE ? " type=\"module\"" : "";
                    sb.append("<script").append(typeAttr).append(" src=\"").append(escapeHtml(asset.getMountPath())).append("\"></script>\n");
                }
            }
        }
        sb.append("</body>\n");
        sb.append("</html>\n");
        return sb.toString();
    }

    private String buildEndpointsJson() {
        return "{\"api\":\"" + escapeJson(normalizeEndpoint(endpoints.api(), "/ajax"))
                + "\",\"public\":\"" + escapeJson(normalizeEndpoint(endpoints.publicApi(), "/api"))
                + "\",\"state\":\"" + escapeJson(normalizeEndpoint(endpoints.state(), "/state"))
                + "\",\"javascript\":\"" + escapeJson(normalizeEndpoint(endpoints.javascript(), "/js"))
                + "\",\"stylesheets\":\"" + escapeJson(normalizeEndpoint(endpoints.stylesheets(), "/css"))
                + "\",\"images\":\"" + escapeJson(normalizeEndpoint(endpoints.images(), "/image"))
                + "\",\"files\":\"" + escapeJson(normalizeEndpoint(endpoints.files(), "/attachments")) + "\"}";
    }

    private static String normalizeEndpoint(String raw, String fallback) {
        String s = (raw == null || raw.isBlank()) ? fallback : raw.trim();
        if (!s.startsWith("/")) s = "/" + s;
        while (s.length() > 1 && s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static String shortSha256(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] dig = md.digest((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(16);
            for (int i = 0; i < 8 && i < dig.length; i++) {
                hex.append(String.format("%02x", dig[i]));
            }
            return hex.toString();
        } catch (Exception e) {
            return Integer.toHexString(content == null ? 0 : content.hashCode());
        }
    }

    private static byte[] readResource(String path) {
        try (InputStream in = DebugServer.class.getResourceAsStream(path)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public AloftHttpServer engine() {
        return server;
    }

    public void stop() {
        try {
            if (moduleRegistry != null) moduleRegistry.stopAll();
        } catch (Exception ignored) { }
        try {
            if (server != null) server.stop();
        } catch (Exception ignored) { }
        try {
            if (debugDb != null) debugDb.close();
        } catch (Exception ignored) { }
    }
}
