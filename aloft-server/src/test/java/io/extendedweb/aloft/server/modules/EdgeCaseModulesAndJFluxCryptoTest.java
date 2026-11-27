package io.extendedweb.aloft.server.modules;

import com.fortrow.jflux.crypto.Cryptography;
import com.fortrow.jflux.crypto.builtin.AES;
import com.fortrow.jflux.crypto.builtin.HKDF;
import com.fortrow.jflux.http.api.server.encryption.EncryptedApiCryptoSuite;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.server.base.http.debug.DebugServer;
import io.extendedweb.aloft.server.compiler.codegen.AloftBuildOrchestrator;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.modules.builtin.JFluxEncryptedApiModule;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PublicKey;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration tests for all 7 development &amp; production edge-case modules:
 * {@code @extendedweb/devtools}, {@code @extendedweb/offline}, {@code @extendedweb/lifecycle},
 * {@code @extendedweb/filesystem}, {@code @extendedweb/secure-storage}, {@code @extendedweb/oauth},
 * and {@code @extendedweb/encrypted-api} (standard JFlux 1.2.1 RSA-2048 &amp; Post-Quantum ML-KEM + HKDF + AES-256-GCM).
 */
class EdgeCaseModulesAndJFluxCryptoTest {

    @Test
    void allSevenEdgeCaseModulesAndJFluxEncryptedApiWorkEndToEnd(@TempDir Path tempDir) throws Exception {
        Path appDir = tempDir.resolve("edge-app");
        Files.createDirectories(appDir.resolve("src"));

        Files.writeString(appDir.resolve("settings.json"), """
                {
                  "project": {
                    "name": "EdgeSuite",
                    "package": "io.extendedweb.edgesuite",
                    "project-file": "src/Project.aloft",
                    "version": "1.0.0"
                  },
                  "build": {
                    "outDir": "dist",
                    "targets": {
                      "backend": { "enabled": true },
                      "desktop": { "enabled": true },
                      "android": { "enabled": true, "applicationId": "io.extendedweb.edgesuite" },
                      "ios": { "enabled": true, "bundleId": "io.extendedweb.edgesuite" }
                    }
                  }
                }
                """);

        Files.writeString(appDir.resolve("src/Project.aloft"), """
                theme EdgeTheme { primary: '#2563eb' }

                component EdgeHome {
                    storedSecret string = ''
                    savedFile string = ''

                    mount: Container(children: [
                        Header(text: 'Edge Suite')
                    ])

                    update testVault() {
                        SecureStorage.set({ key: 'refresh_token', value: 'jflux-secret-999' });
                        res = SecureStorage.get({ key: 'refresh_token' });
                        this.storedSecret = res.value;
                    }

                    update testFile() {
                        FileSystem.writeAppFile({ name: 'notes.txt', content: 'hello-aloft-fs' });
                        res = FileSystem.readAppFile({ name: 'notes.txt' });
                        this.savedFile = res.content;
                    }
                }

                ::page HomePage {
                    title: 'Edge Suite'
                    child: EdgeHome()
                }

                ::routes default {
                    HomePage: /
                }

                ::project EdgeSuite {
                    theme: EdgeTheme
                    routes: [ default ]
                }
                """);

        AppConfig cfg = new AppConfig(appDir.resolve("settings.json").toString());
        AloftCompiler compiler = new AloftCompiler(cfg, false);
        assertFalse(compiler.hasErrors(), () -> "Compiler errors: " + compiler.getErrors());

        DebugServer server = new DebugServer(compiler, 0, false, true);
        try {
            int port = server.engine().getHttpLocalPort();
            String baseUrl = "http://127.0.0.1:" + port;
            HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
            JSONParser jp = new JSONParser();

            // 1. Verify all 7 new capabilities appear in /__aloft/capabilities and /js/client.js
            HttpResponse<String> capsRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/capabilities")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, capsRes.statusCode());
            for (String cap : List.of("devtools", "offline", "lifecycle", "filesystem", "secure-storage", "oauth", "encrypted-api")) {
                assertTrue(capsRes.body().contains("\"" + cap + "\""), "Missing capability: " + cap);
            }
            HttpResponse<String> jsRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/js/client.js")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, jsRes.statusCode());
            assertTrue(jsRes.body().contains("Aloft.devtools"));
            assertTrue(jsRes.body().contains("window.Aloft.jflux"));
            assertTrue(jsRes.body().contains("aloft:offline:queue:"));

            // 2. @extendedweb/devtools mock harness
            HttpResponse<String> mockPost = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/devtools/mock"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"capability\":\"geolocation\",\"action\":\"getCurrentPosition\",\"result\":{\"lat\":37.77,\"lng\":-122.41}}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, mockPost.statusCode());
            HttpResponse<String> devGet = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/devtools")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertTrue(devGet.body().contains("37.77"));

            // 3. @extendedweb/filesystem upload & download + sandboxed app file from .aloft
            HttpResponse<String> upRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/attachments/upload?name=report.txt"))
                            .POST(HttpRequest.BodyPublishers.ofString("Aloft Attachment Body"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, upRes.statusCode());
            JSONObject upJson = (JSONObject) jp.parse(upRes.body());
            String fileUrl = String.valueOf(upJson.get("url"));
            HttpResponse<String> dlRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + fileUrl)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, dlRes.statusCode());
            assertEquals("Aloft Attachment Body", dlRes.body());

            // 4. @extendedweb/secure-storage & @extendedweb/filesystem invoked directly from .aloft update
            HttpResponse<String> vaultRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/update/EdgeHome/testVault"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, vaultRes.statusCode());
            assertTrue(vaultRes.body().contains("jflux-secret-999"), "Expected decrypted secret, got: " + vaultRes.body());

            HttpResponse<String> fsRes = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/update/EdgeHome/testFile"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"args\":[]}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, fsRes.statusCode());
            assertTrue(fsRes.body().contains("hello-aloft-fs"));

            // 5. @extendedweb/oauth PKCE S256 start & constant-time state verification
            HttpResponse<String> oauthStart = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/oauth/start"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"provider\":\"github\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, oauthStart.statusCode());
            JSONObject oauthJson = (JSONObject) jp.parse(oauthStart.body());
            String oauthState = String.valueOf(oauthJson.get("state"));
            assertTrue(String.valueOf(oauthJson.get("authorizationUrl")).contains("code_challenge_method=S256"));

            // Bad state must be rejected with 400
            HttpResponse<String> badCb = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/oauth/callback?state=tampered&code=123")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(400, badCb.statusCode());

            // Valid state succeeds and consumes the PKCE entry
            HttpResponse<String> goodCb = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/oauth/callback?state=" + URLEncoder.encode(oauthState, StandardCharsets.UTF_8) + "&code=auth-code-42")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, goodCb.statusCode());
            assertTrue(goodCb.body().contains("\"pkceVerified\":true"));
            assertTrue(goodCb.body().contains("auth-code-42"));

            // 6. @extendedweb/encrypted-api: Standard JFlux 1.2.1 RSA-2048 & Post-Quantum ML-KEM-768 handshake + encrypted /state!
            verifyJFluxEncryptedStateRoundTrip(http, baseUrl, jp, EncryptedApiCryptoSuite.RSA_2048);
            verifyJFluxEncryptedStateRoundTrip(http, baseUrl, jp, EncryptedApiCryptoSuite.ML_KEM_768);

            // Plain unencrypted /state still works when X-JFlux-Encrypted is omitted
            HttpResponse<String> plainState = http.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/state"))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString("{\"route\":\"/\"}"))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, plainState.statusCode());
            assertTrue(plainState.body().contains("\"page\":\"HomePage\""));
        } finally {
            server.stop();
        }

        // 7. Verify Rust + Android + iOS multi-target artifacts include all new bridges, permissions, & frameworks
        Path distDir = appDir.resolve("dist");
        AloftBuildOrchestrator.BuildReport report = AloftBuildOrchestrator.build(
                appDir.resolve("settings.json").toString(), null, List.of("desktop", "android", "ios"), distDir.toString(), false);
        assertTrue(report.isSuccess(), () -> "Build errors: " + report.getErrors());

        Path nativeDir = distDir.resolve("native");
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/devtools.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/offline.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/lifecycle.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/filesystem.rs")));
        assertTrue(Files.isRegularFile(nativeDir.resolve("src/capabilities/secure_storage.rs")));

        Path androidCaps = nativeDir.resolve("mobile/android/app/src/main/java/io/extendedweb/edgesuite/capabilities");
        assertTrue(Files.isRegularFile(androidCaps.resolve("OfflineBridge.java")));
        assertTrue(Files.isRegularFile(androidCaps.resolve("LifecycleBridge.java")));
        assertTrue(Files.isRegularFile(androidCaps.resolve("FileSystemBridge.java")));
        assertTrue(Files.isRegularFile(androidCaps.resolve("SecureStorageBridge.java")));
        assertTrue(Files.isRegularFile(androidCaps.resolve("OAuthBridge.java")));
        String androidManifest = Files.readString(nativeDir.resolve("mobile/android/app/src/main/AndroidManifest.xml"));
        assertTrue(androidManifest.contains("android.permission.ACCESS_NETWORK_STATE"));
        assertTrue(androidManifest.contains("android.permission.VIBRATE"));
        String gradle = Files.readString(nativeDir.resolve("mobile/android/app/build.gradle"));
        assertTrue(gradle.contains("androidx.browser:browser:1.8.0"));

        Path iosCaps = nativeDir.resolve("mobile/ios/Sources/Capabilities");
        assertTrue(Files.isRegularFile(iosCaps.resolve("OfflineBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("LifecycleBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("FileSystemBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("SecureStorageBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("OAuthBridge.swift")));
        assertTrue(Files.isRegularFile(iosCaps.resolve("JFluxEncryptedApiBridge.swift")));
        String projYml = Files.readString(nativeDir.resolve("mobile/ios/project.yml"));
        assertTrue(projYml.contains("Security.framework"));
        assertTrue(projYml.contains("Network.framework"));
        assertTrue(projYml.contains("AuthenticationServices.framework"));
        assertTrue(projYml.contains("CryptoKit.framework"));
    }

    private static void verifyJFluxEncryptedStateRoundTrip(HttpClient http, String baseUrl, JSONParser jp,
                                                           EncryptedApiCryptoSuite suite) throws Exception {
        // 1. Fetch server's JFlux public key for the requested suite
        HttpResponse<String> keyRes = http.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/jflux/keys?suite=" + suite.id())).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, keyRes.statusCode());
        JSONObject keyJson = (JSONObject) jp.parse(keyRes.body());
        assertEquals(suite.id(), keyJson.get("suite"));
        byte[] serverPubBytes = Base64.getDecoder().decode(String.valueOf(keyJson.get("publicKey")));
        PublicKey serverPub = suite.publicKey(serverPubBytes);

        // 2. Seal a 32-byte client secret using JFlux EncryptedApiCryptoSuite.seal(...) & handshake
        byte[] rawSecret = Cryptography.defaults().randomBytes(32);
        String sealedSecret = EncryptedApiCryptoSuite.seal(rawSecret, serverPub);
        HttpResponse<String> hsRes = http.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/__aloft/jflux/handshake"))
                        .header("Content-Type", "application/json")
                        .header(EncryptedApiCryptoSuite.SUITE_HEADER, suite.id())
                        .POST(HttpRequest.BodyPublishers.ofString("{\"suite\":\"" + suite.id() + "\",\"sealedSessionSecret\":\"" + sealedSecret + "\"}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, hsRes.statusCode());
        JSONObject hsJson = (JSONObject) jp.parse(hsRes.body());
        String keyId = String.valueOf(hsJson.get("keyId"));
        assertNotNull(keyId);

        // 3. Derive AES-256-GCM key with JFlux HKDF and encrypt a /state request payload
        byte[] aesKey = HKDF.deriveKey(rawSecret, keyId.getBytes(StandardCharsets.UTF_8),
                "jflux-encrypted-api-v1".getBytes(StandardCharsets.UTF_8), 32);
        var keyEntry = new JFluxEncryptedApiModule.JFluxEncryptedTransport.SessionKeyEntry(keyId, suite, aesKey, null);
        String encReqBody = JFluxEncryptedApiModule.JFluxEncryptedTransport.encryptJsonEnvelope(
                "{\"route\":\"/\"}".getBytes(StandardCharsets.UTF_8), keyEntry);
        assertFalse(encReqBody.contains("HomePage"));

        HttpResponse<String> encStateRes = http.send(
                HttpRequest.newBuilder(URI.create(baseUrl + "/state"))
                        .header("Content-Type", "application/json")
                        .header(JFluxEncryptedApiModule.ENCRYPTED_HEADER, "true")
                        .header(JFluxEncryptedApiModule.KEY_ID_HEADER, keyId)
                        .POST(HttpRequest.BodyPublishers.ofString(encReqBody))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, encStateRes.statusCode());
        // Response on the wire must be encrypted JFlux ciphertext, NOT plaintext!
        assertTrue(encStateRes.body().contains("\"jflux\":true"));
        assertFalse(encStateRes.body().contains("HomePage"), "Encrypted response leaked plaintext!");

        // 4. Decrypt response with JFlux AES.gcm + AAD and verify full /state payload
        byte[] decrypted = JFluxEncryptedApiModule.JFluxEncryptedTransport.decryptJsonEnvelope(
                encStateRes.body().getBytes(StandardCharsets.UTF_8), keyEntry);
        String plainJson = new String(decrypted, StandardCharsets.UTF_8);
        assertTrue(plainJson.contains("\"ok\":true"), "Decrypted payload: " + plainJson);
        assertTrue(plainJson.contains("\"page\":\"HomePage\""), "Decrypted payload: " + plainJson);
    }
}
