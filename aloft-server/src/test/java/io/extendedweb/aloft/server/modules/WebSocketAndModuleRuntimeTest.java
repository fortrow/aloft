package io.extendedweb.aloft.server.modules;

import io.extendedweb.aloft.lib._AloftModel;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.model.AloftModelObject;
import io.extendedweb.aloft.lib.modules.*;
import io.extendedweb.aloft.server.base.http.debug.DebugServer;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration tests for:
 * <ol>
 *   <li>First-party {@code @extendedweb/websockets} module: real RFC 6455 WebSocket connections across
 *       multiple browser tabs syncing per-session static variables ({@code User::name}), client state
 *       ({@code stateSync}), and {@code logout()} ({@code clearSession}), with strict user isolation.</li>
 *   <li>Module runtime wiring: pure-{@code .aloft} community module compilation, {@code @AloftExport}
 *       Java class invocation from {@code .aloft}, custom {@link AloftModuleMiddleware}, and dynamic
 *       {@link AloftClientAsset} injection into {@code /js/client.js}.</li>
 *   <li>Package manager CLI workflow: {@code module new}, {@code add}, {@code install}, {@code aloft-lock.json}
 *       integrity hashing, and {@code remove}.</li>
 * </ol>
 */
class WebSocketAndModuleRuntimeTest {

    private static final class RecordingWsListener implements WebSocket.Listener {
        final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final StringBuilder partial = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                messages.offer(partial.toString());
                partial.setLength(0);
            }
            ws.request(1);
            return null;
        }

        String awaitMessageContaining(String needle, long timeoutMs) throws InterruptedException {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                long remain = Math.max(10L, deadline - System.currentTimeMillis());
                String msg = messages.poll(remain, TimeUnit.MILLISECONDS);
                if (msg != null && msg.contains(needle)) return msg;
            }
            return null;
        }
    }

    @Test
    void crossTabWebSocketStaticAndStateSyncWithUserIsolation(@TempDir Path tempDir) throws Exception {
        Path appDir = tempDir.resolve("ws-app");
        Files.createDirectories(appDir.resolve("src"));

        // 1. Scaffold a pure-.aloft community module and install it via AloftPackageManager!
        Path communityMod = tempDir.resolve("banner-mod");
        AloftPackageManager.scaffoldModule("@community/banner", "aloft", communityMod);

        Files.writeString(appDir.resolve("settings.json"), """
                {
                  "project": {
                    "name": "WsDemo",
                    "package": "io.extendedweb.wsdemo",
                    "project-file": "src/Project.aloft",
                    "version": "1.0.0"
                  },
                  "databases": [
                    { "connection": { "name": "default", "type": "sqlite", "path": "wsdemo.sqlite" } }
                  ]
                }
                """);

        AloftPackageManager.InstallReport addRep = AloftPackageManager.addModule(appDir, communityMod.toString(), null);
        assertTrue(addRep.installed().contains("@community/banner"));
        assertTrue(Files.isRegularFile(appDir.resolve("aloft-lock.json")));
        assertTrue(Files.readString(appDir.resolve("aloft-lock.json")).contains("sha256-"));

        Files.writeString(appDir.resolve("src/Project.aloft"), """
                theme WsTheme { primary: '#2563eb' }

                model User {
                    id int
                    ::name string
                    required email string
                    role string
                }

                component DashboardView {
                    wsCount int = 0

                    mount: Container(children: [
                        Text(text: 'Hello ${User::name}'),
                        BannerWidget()
                    ])

                    update signInAs(email) {
                        u = User.all();
                        login(u);
                    }

                    update renameCurrent(id, newName) {
                        User.update(id, { name: newName });
                    }

                    update signOut() {
                        logout();
                    }

                    update activeWsCount() {
                        this.wsCount = WebSockets.connectionCount();
                    }
                }

                ::page HomePage {
                    title: 'WS Home'
                    child: DashboardView()
                }

                ::page SecretPage through customGuard {
                    title: 'Secret'
                    child: Container(child: Text(text: 'Top Secret'))
                }

                ::routes default {
                    HomePage: /
                    SecretPage: /secret
                }

                ::project WsDemo {
                    theme: WsTheme
                    routes: [ default ]
                }
                """);

        AppConfig cfg = new AppConfig(appDir.resolve("settings.json").toString());
        AloftCompiler compiler = new AloftCompiler(cfg, false);
        assertFalse(compiler.hasErrors(), () -> "Compiler errors: " + compiler.getErrors());
        // Verify community module's .aloft component compiled alongside src/Project.aloft!
        assertNotNull(compiler.getRegister().getComponentObject("BannerWidget"));

        // Register a custom Java module with middleware ("customGuard") into the registry before server boot
        compiler.getModuleRegistry().register(new AloftModule() {
            @Override
            public AloftModuleMetadata getMetadata() {
                return AloftModuleMetadata.builder("test-guard", "1.0.0").build();
            }

            @Override
            public List<AloftModuleMiddleware> getMiddleware() {
                return List.of(new AloftModuleMiddleware() {
                    @Override public String getName() { return "customGuard"; }
                    @Override
                    public Outcome handle(RequestContext request) {
                        return "allow-me".equals(request.getHeader("X-Guard"))
                                ? Outcome.allowWithHeaders(Map.of("X-Guard-Verified", "yes"))
                                : Outcome.deny(403, "Blocked by customGuard");
                    }
                });
            }
        }, AloftModuleMetadata.builder("test-guard", "1.0.0").build(),
                new AloftModuleContext(cfg, appDir, Map.of(), compiler.getModuleRegistry().getSharedServices(), null),
                List.of());

        DebugServer server = new DebugServer(compiler, 0, false, true);
        try {
            int port = server.engine().getHttpLocalPort();
            String baseUrl = "http://127.0.0.1:" + port;
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

            // 1. Verify /js/client.js automatically includes the @extendedweb/websockets cross-tab sync client!
            HttpResponse<String> clientJs = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/js/client.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, clientJs.statusCode());
            assertTrue(clientJs.body().contains("window.Aloft.ws"), "client.js should embed WS cross-tab adapter");

            // 2. Verify custom AloftModuleMiddleware (through customGuard)
            HttpResponse<String> blocked = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/secret")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(403, blocked.statusCode());

            HttpResponse<String> allowed = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/secret")).header("X-Guard", "allow-me").GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, allowed.statusCode());
            assertEquals("yes", allowed.headers().firstValue("X-Guard-Verified").orElse(null));

            // 3. Seed User A and User B and authenticate two independent sessions
            _AloftModel userModel = server.getCallableRuntime().getModel("User");
            AloftModelObject alice = userModel.create(Map.of("name", "Alice", "email", "alice@extendedweb.io", "role", "member"));
            AloftModelObject bob = userModel.create(Map.of("name", "Bob", "email", "bob@extendedweb.io", "role", "member"));

            String aliceCookie = createSessionCookie(http, baseUrl);
            String bobCookie = createSessionCookie(http, baseUrl);
            String aliceSid = extractCookieValue(aliceCookie, "aloft_session");
            String bobSid = extractCookieValue(bobCookie, "aloft_session");
            server.getSessionManager().login(server.getSessionManager().getById(aliceSid), alice);
            server.getSessionManager().login(server.getSessionManager().getById(bobSid), bob);

            // 4. Open Tab 1 & Tab 2 for Alice, and Tab 3 for Bob over real RFC 6455 WebSocket!
            RecordingWsListener aliceTab1Listener = new RecordingWsListener();
            RecordingWsListener aliceTab2Listener = new RecordingWsListener();
            RecordingWsListener bobTabListener = new RecordingWsListener();

            WebSocket aliceTab1 = http.newWebSocketBuilder()
                    .header("Cookie", aliceCookie)
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), aliceTab1Listener)
                    .get(5, TimeUnit.SECONDS);
            WebSocket aliceTab2 = http.newWebSocketBuilder()
                    .header("Cookie", aliceCookie)
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), aliceTab2Listener)
                    .get(5, TimeUnit.SECONDS);
            WebSocket bobTab = http.newWebSocketBuilder()
                    .header("Cookie", bobCookie)
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), bobTabListener)
                    .get(5, TimeUnit.SECONDS);

            assertNotNull(aliceTab1Listener.awaitMessageContaining("\"type\":\"connected\"", 3000));
            assertNotNull(aliceTab2Listener.awaitMessageContaining("\"type\":\"connected\"", 3000));
            assertNotNull(bobTabListener.awaitMessageContaining("\"type\":\"connected\"", 3000));

            // 5. Verify .aloft code can invoke WebSockets.connectionCount() via @AloftExport!
            HttpResponse<String> wsCountRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/update/DashboardView/activeWsCount"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", aliceCookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, wsCountRes.statusCode());
            assertTrue(wsCountRes.body().contains("\"wsCount\":3"), "Expected wsCount=3 in state, got: " + wsCountRes.body());

            // 6. Cross-tab static var push: Alice updates User::name via HTTP update -> Tab 1 & Tab 2 BOTH get pushed, Bob gets NOTHING!
            HttpResponse<String> renameRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/update/DashboardView/renameCurrent"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", aliceCookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[" + alice.getKey() + ",\"Alice Vance\"]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, renameRes.statusCode());

            String push1 = aliceTab1Listener.awaitMessageContaining("Alice Vance", 3000);
            String push2 = aliceTab2Listener.awaitMessageContaining("Alice Vance", 3000);
            assertNotNull(push1, "Alice Tab 1 should receive staticUpdate WS push");
            assertNotNull(push2, "Alice Tab 2 should receive staticUpdate WS push");
            assertTrue(push2.contains("\"type\":\"staticUpdate\""));
            assertTrue(push2.contains("\"User.name\""));
            assertNull(bobTabListener.awaitMessageContaining("Alice Vance", 350),
                    "Bob's tab must NOT receive Alice's staticUpdate");

            // 7. Cross-tab client stateSync: Alice Tab 1 sends stateSync -> Alice Tab 2 receives it, Bob does not!
            aliceTab1.sendText("{\"type\":\"stateSync\",\"state\":{\"cartCount\":7}}", true).get(3, TimeUnit.SECONDS);
            String statePush2 = aliceTab2Listener.awaitMessageContaining("\"cartCount\":7", 3000);
            assertNotNull(statePush2, "Alice Tab 2 should receive cross-tab stateSync");
            assertNull(bobTabListener.awaitMessageContaining("cartCount", 300),
                    "Bob's tab must NOT receive Alice's stateSync");

            // 8. Logout pushes clearSession across Alice's other open tabs!
            HttpResponse<String> logoutRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/update/DashboardView/signOut"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", aliceCookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, logoutRes.statusCode());
            String clearPush = aliceTab2Listener.awaitMessageContaining("\"type\":\"clearSession\"", 3000);
            assertNotNull(clearPush, "Alice Tab 2 should receive clearSession on logout");

            aliceTab1.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            aliceTab2.sendClose(WebSocket.NORMAL_CLOSURE, "done");
            bobTab.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        } finally {
            server.stop();
        }
    }

    @Test
    void packageManagerScaffoldInstallAndRemoveWorkflow(@TempDir Path tempDir) throws Exception {
        // Scaffold hybrid module (Java + SPI + .aloft + aloft-module.json)
        Path modDir = tempDir.resolve("my-camera-mod");
        AloftPackageManager.scaffoldModule("@extendedweb/camera", "hybrid", modDir);
        assertTrue(Files.isRegularFile(modDir.resolve("aloft-module.json")));
        assertTrue(Files.isRegularFile(modDir.resolve("pom.xml")));
        assertTrue(Files.isRegularFile(modDir.resolve("aloft/CameraWidget.aloft")));
        assertTrue(Files.isRegularFile(modDir.resolve("src/main/java/io/extendedweb/aloft/modules/camera/CameraModule.java")));
        assertTrue(Files.isRegularFile(modDir.resolve("src/main/resources/META-INF/services/io.extendedweb.aloft.lib.modules.AloftModule")));

        // Add local module + built-in websockets + deferred remote module into a project
        Path projectDir = tempDir.resolve("sample-app");
        Files.createDirectories(projectDir);
        Files.writeString(projectDir.resolve("settings.json"), "{\"project\":{\"name\":\"Sample\"}}\n", StandardCharsets.UTF_8);

        AloftPackageManager.addModule(projectDir, modDir.toString(), null);
        AloftPackageManager.addModule(projectDir, "@extendedweb/websockets", null);
        AloftPackageManager.InstallReport rep = AloftPackageManager.addModule(projectDir, "@community/payments@^1.0.0", null);

        assertTrue(rep.installed().contains("@extendedweb/camera"));
        assertTrue(rep.builtins().contains("@extendedweb/websockets"));
        assertTrue(rep.deferredRemote().contains("@community/payments"));

        String lock = Files.readString(rep.lockFilePath());
        assertTrue(lock.contains("@extendedweb/camera"));
        assertTrue(lock.contains("deferred-remote-registry"));
        assertTrue(Files.isRegularFile(projectDir.resolve("aloft_modules/@extendedweb/camera/aloft/CameraWidget.aloft")));

        // Remove local module and confirm cleanup
        AloftPackageManager.removeModule(projectDir, "@extendedweb/camera");
        assertFalse(Files.exists(projectDir.resolve("aloft_modules/@extendedweb/camera")));
        assertFalse(Files.readString(projectDir.resolve("aloft-lock.json")).contains("@extendedweb/camera"));
    }

    private static String createSessionCookie(HttpClient http, String baseUrl) throws Exception {
        HttpResponse<String> res = http.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/state"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        String setCookie = res.headers().firstValue("Set-Cookie").orElseThrow();
        return setCookie.split(";", 2)[0];
    }

    private static String extractCookieValue(String cookiePair, String name) {
        for (String part : cookiePair.split(";")) {
            String t = part.trim();
            if (t.startsWith(name + "=")) return t.substring(name.length() + 1);
        }
        return null;
    }
}
