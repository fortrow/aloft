package io.extendedweb.aloft.server.compiler;

import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.server.base.http.debug.DebugServer;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SpaStateAndStaticVarTest {

    @Test
    void spaStateEndpointComponentMountPageMountStaticModelVarsAndCallbacksWorkEndToEnd(@TempDir Path tempDir) throws Exception {
        Path srcDir = tempDir.resolve("src");
        Files.createDirectories(srcDir);

        Files.writeString(srcDir.resolve("App.aloft"), """
                model User {
                    table: "users"
                    primaryKey: "id"
                    fillable: ["name", "email", "role"]
                    id int
                    *::name string
                    *email string
                    role string = "member"
                }

                query findFirstUser {
                    from: User
                    first: true
                }

                component AccountBadge {
                    ::fullName string = ""

                    ::update loadAccount() {
                        u = findFirstUser();
                        if (u isset) {
                            this.fullName = u.name;
                        }
                    }

                    update renameAccount(newName) {
                        u = findFirstUser();
                        if (u isset) {
                            User.update(u.id, { name: newName });
                            this.fullName = newName;
                        }
                    }

                    mount: Container(
                        id: "account-badge",
                        children: [
                            Text(id: "account-name", text: "Account Menu")
                        ]
                    )
                }

                component WidgetCard {
                    update swapToBadge() {
                        mount("#widget-slot", "AccountBadge");
                    }

                    update goGallery() {
                        goto "/gallery";
                    }

                    mount: Card(
                        id: "widget-card",
                        title: "Mounted Widget",
                        children: [
                            Text(text: "Dynamically mounted via mount()")
                        ]
                    )
                }

                ::page HomePage {
                    title: "SPA Home"

                    update mountWidgetFromPage() {
                        mount("#page-slot", "WidgetCard");
                    }

                    update serverMountAndRedirect() {
                        u = findFirstUser();
                        mount("#page-slot", "WidgetCard");
                        goto "/gallery";
                    }

                    child: Container(
                        children: [
                            Link(href: "/gallery", text: "Go Gallery"),
                            Link(href: "https://extendedweb.io", text: "External Docs"),
                            Link(href: "/gallery", reload: true, text: "Hard Reload"),
                            Container(id: "page-slot", children: [AccountBadge()])
                        ]
                    )
                }

                ::page GalleryPage {
                    title: "SPA Gallery"
                    child: Container(
                        children: [
                            Text(text: "Gallery View Content"),
                            Link(href: "/", text: "Back Home")
                        ]
                    )
                }

                ::routes default {
                    HomePage: /
                    GalleryPage: /gallery
                }

                ::project SpaDemo {
                    name: "SpaDemo"
                    version: "1.0.0"
                    routes: [default]
                }
                """);

        Path settingsFile = tempDir.resolve("settings.json");
        Files.writeString(settingsFile, """
                {
                  "project": {
                    "name": "SpaDemo",
                    "package": "io.extendedweb.spademo",
                    "project-file": "%s",
                    "version": "1.0.0"
                  },
                  "server": {
                    "endpoints": {
                      "api": "/ajax",
                      "public": "/api",
                      "state": "/app-state",
                      "javascript": "/scripts",
                      "stylesheets": "/css",
                      "images": "/image",
                      "files": "/attachments"
                    }
                  },
                  "databases": [
                    {
                      "connection": {
                        "name": "default",
                        "type": "sqlite",
                        "path": "%s"
                      }
                    }
                  ]
                }
                """.formatted(
                srcDir.resolve("App.aloft").toString().replace("\\", "\\\\"),
                tempDir.resolve("spademo.sqlite").toString().replace("\\", "\\\\")
        ));

        AppConfig cfg = new AppConfig(settingsFile.toString());
        assertEquals("/app-state", cfg.getRoutes().state());
        assertEquals("/scripts", cfg.getRoutes().javascript());
        assertEquals("/api", cfg.getRoutes().publicApi());

        AloftCompiler compiler = new AloftCompiler(cfg, false);
        assertFalse(compiler.hasErrors(), () -> "Compiler should succeed without errors: " + compiler.getErrors());

        // Verify updates.js compiles mount() in BOTH components and ::page, goto -> router.push, and ::update static schema
        String updatesJs = compiler.getRegister().buildUpdatesJs();
        assertTrue(updatesJs.contains("window.__aloftStatic"), "updates.js must expose __aloftStatic schema");
        assertTrue(updatesJs.contains("\"User\":[\"name\"]"), "updates.js must include User::name static field");
        assertTrue(updatesJs.contains("\"AccountBadge.loadAccount\""), "updates.js must mark ::update loadAccount as static");
        assertTrue(updatesJs.contains("{ staticUpdate: true }"), "static backend update must pass staticUpdate: true");
        assertTrue(updatesJs.contains("window.Aloft.mount(\"#widget-slot\", \"AccountBadge\")"), "component update mount() should compile to Aloft.mount");
        assertTrue(updatesJs.contains("window.Aloft.mount(\"#page-slot\", \"WidgetCard\")"), "::page update mount() should compile to Aloft.mount");
        assertTrue(updatesJs.contains("window.Aloft.router.push(\"/gallery\")"), "goto should compile to Aloft.router.push");

        DebugServer server = new DebugServer(compiler, 0, false, true);
        try {
            int port = server.engine().getHttpLocalPort();
            String base = "http://127.0.0.1:" + port;
            HttpClient http = HttpClient.newHttpClient();
            JSONParser parser = new JSONParser();

            // 1. Custom javascript endpoint serves aloft.bundle.js with web-only minimal localStorage cache & onStaticChange
            HttpResponse<String> clientJsRes = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/scripts/client.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, clientJsRes.statusCode());
            assertTrue(clientJsRes.body().contains("window.Aloft = Aloft"));
            assertTrue(clientJsRes.body().contains("aloft:views:"));
            assertTrue(clientJsRes.body().contains("minifyHtml"));
            assertTrue(clientJsRes.body().contains("onStaticChange"));

            // 2. SSR Home page wraps content in #aloft-app, injects __aloftEndpoints, and marks internal Links with data-aloft-link="true"
            HttpResponse<String> homeRes = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, homeRes.statusCode());
            String homeHtml = homeRes.body();
            assertTrue(homeHtml.contains("id=\"aloft-app\""), "Home HTML must contain #aloft-app root");
            assertTrue(homeHtml.contains("\"state\":\"/app-state\""), "Home HTML must inject configured state endpoint");
            assertTrue(homeHtml.contains("<script src=\"/scripts/client.js\"></script>"), "Home HTML must load configured client.js");
            assertTrue(homeHtml.contains("data-aloft-link=\"true\""), () -> "Internal Link must auto-mark data-aloft-link; html=" + homeHtml);
            assertTrue(homeHtml.contains("href=\"/gallery\""), "Internal Link must preserve href");
            assertTrue(homeHtml.contains("href=\"https://extendedweb.io\""), "External Link must preserve href");
            assertTrue(homeHtml.contains("data-aloft-reload=\"true\""), "reload: true Link must opt out of SPA");

            // 3. POST /app-state route transition + view hash cacheHit verification
            HttpResponse<String> route1Res = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/app-state"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/gallery\",\"cached\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, route1Res.statusCode());
            JSONObject route1 = (JSONObject) parser.parse(route1Res.body());
            assertEquals(Boolean.TRUE, route1.get("ok"));
            assertEquals("GalleryPage", route1.get("page"));
            assertEquals("SPA Gallery", route1.get("title"));
            assertEquals(Boolean.FALSE, route1.get("cacheHit"));
            assertTrue(String.valueOf(route1.get("html")).contains("Gallery View Content"));
            String galleryHash = String.valueOf(route1.get("hash"));
            assertFalse(galleryHash.isBlank());

            // Repeat with matching cached hash -> cacheHit: true, no redundant HTML sent!
            HttpResponse<String> route2Res = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/app-state"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/gallery\",\"cached\":{\"route:/gallery\":\"" + galleryHash + "\"}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject route2 = (JSONObject) parser.parse(route2Res.body());
            assertEquals(Boolean.TRUE, route2.get("cacheHit"));
            assertNull(route2.get("html"), "Cache hit must omit redundant HTML payload");

            // 4. POST /app-state component mount() + component cacheHit verification
            HttpResponse<String> mount1Res = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/app-state"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"mount\":\"WidgetCard\",\"target\":\"#page-slot\",\"cached\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject mount1 = (JSONObject) parser.parse(mount1Res.body());
            assertEquals(Boolean.TRUE, mount1.get("ok"));
            assertEquals("WidgetCard", mount1.get("component"));
            assertEquals("#page-slot", mount1.get("target"));
            assertEquals(Boolean.FALSE, mount1.get("cacheHit"));
            assertTrue(String.valueOf(mount1.get("html")).contains("Mounted Widget"));
            String widgetHash = String.valueOf(mount1.get("hash"));

            HttpResponse<String> mount2Res = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/app-state"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"mount\":\"WidgetCard\",\"target\":\"#page-slot\",\"cached\":{\"comp:WidgetCard\":\"" + widgetHash + "\"}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject mount2 = (JSONObject) parser.parse(mount2Res.body());
            assertEquals(Boolean.TRUE, mount2.get("cacheHit"));
            assertNull(mount2.get("html"));

            // 5. Backend update inside ::page executing mount() and goto
            HttpResponse<String> pageUpdateRes = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/update/HomePage/serverMountAndRedirect"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[],\"dom\":{},\"state\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject pageUpdate = (JSONObject) parser.parse(pageUpdateRes.body());
            assertEquals(Boolean.TRUE, pageUpdate.get("ok"));
            assertEquals("/gallery", pageUpdate.get("navigate"));
            JSONArray mountsArr = (JSONArray) pageUpdate.get("mounts");
            assertNotNull(mountsArr);
            assertEquals(1, mountsArr.size());
            JSONObject firstMount = (JSONObject) mountsArr.get(0);
            assertEquals("#page-slot", firstMount.get("target"));
            assertEquals("WidgetCard", firstMount.get("component"));

            // 6. Static (::var) model variable session caching + onStaticChange callback on rename!
            _AloftModel userModel = server.getCallableRuntime().getModel("User");
            assertNotNull(userModel);
            assertTrue(userModel.isStaticField("name"), "User::name must be flagged as static");
            assertFalse(userModel.isStaticField("email"), "User.email must not be static");

            List<_AloftModel.StaticChangeEvent> receivedCallbacks = new ArrayList<>();
            userModel.onStaticChange("name", receivedCallbacks::add);

            // Initial static update loads User::name once
            HttpResponse<String> loadAccRes = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/update/AccountBadge/loadAccount"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[],\"dom\":{},\"state\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject loadAcc = (JSONObject) parser.parse(loadAccRes.body());
            JSONObject staticState1 = (JSONObject) loadAcc.get("staticState");
            assertNotNull(staticState1);
            assertEquals("Demo Developer", staticState1.get("User.name"));
            assertEquals("Demo Developer", staticState1.get("fullName"));
            JSONObject versions1 = (JSONObject) loadAcc.get("staticVersions");
            assertEquals(1L, ((Number) versions1.get("User")).longValue());

            // Normal SPA navigation with staticVersions: { User: 1 } -> staticCacheHit: true (no refetch!)
            HttpResponse<String> steadyStateRes = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/app-state"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/\",\"staticVersions\":{\"User\":1}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject steady = (JSONObject) parser.parse(steadyStateRes.body());
            assertEquals(Boolean.TRUE, steady.get("staticCacheHit"));
            assertNull(steady.get("staticState"));

            // User changes their name -> triggers _AloftModel.onStaticChange("name") callback & emits staticUpdated!
            HttpResponse<String> renameRes = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/update/AccountBadge/renameAccount"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[\"Alex Rivera\"],\"dom\":{},\"state\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            String devCookie = extractSessionCookie(renameRes);
            assertNotNull(devCookie);
            JSONObject rename = (JSONObject) parser.parse(renameRes.body());
            assertEquals(Boolean.TRUE, rename.get("ok"));
            assertEquals(1, receivedCallbacks.size(), "Model onStaticChange callback must fire when User::name updates");
            assertEquals("Demo Developer", receivedCallbacks.get(0).oldValue());
            assertEquals("Alex Rivera", receivedCallbacks.get(0).newValue());
            assertEquals(2L, receivedCallbacks.get(0).revision());

            JSONArray staticUpdated = (JSONArray) rename.get("staticUpdated");
            assertNotNull(staticUpdated);
            assertEquals(1, staticUpdated.size());
            JSONObject evtJson = (JSONObject) staticUpdated.get(0);
            assertEquals("User.name", evtJson.get("key"));
            assertEquals("Alex Rivera", evtJson.get("value"));
            assertEquals(2L, ((Number) evtJson.get("version")).longValue());

            // Stale tab in the SAME session sending staticVersions: { User: 1 } automatically receives refreshed staticState!
            HttpResponse<String> staleRes = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/app-state"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", devCookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/\",\"staticVersions\":{\"User\":1}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject stale = (JSONObject) parser.parse(staleRes.body());
            assertEquals(Boolean.FALSE, stale.get("staticCacheHit"));
            JSONObject refreshed = (JSONObject) stale.get("staticState");
            assertNotNull(refreshed);
            assertEquals("Alex Rivera", refreshed.get("User.name"));
        } finally {
            server.stop();
        }
    }

    @Test
    void perSessionStaticScopingAuthMiddlewareOnStaticCallbackReactiveTemplatesHmrAndNewScaffoldWork(@TempDir Path tempDir) throws Exception {
        // 1. Test `aloft new` project scaffolding compiles cleanly with zero errors!
        Path scaffoldDir = tempDir.resolve("demo-portal");
        io.extendedweb.aloft.server.run.cli.commands.keywords.New.scaffoldProject("DemoPortal", scaffoldDir);
        assertTrue(Files.exists(scaffoldDir.resolve("settings.json")));
        assertTrue(Files.exists(scaffoldDir.resolve("src/Project.aloft")));
        AppConfig scaffoldCfg = new AppConfig(scaffoldDir.resolve("settings.json").toString());
        AloftCompiler scaffoldCompiler = new AloftCompiler(scaffoldCfg, false);
        assertFalse(scaffoldCompiler.hasErrors(), () -> "Scaffolded project should compile cleanly: " + scaffoldCompiler.getErrors());

        // 2. Full per-session isolation + through auth middleware + on User::name + reactive templates + HMR
        Path srcDir = tempDir.resolve("sess-app/src");
        Files.createDirectories(srcDir);
        Files.writeString(srcDir.resolve("App.aloft"), """
                model User {
                    table: "users"
                    primaryKey: "id"
                    fillable: ["name", "email", "role"]
                    id int
                    *::name string
                    *email string
                    role string = "member"

                    on ::name(next, prev) {
                        changed = next;
                    }
                }

                query findUserByEmail(email) {
                    from: User
                    where: { email: email }
                    first: true
                }

                component AccountPanel {
                    ::displayName string = ""

                    on User::name(next, prev) {
                        this.displayName = next;
                    }

                    update loginByEmail(email) {
                        u = findUserByEmail(email);
                        if (u isset) {
                            login(u);
                        }
                    }

                    update signOut() {
                        logout();
                    }

                    update renameUserByEmail(email, newName) {
                        u = findUserByEmail(email);
                        if (u isset) {
                            User.update(u.id, { name: newName });
                        }
                    }

                    mount: Container(
                        children: [
                            Text(text: "Welcome, ${User::name}", show: "authenticated"),
                            Container(repeat: "tasks", as: "task", children: [
                                Text(text: "${task.title}")
                            ])
                        ]
                    )
                }

                ::page LoginPage {
                    title: "Sign In"
                    child: AccountPanel()
                }

                ::page SecretPage through auth {
                    title: "Secret Dashboard"
                    child: Container(children: [Text(text: "Protected Content")])
                }

                ::routes default {
                    LoginPage: /login
                    SecretPage: /secret
                }

                ::project SessDemo {
                    name: "SessDemo"
                    version: "1.0.0"
                    routes: [default]
                }
                """);

        Path settings = tempDir.resolve("sess-app/settings.json");
        Files.writeString(settings, """
                {
                  "project": {
                    "name": "SessDemo",
                    "package": "io.extendedweb.sessdemo",
                    "project-file": "%s",
                    "version": "1.0.0"
                  },
                  "databases": [
                    {
                      "connection": {
                        "name": "default",
                        "type": "sqlite",
                        "path": "%s"
                      }
                    }
                  ]
                }
                """.formatted(
                srcDir.resolve("App.aloft").toString().replace("\\", "\\\\"),
                tempDir.resolve("sess-app/sess.sqlite").toString().replace("\\", "\\\\")
        ));

        AppConfig cfg = new AppConfig(settings.toString());
        AloftCompiler compiler = new AloftCompiler(cfg, false);
        assertFalse(compiler.hasErrors(), () -> "App should compile cleanly: " + compiler.getErrors());

        String updatesJs = compiler.getRegister().buildUpdatesJs();
        assertTrue(updatesJs.contains("window.Aloft.onStaticChange('User.name'"), "on User::name must compile to Aloft.onStaticChange");

        DebugServer server = new DebugServer(compiler, 0, false, true);
        try {
            // Seed two distinct users (User A and User B)
            _AloftModel userModel = server.getCallableRuntime().getModel("User");
            userModel.create(Map.of("name", "Alice", "email", "alice@aloft.dev", "role", "admin"));
            userModel.create(Map.of("name", "Bob", "email", "bob@aloft.dev", "role", "member"));

            int port = server.engine().getHttpLocalPort();
            String base = "http://127.0.0.1:" + port;
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
            JSONParser parser = new JSONParser();

            // 1. Reactive HTML markers on /login
            HttpResponse<String> loginPage = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/login")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, loginPage.statusCode());
            assertTrue(loginPage.body().contains("data-aloft-interp=\"Welcome, ${User::name}\""));
            assertTrue(loginPage.body().contains("data-aloft-if=\"authenticated\""));
            assertTrue(loginPage.body().contains("data-aloft-repeat=\"tasks\""));
            assertTrue(loginPage.body().contains("data-aloft-as=\"task\""));
            assertTrue(loginPage.body().contains("window.__aloftDev=true"));

            // 2. Unauthenticated access to `::page SecretPage through auth` is blocked!
            HttpResponse<String> unauthGet = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/secret")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(302, unauthGet.statusCode());
            assertEquals("/login", unauthGet.headers().firstValue("Location").orElse(""));

            HttpResponse<String> unauthState = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/state"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/secret\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(401, unauthState.statusCode());
            JSONObject unauthJson = (JSONObject) parser.parse(unauthState.body());
            assertEquals("/login", unauthJson.get("redirect"));

            // 3. Log in User A (Alice) and User B (Bob) in two separate sessions!
            HttpResponse<String> aliceLogin = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/update/AccountPanel/loginByEmail"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[\"alice@aloft.dev\"],\"dom\":{},\"state\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            String aliceCookie = extractSessionCookie(aliceLogin);
            assertNotNull(aliceCookie, "Alice must receive aloft_session cookie");
            JSONObject aliceLoginJson = (JSONObject) parser.parse(aliceLogin.body());
            assertEquals(Boolean.TRUE, aliceLoginJson.get("authenticated"), () -> "Alice login body: " + aliceLogin.body());

            HttpResponse<String> bobLogin = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/update/AccountPanel/loginByEmail"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[\"bob@aloft.dev\"],\"dom\":{},\"state\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            String bobCookie = extractSessionCookie(bobLogin);
            assertNotNull(bobCookie, "Bob must receive distinct aloft_session cookie");
            assertNotEquals(aliceCookie, bobCookie);

            // Authenticated Alice can now access /secret!
            HttpResponse<String> authSecret = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/secret"))
                            .header("Cookie", aliceCookie)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, authSecret.statusCode());
            assertTrue(authSecret.body().contains("Protected Content"));

            // 4. Alice renames herself -> ONLY Alice's session static revision bumps! Bob stays staticCacheHit: true!
            HttpResponse<String> aliceRename = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/update/AccountPanel/renameUserByEmail"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", aliceCookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[\"alice@aloft.dev\",\"Alice Prime\"],\"dom\":{},\"state\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject renameJson = (JSONObject) parser.parse(aliceRename.body());
            assertEquals(Boolean.TRUE, renameJson.get("ok"));
            JSONObject aliceVersions = (JSONObject) renameJson.get("staticVersions");
            assertEquals(2L, ((Number) aliceVersions.get("User")).longValue(), "Alice's session rev must bump to 2");

            // Bob checks /state with staticVersions: { User: 1 } -> STILL staticCacheHit: true!
            HttpResponse<String> bobState = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/state"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", bobCookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/secret\",\"staticVersions\":{\"User\":1}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, bobState.statusCode());
            JSONObject bobJson = (JSONObject) parser.parse(bobState.body());
            assertEquals(Boolean.TRUE, bobJson.get("staticCacheHit"), "Bob's session must NOT be invalidated by Alice's rename");

            // Alice's second tab sending stale staticVersions: { User: 1 } receives refreshed "Alice Prime"!
            HttpResponse<String> aliceStaleTab = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/state"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", aliceCookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/secret\",\"staticVersions\":{\"User\":1}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject aliceStaleJson = (JSONObject) parser.parse(aliceStaleTab.body());
            assertEquals(Boolean.FALSE, aliceStaleJson.get("staticCacheHit"));
            assertEquals("Alice Prime", ((JSONObject) aliceStaleJson.get("staticState")).get("User.name"));

            // 5. Alice signs out -> clearSession: true and /secret returns 302 -> /login again
            HttpResponse<String> aliceLogout = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/update/AccountPanel/signOut"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", aliceCookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[],\"dom\":{},\"state\":{}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            JSONObject logoutJson = (JSONObject) parser.parse(aliceLogout.body());
            assertEquals(Boolean.TRUE, logoutJson.get("clearSession"));
            assertEquals(Boolean.FALSE, logoutJson.get("authenticated"));

            HttpResponse<String> afterLogout = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/secret"))
                            .header("Cookie", aliceCookie)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(302, afterLogout.statusCode());

            // 6. Hot reload bumps /__aloft/hmr version
            HttpResponse<String> hmr1 = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/hmr")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(1L, ((Number) ((JSONObject) parser.parse(hmr1.body())).get("version")).longValue());
            server.reload();
            HttpResponse<String> hmr2 = http.send(
                    HttpRequest.newBuilder(URI.create(base + "/__aloft/hmr")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(2L, ((Number) ((JSONObject) parser.parse(hmr2.body())).get("version")).longValue());
        } finally {
            server.stop();
        }
    }

    private static String extractSessionCookie(HttpResponse<?> res) {
        return res.headers().allValues("Set-Cookie").stream()
                .filter(v -> v.startsWith("aloft_session="))
                .map(v -> v.split(";", 2)[0])
                .findFirst()
                .orElse(null);
    }
}
