package io.extendedweb.aloft.server.compiler;

import io.extendedweb.aloft.lib.application.config.BuildConfig;
import io.extendedweb.aloft.server.base.http.engine.AloftHttpServer;
import io.extendedweb.aloft.server.compiler.codegen.AloftBuildOrchestrator;
import io.extendedweb.aloft.server.run.cli.commands.base.Keywords;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class MultiTargetCompilationTest {

    @Test
    void settingsJsonAndProjectMappingCompileBackendDockerAndHardenedRustNativeTargets(@TempDir Path tempDir) throws Exception {
        assertTrue(Keywords.exists("build"));
        assertTrue(Keywords.flagExists("build", "--config"));
        assertTrue(Keywords.flagExists("build", "--src"));
        assertTrue(Keywords.flagExists("build", "--targets"));
        assertTrue(Keywords.flagExists("build", "--out"));
        assertTrue(Keywords.flagExists("build", "--package"));

        Path srcDir = Path.of("fake-project/src").toAbsolutePath();
        assertTrue(Files.isDirectory(srcDir), "fake-project/src should exist");

        Path settingsFile = tempDir.resolve("settings.json");
        Path outDir = tempDir.resolve("dist");
        Files.writeString(settingsFile, """
                {
                  "project": {
                    "name": "AloftMultiTargetDemo",
                    "package": "com.example.multitarget",
                    "project-file": "%s",
                    "version": "2.0.0"
                  },
                  "databases": [
                    {
                      "connection": {
                        "name": "default",
                        "type": "sqlite",
                        "path": "%s"
                      }
                    }
                  ],
                  "build": {
                    "outDir": "%s",
                    "styleFramework": "aloft-ui",
                    "selectableText": true,
                    "targets": {
                      "backend": { "enabled": true, "mode": "mobile-web", "httpPort": 8080, "https": true, "httpsPort": 8443, "exportable": true },
                      "web": { "enabled": true, "mobileWeb": true, "pwa": true, "themeColor": "#2563eb" },
                      "docker": { "enabled": true, "compose": true },
                      "desktop": {
                        "enabled": true,
                        "platforms": ["windows", "linux", "macos"],
                        "windowsFormat": "exe",
                        "linuxFormats": ["appimage", "deb", "rpm"],
                        "backendMode": "embedded",
                        "exportBackend": true
                      },
                      "android": { "enabled": true, "applicationId": "com.example.multitarget", "minSdk": 26, "targetSdk": 35 },
                      "ios": { "enabled": true, "bundleId": "com.example.multitarget", "deploymentTarget": "16.0", "macosDeploymentTarget": "13.0" }
                    }
                  }
                }
                """.formatted(
                srcDir.resolve("MyProject.aloft").toString().replace("\\", "\\\\"),
                tempDir.resolve("demo.sqlite").toString().replace("\\", "\\\\"),
                outDir.toString().replace("\\", "\\\\")
        ));

        // Build all targets (use fast Rust compilation during unit test; CLI --package builds full LTO release!)
        AloftBuildOrchestrator.BuildReport report = AloftBuildOrchestrator.build(
                settingsFile.toString(), null, List.of(), outDir.toString(), false
        );
        assertTrue(report.isSuccess(), () -> "Expected multi-target build success, got errors: " + report.getErrors());
        assertTrue(Files.exists(outDir.resolve("build-manifest.json")));
        assertTrue(Files.exists(outDir.resolve("backend/src/main/java/com/example/multitarget/queries/findUserByEmailQuery.java")));
        assertTrue(Files.exists(outDir.resolve("backend/src/main/java/com/example/multitarget/queries/countUsersQuery.java")));

        // 1. Verify Docker artifacts
        Path dockerDir = outDir.resolve("docker");
        assertTrue(Files.exists(dockerDir.resolve("Dockerfile")));
        assertTrue(Files.exists(dockerDir.resolve(".dockerignore")));
        assertTrue(Files.exists(dockerDir.resolve("docker-compose.yml")));
        String dockerfile = Files.readString(dockerDir.resolve("Dockerfile"));
        assertTrue(dockerfile.contains("eclipse-temurin:25-jre-alpine") && dockerfile.contains("HEALTHCHECK"));

        // 2. Verify Unified Hardened Rust Native Workspace (Desktop Windows/Linux/macOS + Android + iOS)
        Path nativeDir = outDir.resolve("native");
        String cargoToml = Files.readString(nativeDir.resolve("Cargo.toml"));
        assertTrue(cargoToml.contains("lto = \"fat\"") && cargoToml.contains("overflow-checks = true") && cargoToml.contains("panic = \"abort\""));
        String cargoCfg = Files.readString(nativeDir.resolve(".cargo/config.toml"));
        assertTrue(cargoCfg.contains("relro") && cargoCfg.contains("noexecstack") && cargoCfg.contains("nxcompat"));
        String libRs = Files.readString(nativeDir.resolve("src/lib.rs"));
        assertTrue(libRs.contains("#![forbid(unsafe_code)]"));
        assertTrue(Files.exists(nativeDir.resolve("src/classes/login_validator.rs")));
        assertTrue(Files.exists(nativeDir.resolve("src/ui/my_home_component.rs")));
        assertTrue(Files.exists(nativeDir.resolve("src/ui/login_component.rs")));

        // Cross-compile & packaging scripts for Windows (.exe), Linux (AppImage/deb/rpm), macOS
        assertTrue(Files.exists(nativeDir.resolve("packaging/windows/build-windows-exe.sh")));
        assertTrue(Files.exists(nativeDir.resolve("packaging/windows/build-windows-exe.ps1")));
        assertTrue(Files.exists(nativeDir.resolve("packaging/linux/build-appimage.sh")));
        assertTrue(Files.exists(nativeDir.resolve("packaging/linux/AppDir/AppRun")));
        assertTrue(Files.exists(nativeDir.resolve("packaging/linux/build-deb.sh")));
        assertTrue(Files.exists(nativeDir.resolve("packaging/linux/build-rpm.sh")));
        assertTrue(Files.exists(nativeDir.resolve("packaging/macos/build-macos-universal.sh")));

        // Zero-Material Android Rust shell & iOS XCFramework shell
        Path androidGradle = nativeDir.resolve("mobile/android/app/build.gradle");
        assertTrue(Files.exists(androidGradle));
        String gradleSrc = Files.readString(androidGradle);
        assertFalse(gradleSrc.contains("com.google.android.material"), "Android must have ZERO Material Design");
        assertFalse(gradleSrc.contains("androidx.appcompat"), "Android must have ZERO AppCompat");
        assertTrue(Files.exists(nativeDir.resolve("mobile/android/build-android-apk.sh")));
        assertTrue(Files.exists(nativeDir.resolve("mobile/ios/project.yml")));
        assertTrue(Files.exists(nativeDir.resolve("mobile/ios/build-ios-xcframework.sh")));

        // 3. Real Rust compilation (cargo build) & headless PNG preview verification when cargo is installed!
        Path cargoBin = Path.of(System.getProperty("user.home", "/root"), ".cargo/bin/cargo");
        if (Files.isExecutable(cargoBin)) {
            Path sharedTarget = Path.of("../aloft-native-rs/target").toAbsolutePath().normalize();
            ProcessBuilder pb = new ProcessBuilder(cargoBin.toString(), "build");
            pb.directory(nativeDir.toFile());
            pb.environment().put("CARGO_TARGET_DIR", sharedTarget.toString());
            pb.environment().put("PATH", cargoBin.getParent() + File.pathSeparator + System.getenv("PATH"));
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String cargoOut = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(0, p.waitFor(), "Generated Rust native app failed cargo build:\n" + cargoOut);

            Path builtBin = sharedTarget.resolve("debug/myproject");
            assertTrue(Files.exists(builtBin), "Expected compiled Rust binary at " + builtBin);

            Path previewPng = tempDir.resolve("home-preview.png");
            ProcessBuilder rpb = new ProcessBuilder(
                    builtBin.toString(), "--render-preview", previewPng.toString(), "--width", "1280", "--height", "800"
            );
            rpb.redirectErrorStream(true);
            Process rp = rpb.start();
            String renderOut = new String(rp.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(0, rp.waitFor(), "Rust native preview render failed:\n" + renderOut);
            assertTrue(Files.exists(previewPng) && Files.size(previewPng) > 10_000, "Expected non-trivial rendered PNG");
        }

        // 4. Real javac compilation of generated AOT Backend + live HTTP/SQLite CRUD verification
        Path backendClasses = tempDir.resolve("compiled-backend");
        compileJavaDirectory(outDir.resolve("backend/src/main/java"), backendClasses);

        Path backendResources = outDir.resolve("backend/src/main/resources");
        Path runtimeDb = tempDir.resolve("aot-live.sqlite");
        try (URLClassLoader loader = new URLClassLoader(
                new URL[]{backendClasses.toUri().toURL(), backendResources.toUri().toURL()},
                getClass().getClassLoader())) {
            Class<?> appClass = loader.loadClass("com.example.multitarget.AloftApplication");
            Method startMethod = appClass.getMethod("startServer", int.class, boolean.class, String.class);
            AloftHttpServer server = (AloftHttpServer) startMethod.invoke(null, 0, true, runtimeDb.toAbsolutePath().toString());
            try {
                int port = server.getHttpLocalPort();
                assertTrue(port > 0);
                HttpClient http = HttpClient.newHttpClient();

                HttpResponse<String> status = http.send(
                        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/__aloft/status")).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(200, status.statusCode());
                assertTrue(status.body().contains("\"aot\":true"));
                assertTrue(status.body().contains("\"mobileWeb\":true"));

                String regPayload = """
                        {
                          "args": [],
                          "dom": {
                            "reg-name": { "value": "  Ada Lovelace  " },
                            "reg-email": { "value": "  ADA@ALOFT.DEV  " },
                            "reg-password": { "value": "secret99" }
                          },
                          "state": {}
                        }
                        """;
                HttpResponse<String> regRes = http.send(
                        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/__aloft/update/LoginComponent/submitRegister"))
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(regPayload))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(200, regRes.statusCode());
                assertTrue(regRes.body().contains("\"ok\":true") && regRes.body().contains("Account created for Ada Lovelace!"));

                String loginPayload = """
                        {
                          "args": [],
                          "dom": {
                            "login-email": { "value": "ADA@ALOFT.DEV" },
                            "login-password": { "value": "secret99" }
                          },
                          "state": {}
                        }
                        """;
                HttpResponse<String> authRes = http.send(
                        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/__aloft/update/LoginComponent/submitLogin"))
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString(loginPayload))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(200, authRes.statusCode());
                assertTrue(authRes.body().contains("Welcome back, Ada Lovelace!") && authRes.body().contains("Total users in SQLite: 1"));

                HttpResponse<String> rpcRes = http.send(
                        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/__aloft/call/AuthApi/userSummary"))
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString("[\"ada@aloft.dev\"]"))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
                assertEquals(200, rpcRes.statusCode());
                assertTrue(rpcRes.body().contains("\"found\":true") && rpcRes.body().contains("Ada Lovelace"));
                assertFalse(rpcRes.body().contains("secret99"), "Hidden password field must NEVER leak");
            } finally {
                server.stop();
            }
        }
    }

    @Test
    void projectBlockOverridesSettingsJsonTargets(@TempDir Path tempDir) throws Exception {
        Path srcDir = tempDir.resolve("src");
        Files.createDirectories(srcDir);
        Files.writeString(srcDir.resolve("App.aloft"), """
                ::project OverrideDemo {
                    name: "OverrideDemo"
                    targets: ["backend-only", "docker"]
                    styleFramework: "aloft-ui"
                    desktop: { enabled: true, linuxFormats: ["appimage", "deb"], backendMode: "remote" }
                    ios: { enabled: true, bundleId: "io.aloft.override" }
                }
                """);

        AloftBuildOrchestrator.BuildReport report = AloftBuildOrchestrator.build(
                null, srcDir.toString(), List.of(), tempDir.resolve("dist").toString()
        );
        assertTrue(report.isSuccess(), () -> "Errors: " + report.getErrors());
        BuildConfig bc = report.getIr().getBuildConfig();
        assertEquals("backend-only", bc.getBackend().getMode());
        assertTrue(bc.getDocker().isEnabled());
        assertTrue(bc.getDesktop().isEnabled());
        assertEquals("remote", bc.getDesktop().getBackendMode());
        assertTrue(bc.getDesktop().hasLinuxFormat("appimage"));
        assertTrue(bc.getDesktop().hasLinuxFormat("deb"));
        assertFalse(bc.getDesktop().hasLinuxFormat("rpm"));
        assertEquals("io.aloft.override", bc.getIos().getBundleId());
        assertFalse(Files.exists(tempDir.resolve("dist/backend/src/main/resources/static/classes.js")),
                "backend-only mode should omit web JS bundles");
    }

    private static void compileJavaDirectory(Path srcRoot, Path outClasses) throws Exception {
        Files.createDirectories(outClasses);
        List<File> javaFiles = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(srcRoot)) {
            walk.filter(p -> p.toString().endsWith(".java")).map(Path::toFile).forEach(javaFiles::add);
        }
        assertFalse(javaFiles.isEmpty(), "Expected generated Java files in " + srcRoot);

        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        assertNotNull(javac, "System JavaCompiler must be available");
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fm = javac.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(javaFiles);
            List<String> opts = List.of("-d", outClasses.toString(), "-cp", System.getProperty("java.class.path"));
            boolean ok = Boolean.TRUE.equals(javac.getTask(null, fm, diagnostics, opts, null, units).call());
            if (!ok) {
                StringBuilder errs = new StringBuilder();
                for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
                    errs.append(d.toString()).append("\n");
                }
                fail("Generated Java failed javac in " + srcRoot + ":\n" + errs);
            }
        }
    }
}
