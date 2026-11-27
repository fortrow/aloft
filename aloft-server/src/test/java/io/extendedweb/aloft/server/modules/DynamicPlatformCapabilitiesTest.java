package io.extendedweb.aloft.server.modules;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.server.base.http.debug.DebugServer;
import io.extendedweb.aloft.server.compiler.codegen.AloftBuildOrchestrator;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end verification of the extended dynamic cross-platform capability SDK and built-in modules
 * ({@code @extendedweb/camera}, {@code @extendedweb/bluetooth}, {@code @extendedweb/applinks},
 * {@code @extendedweb/geolocation}, {@code @extendedweb/biometrics}, {@code @extendedweb/notifications})
 * across Browser/Web, Server/WebSocket RPC, Rust Desktop, Android, and iOS targets.
 */
class DynamicPlatformCapabilitiesTest {

    @Test
    void builtInModulesWorkAcrossWebWsRpcRustAndroidAndIos(@TempDir Path tempDir) throws Exception {
        Path appDir = tempDir.resolve("cap-app");
        Files.createDirectories(appDir.resolve("src"));

        Files.writeString(appDir.resolve("settings.json"), """
                {
                  "project": {
                    "name": "CapDemo",
                    "package": "io.extendedweb.capdemo",
                    "project-file": "src/Project.aloft",
                    "version": "1.2.0"
                  },
                  "modules": {
                    "@extendedweb/applinks": {
                      "config": {
                        "domains": ["app.extendedweb.io"],
                        "scheme": "aloftdemo",
                        "paths": ["/invite/*", "/open/*"],
                        "appleTeamId": "EXTWEB1234",
                        "iosBundleId": "io.extendedweb.capdemo",
                        "androidPackage": "io.extendedweb.capdemo",
                        "androidSha256Fingerprints": ["AA:BB:CC:DD"]
                      }
                    }
                  },
                  "build": {
                    "outDir": "dist",
                    "targets": {
                      "backend": { "enabled": true },
                      "desktop": { "enabled": true },
                      "android": { "enabled": true, "applicationId": "io.extendedweb.capdemo" },
                      "ios": { "enabled": true, "bundleId": "io.extendedweb.capdemo" }
                    }
                  }
                }
                """);

        Files.writeString(appDir.resolve("src/Project.aloft"), """
                theme CapTheme { primary: '#2563eb' }

                component CapHome {
                    builtLink string = ''
                    photoWidth int = 0

                    mount: Container(children: [
                        Header(text: 'Dynamic Capabilities Demo'),
                        Text(text: 'Invite: ${this.builtLink}')
                    ])

                    update makeInviteLink(code) {
                        this.builtLink = AppLinks.buildLink({ path: '/invite/' + code });
                    }

                    update snapRemotePhoto() {
                        res = Camera.capture({ quality: 0.85 });
                        this.photoWidth = res.width;
                    }
                }

                ::page HomePage {
                    title: 'Capabilities Demo'
                    child: CapHome()
                }

                ::routes default {
                    HomePage: /
                }

                ::project CapDemo {
                    theme: CapTheme
                    routes: [ default ]
                }
                """);

        // 1. Live DebugServer: /.well-known App Links, /__aloft/capabilities, /js/client.js, & live WS server->client Camera RPC!
        AppConfig cfg = new AppConfig(appDir.resolve("settings.json").toString());
        AloftCompiler compiler = new AloftCompiler(cfg, false);
        assertFalse(compiler.hasErrors(), () -> "Compiler errors: " + compiler.getErrors());

        DebugServer server = new DebugServer(compiler, 0, false, true);
        try {
            int port = server.engine().getHttpLocalPort();
            String baseUrl = "http://127.0.0.1:" + port;
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

            // 1a. Verify iOS & Android App Links .well-known routes are auto-served
            HttpResponse<String> aasa = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/.well-known/apple-app-site-association")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, aasa.statusCode());
            assertTrue(aasa.body().contains("EXTWEB1234.io.extendedweb.capdemo"));
            assertTrue(aasa.body().contains("/invite/*"));

            HttpResponse<String> assetLinks = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/.well-known/assetlinks.json")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, assetLinks.statusCode());
            assertTrue(assetLinks.body().contains("io.extendedweb.capdemo"));
            assertTrue(assetLinks.body().contains("AA:BB:CC:DD"));

            // 1b. Verify /__aloft/capabilities introspection endpoint
            HttpResponse<String> capsRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/capabilities")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, capsRes.statusCode());
            for (String expectedCap : List.of("camera", "bluetooth", "applinks", "geolocation", "biometrics", "notifications", "clipboard", "share")) {
                assertTrue(capsRes.body().contains("\"" + expectedCap + "\""), "Missing capability: " + expectedCap);
            }

            // 1c. Verify /js/client.js embeds the dynamic capability bus + browser API implementations
            HttpResponse<String> clientJs = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/js/client.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, clientJs.statusCode());
            assertTrue(clientJs.body().contains("window.Aloft.capabilities.register('camera'"));
            assertTrue(clientJs.body().contains("navigator.mediaDevices.getUserMedia"));
            assertTrue(clientJs.body().contains("navigator.bluetooth.requestDevice"));
            assertTrue(clientJs.body().contains("aloftdemo"));

            // 1d. Invoke AppLinks.buildLink from .aloft update (executes locally on JVM with settings.json config!)
            HttpResponse<String> stateInit = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/state"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            String cookie = stateInit.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];

            HttpResponse<String> inviteRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/update/CapHome/makeInviteLink"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", cookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[\"vip99\"]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, inviteRes.statusCode());
            assertTrue(inviteRes.body().contains("https://app.extendedweb.io/invite/vip99"),
                    "Expected AppLinks.buildLink output, got: " + inviteRes.body());

            // 1e. LIVE bidirectional server -> browser/client WebSocket capability RPC:
            // Client opens WS; server-side .aloft calls Camera.capture({ quality: 0.85 });
            // Client receives capabilityRequest over WS, simulates camera capture, replies capabilityResponse -> .aloft gets res.width == 1920!
            CountDownLatch connected = new CountDownLatch(1);
            WebSocket wsClient = http.newWebSocketBuilder()
                    .header("Cookie", cookie)
                    .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), new WebSocket.Listener() {
                        final StringBuilder buf = new StringBuilder();
                        @Override
                        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                            buf.append(data);
                            if (last) {
                                String text = buf.toString();
                                buf.setLength(0);
                                try {
                                    JSONObject msg = (JSONObject) new JSONParser().parse(text);
                                    String type = String.valueOf(msg.get("type"));
                                    if ("connected".equals(type)) {
                                        connected.countDown();
                                    } else if ("capabilityRequest".equals(type) && "camera".equals(msg.get("capability"))) {
                                        String reqId = String.valueOf(msg.get("requestId"));
                                        ws.sendText("{\"type\":\"capabilityResponse\",\"requestId\":\"" + reqId
                                                + "\",\"ok\":true,\"result\":{\"width\":1920,\"height\":1080}}", true);
                                    }
                                } catch (Exception ignored) { }
                            }
                            ws.request(1);
                            return null;
                        }
                    }).get(5, TimeUnit.SECONDS);

            assertTrue(connected.await(3, TimeUnit.SECONDS), "WS client should connect");

            HttpResponse<String> snapRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/update/CapHome/snapRemotePhoto"))
                            .header("Content-Type", "application/json")
                            .header("Cookie", cookie)
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, snapRes.statusCode());
            assertTrue(snapRes.body().contains("\"photoWidth\":1920"),
                    "Expected remote Camera.capture() result over WS, got: " + snapRes.body());

            wsClient.sendClose(WebSocket.NORMAL_CLOSURE, "done");
        } finally {
            server.stop();
        }

        // 2. Multi-Target Codegen Verification: Rust Desktop + Android + iOS
        Path distDir = appDir.resolve("dist");
        AloftBuildOrchestrator.BuildReport report = AloftBuildOrchestrator.build(
                appDir.resolve("settings.json").toString(),
                null,
                List.of("desktop", "android", "ios"),
                distDir.toString(),
                false
        );
        assertTrue(report.isSuccess(), () -> "Build errors: " + report.getErrors());

        Path nativeDir = distDir.resolve("native");
        // Rust capabilities
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/mod.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/camera.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/bluetooth.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/applinks.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/geolocation.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/biometrics.rs")));
        assertTrue(Files.readString(nativeDir.resolve("src/lib.rs")).contains("crate::capabilities::register_all"));
        assertTrue(Files.readString(nativeDir.resolve("src/main.rs")).contains("--open-url"));

        // Android manifest, App Links intent filters, permissions & Java JNI bridges
        Path androidRoot = nativeDir.resolve("mobile/android/app/src/main");
        String manifest = Files.readString(androidRoot.resolve("AndroidManifest.xml"));
        assertTrue(manifest.contains("android.permission.CAMERA"));
        assertTrue(manifest.contains("android.permission.BLUETOOTH_SCAN"));
        assertTrue(manifest.contains("android.permission.BLUETOOTH_CONNECT"));
        assertTrue(manifest.contains("android.permission.ACCESS_FINE_LOCATION"));
        assertTrue(manifest.contains("android.permission.USE_BIOMETRIC"));
        assertTrue(manifest.contains("android.permission.POST_NOTIFICATIONS"));
        assertTrue(manifest.contains("android:autoVerify=\"true\""));
        assertTrue(manifest.contains("android:host=\"app.extendedweb.io\""));
        assertTrue(manifest.contains("android:scheme=\"aloftdemo\""));
        Path androidCaps = androidRoot.resolve("java/io/extendedweb/capdemo/capabilities");
        assertTrue(Files.isRegularFile(androidCaps.resolve("CameraBridge.java")));
        assertTrue(Files.isRegularFile(androidCaps.resolve("BluetoothBridge.java")));
        assertTrue(Files.isRegularFile(androidCaps.resolve("AppLinksBridge.java")));
        assertTrue(Files.isRegularFile(androidCaps.resolve("GeolocationBridge.java")));
        assertTrue(Files.isRegularFile(androidCaps.resolve("BiometricsBridge.java")));

        // iOS Info.plist, Universal Links Entitlements.plist, project.yml frameworks & Swift bridges
        Path iosRoot = nativeDir.resolve("mobile/ios");
        String infoPlist = Files.readString(iosRoot.resolve("Info.plist"));
        assertTrue(infoPlist.contains("NSCameraUsageDescription"));
        assertTrue(infoPlist.contains("NSBluetoothAlwaysUsageDescription"));
        assertTrue(infoPlist.contains("NSLocationWhenInUseUsageDescription"));
        assertTrue(infoPlist.contains("NSFaceIDUsageDescription"));
        assertTrue(infoPlist.contains("<string>aloftdemo</string>"));
        String entitlements = Files.readString(iosRoot.resolve("Entitlements.plist"));
        assertTrue(entitlements.contains("com.apple.developer.associated-domains"));
        assertTrue(entitlements.contains("applinks:app.extendedweb.io"));
        String projYml = Files.readString(iosRoot.resolve("project.yml"));
        assertTrue(projYml.contains("AVFoundation.framework"));
        assertTrue(projYml.contains("CoreBluetooth.framework"));
        assertTrue(projYml.contains("LocalAuthentication.framework"));
        assertTrue(projYml.contains("CODE_SIGN_ENTITLEMENTS: Entitlements.plist"));
        Path iosCaps = iosRoot.resolve("Sources/Capabilities");
        assertTrue(Files.isRegularFile(iosCaps.resolve("CameraBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("BluetoothBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("AppLinksBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("GeolocationBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("BiometricsBridge.swift")));
    }
}
