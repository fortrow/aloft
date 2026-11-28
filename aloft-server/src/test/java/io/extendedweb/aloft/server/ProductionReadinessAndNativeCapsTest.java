package io.extendedweb.aloft.server;

import com.fortrow.jflux.db.Db;
import com.fortrow.jflux.db.connectors.details.DbConnectionSqlLiteDetails;
import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.PublicServerConfig;
import io.extendedweb.aloft.lib.model.AloftModelField;
import io.extendedweb.aloft.lib.modules.AloftModuleLoader;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;
import io.extendedweb.aloft.server.base.http.engine.AloftHttpServer;
import io.extendedweb.aloft.server.base.http.engine.AloftSecurityPolicy;
import io.extendedweb.aloft.server.base.http.engine.AloftServerConfig;
import io.extendedweb.aloft.server.base.http.engine.FastRouter;
import io.extendedweb.aloft.server.compiler.codegen.rust.RustNativeEmitter;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.compiler.ir.AloftAppIR;
import io.extendedweb.aloft.server.db.AloftMigrationManager;
import io.extendedweb.aloft.server.run.cli.commands.keywords.Migrate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verifies:
 * 1. Rust AST module capability compilation (`Camera.capture`, `AppLinks.openUrl`, `Bitwise.setBit`, `Intl.t`)
 *    plus Android JNI (`AloftCapabilityDispatcher.java` + `AloftNativeActivity.java`) & iOS Swift C-FFI
 *    (`AloftCapabilityDispatcher.swift` `@_cdecl("aloft_ios_invoke_capability")`) generation.
 * 2. Versioned DB migrations (`AloftMigrationManager` & `Migrate` up / status / idempotent skip / rollback).
 * 3. Configurable CORS preflight & allowlist + double-submit cookie CSRF enforcement in `AloftHttpServer`.
 */
public class ProductionReadinessAndNativeCapsTest {

    @Test
    void compilesModuleCallsInRustAndEmitsMobileFfiDispatchers(@TempDir Path tmp) throws Exception {
        Path srcDir = tmp.resolve("src");
        Files.createDirectories(srcDir);

        Files.writeString(srcDir.resolve("Project.aloft"), """
                source ./Routes.aloft

                ::project NativeCapsApp {
                    name: "NativeCapsApp"
                    version: "1.0.0"
                    routes: default
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("Routes.aloft"), """
                source ./HomePage.aloft

                ::routes default {
                    HomePage: /
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("HomePage.aloft"), """
                source ./HomeView.aloft

                ::page HomePage {
                    title: "Native Caps"
                    child: HomeView()
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("HomeView.aloft"), """
                component HomeView {
                    var status = "ready"
                    var flags = 0
                    mount: Column(children: [
                        Header(text: "Native Capabilities"),
                        Button(id: "capBtn", text: "Run", onClick: "runCaps")
                    ])
                    update runCaps() {
                        var photo = Camera.capture({ quality: 0.9 })
                        var link = AppLinks.openUrl("https://extendedweb.io")
                        var mask = Bitwise.setBit(5, 1)
                        var greeting = Intl.t("welcome", { name: "Aloft" })
                        var secret = SecureStorage.get("api_token")
                        this.flags = mask
                        this.status = greeting
                    }
                }
                """, StandardCharsets.UTF_8);

        AloftCompiler compiler = new AloftCompiler(srcDir.toString(), false);
        assertFalse(compiler.hasErrors(), "Unexpected compiler errors: " + compiler.getErrors());

        AloftAppIR ir = AloftAppIR.from(compiler);
        ir.getBuildConfig().getDesktop().setEnabled(true);
        ir.getBuildConfig().getAndroid().setEnabled(true);
        ir.getBuildConfig().getIos().setEnabled(true);

        Path nativeOut = tmp.resolve("dist-native");
        List<Path> written = new RustNativeEmitter().emit(ir, nativeOut);
        assertFalse(written.isEmpty());

        // Verify Rust AST emitter compiled module calls into ctx.capabilities.invoke(...)
        String homeRs = Files.readString(nativeOut.resolve("src/ui/home_view.rs"));
        assertTrue(homeRs.contains("ctx.capabilities.invoke(\"camera\", \"capture\""), homeRs);
        assertTrue(homeRs.contains("ctx.capabilities.invoke(\"applinks\", \"openUrl\""), homeRs);
        assertTrue(homeRs.contains("ctx.capabilities.invoke(\"bitwise\", \"setBit\""), homeRs);
        assertTrue(homeRs.contains("ctx.capabilities.invoke(\"intl\", \"t\""), homeRs);
        assertTrue(homeRs.contains("ctx.capabilities.invoke(\"secure-storage\", \"get\""), homeRs);

        // Verify Android JNI dispatcher + AloftNativeActivity + Manifest wiring (zero Material/AppCompat)
        Path androidManifest = nativeOut.resolve("mobile/android/app/src/main/AndroidManifest.xml");
        assertTrue(Files.exists(androidManifest));
        String manifestXml = Files.readString(androidManifest);
        assertTrue(manifestXml.contains("android:name=\".AloftNativeActivity\""), manifestXml);

        Path androidPkg = nativeOut.resolve("mobile/android/app/src/main/java").resolve(
                ir.getBuildConfig().getAndroid().getApplicationId().replace('.', '/'));
        Path dispatcherJava = androidPkg.resolve("capabilities/AloftCapabilityDispatcher.java");
        Path activityJava = androidPkg.resolve("AloftNativeActivity.java");
        assertTrue(Files.exists(dispatcherJava), "Missing AloftCapabilityDispatcher.java");
        assertTrue(Files.exists(activityJava), "Missing AloftNativeActivity.java");
        String dispatcherSrc = Files.readString(dispatcherJava);
        assertTrue(dispatcherSrc.contains("public static String invoke("));
        assertTrue(dispatcherSrc.contains("\"camera\""));
        assertTrue(dispatcherSrc.contains("\"applinks\""));
        String activitySrc = Files.readString(activityJava);
        assertTrue(activitySrc.contains("extends NativeActivity"));
        assertTrue(activitySrc.contains("public static String invokeCapability("));

        // Verify iOS Swift C-FFI dispatcher + header
        Path swiftDispatcher = nativeOut.resolve("mobile/ios/Sources/Capabilities/AloftCapabilityDispatcher.swift");
        Path ffiHeader = nativeOut.resolve("mobile/ios/Sources/Capabilities/AloftCapabilitiesFFI.h");
        assertTrue(Files.exists(swiftDispatcher), "Missing AloftCapabilityDispatcher.swift");
        assertTrue(Files.exists(ffiHeader), "Missing AloftCapabilitiesFFI.h");
        String swiftSrc = Files.readString(swiftDispatcher);
        assertTrue(swiftSrc.contains("@_cdecl(\"aloft_ios_invoke_capability\")"));
        assertTrue(swiftSrc.contains("@_cdecl(\"aloft_ios_free_string\")"));
        assertTrue(swiftSrc.contains("AloftCameraBridge"));
        assertTrue(swiftSrc.contains("AloftAppLinksBridge"));
    }

    @Test
    void runsVersionedMigrationsStatusAndRollback(@TempDir Path tmp) throws Exception {
        Path dbFile = tmp.resolve("migrations_test.sqlite");
        try (Db db = new Db(new DbConnectionSqlLiteDetails(dbFile.toString()))) {
            _AloftModel users = new _AloftModel("User")
                    .addField(new AloftModelField("email", "varchar(255)").setUnique(true))
                    .addField(new AloftModelField("name", "varchar(120)"));
            _AloftModel posts = new _AloftModel("Post")
                    .addField(new AloftModelField("title", "varchar(200)"))
                    .addField(new AloftModelField("body", "text"));

            // 1. Initially pending
            List<AloftMigrationManager.ModelMigrationStatus> before = AloftMigrationManager.status(List.of(users, posts), db);
            assertEquals(2, before.size());
            assertTrue(before.stream().allMatch(s -> s.state() == AloftMigrationManager.StatusState.PENDING));

            // 2. Migrate up batch 1
            AloftMigrationManager.UpReport up1 = AloftMigrationManager.migrateUp(List.of(users, posts), db);
            assertEquals(1, up1.batch());
            assertEquals(List.of("users", "posts"), up1.migratedTables());
            assertTrue(up1.skippedTables().isEmpty());
            assertEquals(2, up1.appliedVersions().size());

            // 3. Re-running with unchanged schema skips both tables
            AloftMigrationManager.UpReport up2 = AloftMigrationManager.migrateUp(List.of(users, posts), db);
            assertTrue(up2.migratedTables().isEmpty());
            assertEquals(List.of("users", "posts"), up2.skippedTables());

            // 4. Status reports APPLIED
            List<AloftMigrationManager.ModelMigrationStatus> applied = AloftMigrationManager.status(List.of(users, posts), db);
            assertTrue(applied.stream().allMatch(s -> s.state() == AloftMigrationManager.StatusState.APPLIED));

            // 5. Add a new model in batch 2
            _AloftModel comments = new _AloftModel("Comment")
                    .addField(new AloftModelField("body", "text"));
            AloftMigrationManager.UpReport up3 = AloftMigrationManager.migrateUp(List.of(users, posts, comments), db);
            assertEquals(2, up3.batch());
            assertEquals(List.of("comments"), up3.migratedTables());
            assertEquals(List.of("users", "posts"), up3.skippedTables());

            // 6. Rollback 1 step -> drops only `comments` (batch 2), preserves `users` and `posts`
            AloftMigrationManager.RollbackReport rb1 = AloftMigrationManager.rollback(db, 1);
            assertEquals(List.of(2), rb1.rolledBackBatches());
            assertEquals(List.of("comments"), rb1.droppedTables());

            List<AloftMigrationManager.ModelMigrationStatus> afterRb1 =
                    AloftMigrationManager.status(List.of(users, posts, comments), db);
            assertEquals(AloftMigrationManager.StatusState.APPLIED, afterRb1.get(0).state());
            assertEquals(AloftMigrationManager.StatusState.APPLIED, afterRb1.get(1).state());
            assertEquals(AloftMigrationManager.StatusState.PENDING, afterRb1.get(2).state());

            // 7. Rollback remaining batch 1 -> drops `posts` and `users`
            AloftMigrationManager.RollbackReport rb2 = AloftMigrationManager.rollback(db, 1);
            assertEquals(List.of(1), rb2.rolledBackBatches());
            assertTrue(rb2.droppedTables().contains("users"));
            assertTrue(rb2.droppedTables().contains("posts"));
            assertTrue(AloftMigrationManager.listApplied(db).isEmpty());
        }

        // Also verify Migrate CLI static helpers (status + up + rollback) end-to-end with settings.json
        Path srcDir = tmp.resolve("cli-src");
        Files.createDirectories(srcDir);
        Files.writeString(srcDir.resolve("Task.aloft"), """
                model Task {
                    var title
                    var done
                }
                """, StandardCharsets.UTF_8);
        Path cfgFile = tmp.resolve("settings.json");
        Path cliDb = tmp.resolve("cli_migrate.sqlite");
        Files.writeString(cfgFile, """
                {
                  "project": { "name": "MigrateCliTest", "package": "io.test", "version": "1.0.0" },
                  "databases": [
                    { "connection": { "name": "default", "type": "sqlite", "path": "%s" } }
                  ]
                }
                """.formatted(cliDb.toString().replace("\\", "\\\\")), StandardCharsets.UTF_8);

        Migrate.MigrationResult stBefore = Migrate.runStatus(cfgFile.toString(), srcDir.toString());
        assertTrue(stBefore.isSuccess(), "Errors: " + stBefore.getErrors());
        assertEquals(1, stBefore.getStatuses().size());
        assertEquals(AloftMigrationManager.StatusState.PENDING, stBefore.getStatuses().get(0).state());

        Migrate.MigrationResult upRes = Migrate.runMigration(cfgFile.toString(), srcDir.toString());
        assertTrue(upRes.isSuccess(), "Errors: " + upRes.getErrors());
        assertEquals(List.of("tasks"), upRes.getMigratedTables());

        Migrate.MigrationResult rbRes = Migrate.runRollback(cfgFile.toString(), 1);
        assertTrue(rbRes.isSuccess(), "Errors: " + rbRes.getErrors());
        assertEquals(List.of("tasks"), rbRes.getDroppedTables());
    }

    @Test
    void enforcesConfigurableCorsAndCsrfProtection(@TempDir Path tmp) throws Exception {
        FastRouter router = new FastRouter();
        router.get("/api/ping", (req, res) -> res.json("{\"ok\":true}"));
        router.post("/api/items", (req, res) -> res.json("{\"created\":true}"));
        router.post("/health", (req, res) -> res.json("{\"healthy\":true}"));

        AloftSecurityPolicy policy = AloftSecurityPolicy.builder()
                .disableRateLimit()
                .cors(true, Set.of("https://app.extendedweb.io"), Set.of("GET", "POST", "OPTIONS"),
                        Set.of("Content-Type", "X-Aloft-CSRF-Token"), true, 300)
                .csrf(true)
                .build();

        AloftServerConfig cfg = AloftServerConfig.builder()
                .httpPort(0)
                .localhostOnly(true)
                .securityPolicy(policy)
                .build();

        try (AloftHttpServer server = new AloftHttpServer(cfg, router).start()) {
            int port = server.getHttpLocalPort();
            HttpClient client = HttpClient.newHttpClient();

            // 1. Allowed origin OPTIONS preflight -> 204 + CORS headers
            HttpResponse<String> preflightOk = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/items"))
                            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                            .header("Origin", "https://app.extendedweb.io")
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(204, preflightOk.statusCode());
            assertEquals("https://app.extendedweb.io", preflightOk.headers().firstValue("Access-Control-Allow-Origin").orElse(""));
            assertEquals("true", preflightOk.headers().firstValue("Access-Control-Allow-Credentials").orElse(""));
            assertEquals("300", preflightOk.headers().firstValue("Access-Control-Max-Age").orElse(""));

            // 2. Disallowed origin OPTIONS preflight -> 403
            HttpResponse<String> preflightBlocked = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/items"))
                            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                            .header("Origin", "https://evil.example")
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(403, preflightBlocked.statusCode());

            // 3. GET issues CSRF cookie + header + CORS header
            HttpResponse<String> getRes = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/ping"))
                            .GET()
                            .header("Origin", "https://app.extendedweb.io")
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, getRes.statusCode());
            assertEquals("https://app.extendedweb.io", getRes.headers().firstValue("Access-Control-Allow-Origin").orElse(""));
            String csrfToken = getRes.headers().firstValue("X-Aloft-CSRF-Token").orElse("");
            assertFalse(csrfToken.isBlank(), "Expected server to issue CSRF token");
            String setCookie = getRes.headers().firstValue("Set-Cookie").orElse("");
            assertTrue(setCookie.contains("aloft_csrf=" + csrfToken), "Expected aloft_csrf Set-Cookie: " + setCookie);

            // 4. POST without CSRF token -> 403
            HttpResponse<String> postMissing = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/items"))
                            .POST(HttpRequest.BodyPublishers.ofString("{}"))
                            .header("Content-Type", "application/json")
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(403, postMissing.statusCode());
            assertTrue(postMissing.body().contains("CSRF"));

            // 5. POST with matching double-submit cookie + header -> 200
            HttpResponse<String> postValid = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/items"))
                            .POST(HttpRequest.BodyPublishers.ofString("{}"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", "aloft_csrf=" + csrfToken)
                            .header("X-Aloft-CSRF-Token", csrfToken)
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, postValid.statusCode());
            assertTrue(postValid.body().contains("\"created\":true"));

            // 6. Exempt path (/health) accepts POST without CSRF token -> 200
            HttpResponse<String> postExempt = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/health"))
                            .POST(HttpRequest.BodyPublishers.noBody())
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, postExempt.statusCode());
        }

        // Verify PublicServerConfig parses cors & csrf sections from settings.json
        Path cfgPath = tmp.resolve("cors-csrf-settings.json");
        Files.writeString(cfgPath, """
                {
                  "project": { "name": "SecTest" },
                  "server": {
                    "public": {
                      "cors": {
                        "enabled": true,
                        "allowed-origins": ["https://extendedweb.io"],
                        "allow-credentials": true,
                        "max-age-seconds": 900
                      },
                      "csrf": {
                        "enabled": true,
                        "cookie-name": "custom_csrf",
                        "header-name": "X-Custom-CSRF",
                        "exempt-paths": ["/webhooks/*"]
                      }
                    }
                  }
                }
                """, StandardCharsets.UTF_8);
        AppConfig parsed = new AppConfig(cfgPath.toString());
        PublicServerConfig pub = parsed.getPublicServerConfig();
        assertTrue(pub.isCorsEnabled());
        assertEquals(Set.of("https://extendedweb.io"), pub.getCorsAllowedOrigins());
        assertTrue(pub.isCorsAllowCredentials());
        assertEquals(900L, pub.getCorsMaxAgeSeconds());
        assertTrue(pub.isCsrfEnabled());
        assertEquals("custom_csrf", pub.getCsrfCookieName());
        assertEquals("X-Custom-CSRF", pub.getCsrfHeaderName());
        assertEquals(Set.of("/webhooks/*"), pub.getCsrfExemptPaths());
    }

    @Test
    void compilesNativeMathSlotsMountAndSeparateProjectsPerBuildType(@TempDir Path tmp) throws Exception {
        // 1. Verify AloftRt Math & stdlib parity in Java
        assertEquals(10.0, io.extendedweb.aloft.bridge.AloftRt.mathClamp(25, 0, 10));
        assertEquals(50.0, io.extendedweb.aloft.bridge.AloftRt.mathLerp(0, 100, 0.5));
        assertEquals(5.0, io.extendedweb.aloft.bridge.AloftRt.mathHypot(3, 4));
        assertEquals("3.14", io.extendedweb.aloft.bridge.AloftRt.toFixed(io.extendedweb.aloft.bridge.AloftRt.PI, 2));
        assertEquals(List.of("a", "b", "c"), io.extendedweb.aloft.bridge.AloftRt.split("a,b,c", ","));
        assertEquals(List.of(1L, 2L, 3L), io.extendedweb.aloft.bridge.AloftRt.range(1, 4));

        // 2. Separate ::project per build type (web, desktop, mobile) + native functions in .aloft
        Path srcDir = tmp.resolve("multi-src");
        Files.createDirectories(srcDir);

        Files.writeString(srcDir.resolve("WebRoutes.aloft"), """
                source ./WebPage.aloft
                ::routes webRoutes {
                    WebPage: /
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("MobileRoutes.aloft"), """
                source ./MobilePage.aloft
                ::routes mobileRoutes {
                    MobilePage: /
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("WebPage.aloft"), """
                source ./CalcView.aloft
                ::page WebPage {
                    title: "Web Portal"
                    child: CalcView()
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("MobilePage.aloft"), """
                source ./CalcView.aloft
                ::page MobilePage {
                    title: "Mobile App"
                    child: CalcView()
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("CalcView.aloft"), """
                component CalcView {
                    var score = 0
                    mount: Column(children: [
                        Header(text: "Native Functions"),
                        Button(id: "goBtn", text: "Compute", onClick: "compute")
                    ])
                    update compute() {
                        var bounded = Math.clamp(120, 0, 100)
                        var diag = Math.hypot(3, 4)
                        var circ = Math.PI * 2
                        mount("#panel", "DetailsView")
                        setSlot("toolbar", "Active")
                        clearSlot("footer")
                        show("#banner")
                        hide("#spinner")
                        toast("Computed", "success")
                        setTitle("Result " + toFixed(diag, 1))
                        this.score = Math.round(bounded + diag + circ)
                    }
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("WebProject.aloft"), """
                source ./WebRoutes.aloft
                ::project WebPortal {
                    target: web
                    name: "Acme Web Portal"
                    version: "1.0.0"
                    routes: webRoutes
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("DesktopProject.aloft"), """
                source ./WebRoutes.aloft
                ::project DesktopStudio {
                    target: desktop
                    name: "Acme Desktop Studio"
                    version: "1.0.0"
                    routes: webRoutes
                }
                """, StandardCharsets.UTF_8);

        Files.writeString(srcDir.resolve("MobileProject.aloft"), """
                source ./MobileRoutes.aloft
                ::project MobileApp {
                    target: mobile
                    name: "Acme Mobile"
                    version: "1.0.0"
                    routes: mobileRoutes
                }
                """, StandardCharsets.UTF_8);

        Path distOut = tmp.resolve("multi-dist");
        var report = io.extendedweb.aloft.server.compiler.codegen.AloftBuildOrchestrator.build(
                null, srcDir.toString(), List.of("web", "backend", "docker", "desktop", "android", "ios"), distOut.toString(), false);
        assertTrue(report.isSuccess(), "Multi-project build failed: " + report.getErrors());

        // Verify Docker rapid-deploy export wraps the Java server app and includes deploy.sh
        assertTrue(Files.exists(distOut.resolve("docker/Dockerfile")));
        assertTrue(Files.exists(distOut.resolve("docker/deploy.sh")));

        // Verify separate native projects were emitted with their own display names!
        String desktopLib = Files.readString(distOut.resolve("native-desktop/src/lib.rs"));
        assertTrue(desktopLib.contains("Acme Desktop Studio"), desktopLib);
        String androidLib = Files.readString(distOut.resolve("native-android/src/lib.rs"));
        assertTrue(androidLib.contains("Acme Mobile"), androidLib);
        String iosLib = Files.readString(distOut.resolve("native-ios/src/lib.rs"));
        assertTrue(iosLib.contains("Acme Mobile"), iosLib);

        // Verify Rust AST emitter compiled Math.*, mount, setSlot, clearSlot, show, hide, toast, setTitle, toFixed
        String calcRs = Files.readString(distOut.resolve("native-desktop/src/ui/calc_view.rs"));
        assertTrue(calcRs.contains("AloftRt::math_clamp("), calcRs);
        assertTrue(calcRs.contains("AloftRt::math_hypot("), calcRs);
        assertTrue(calcRs.contains("AloftRt::PI"), calcRs);
        assertTrue(calcRs.contains("ctx.mount("), calcRs);
        assertTrue(calcRs.contains("ctx.set_slot("), calcRs);
        assertTrue(calcRs.contains("ctx.clear_slot("), calcRs);
        assertTrue(calcRs.contains("ctx.show("), calcRs);
        assertTrue(calcRs.contains("ctx.hide("), calcRs);
        assertTrue(calcRs.contains("ctx.toast("), calcRs);
        assertTrue(calcRs.contains("ctx.set_title("), calcRs);
        assertTrue(calcRs.contains("AloftRt::to_fixed("), calcRs);

        // Verify target: docker is rejected cleanly as a ::project buildType
        Path badDockerSrc = tmp.resolve("bad-docker-src");
        Files.createDirectories(badDockerSrc);
        Files.writeString(badDockerSrc.resolve("BadProject.aloft"), """
                ::project BadDocker {
                    target: docker
                    name: "Nope"
                }
                """, StandardCharsets.UTF_8);
        AloftCompiler badCompiler = new AloftCompiler(badDockerSrc.toString(), false);
        assertTrue(badCompiler.hasErrors());
        assertTrue(badCompiler.getErrors().stream().anyMatch(e -> e.contains("Docker is a rapid deployment export")));
    }
}
