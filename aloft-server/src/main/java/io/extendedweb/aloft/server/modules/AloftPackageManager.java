package io.extendedweb.aloft.server.modules;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.Module;
import io.extendedweb.aloft.lib.application.config.ModuleList;
import io.extendedweb.aloft.lib.modules.AloftModuleLoader;
import io.extendedweb.aloft.lib.modules.AloftModuleMetadata;
import io.extendedweb.aloft.lib.modules.AloftModuleRegistry;
import io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.stream.Stream;

/**
 * Local Aloft package &amp; module manager supporting:
 * <ul>
 *   <li>Scaffolding new Java, pure-{@code .aloft}, or hybrid modules ({@code aloft module new})</li>
 *   <li>Adding/removing module dependencies in {@code settings.json} ({@code aloft add} / {@code aloft remove})</li>
 *   <li>Installing local/JAR/built-in modules into {@code aloft_modules/} and generating deterministic
 *       {@code aloft-lock.json} with SHA-256 integrity hashes ({@code aloft install})</li>
 *   <li>Listing active modules and their registered capabilities ({@code aloft module list})</li>
 * </ul>
 *
 * <p>Remote HTTP registry downloads ({@code registry.extendedweb.io}) are intentionally deferred until the
 * online repository HTTP contract is finalized; remote specs are still recorded cleanly in {@code settings.json}
 * and {@code aloft-lock.json}.
 */
public final class AloftPackageManager {

    public static final String LOCK_FILE = "aloft-lock.json";
    public static final Set<String> BUILTIN_MODULES = Set.of(
            AloftWebSocketModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.CameraModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.BluetoothModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.AppLinksModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.GeolocationModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.BiometricsModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.NotificationsModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.DevToolsModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.OfflineModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.LifecycleModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.FileSystemModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.SecureStorageModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.OAuthModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.JFluxEncryptedApiModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.IntlModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.EncodingModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.CryptoModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.UuidModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.PdfModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.XmlModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.BitwiseModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.CsvModule.MODULE_ID,
            io.extendedweb.aloft.server.modules.builtin.ShellModule.MODULE_ID
    );

    public record InstallReport(
            List<String> installed,
            List<String> builtins,
            List<String> deferredRemote,
            Path lockFilePath
    ) {}

    private AloftPackageManager() {}

    /**
     * Scaffolds a new module directory ({@code type} = {@code "aloft"}, {@code "java"}, or {@code "hybrid"}).
     */
    public static Path scaffoldModule(String rawId, String rawType, Path outDir) throws IOException {
        String id = (rawId == null || rawId.isBlank()) ? "@community/my-module" : rawId.trim();
        String type = (rawType == null || rawType.isBlank()) ? "hybrid" : rawType.trim().toLowerCase(Locale.ROOT);
        if (!type.equals("aloft") && !type.equals("java") && !type.equals("hybrid")) {
            throw new IllegalArgumentException("Unsupported module type '" + rawType + "'. Expected: aloft, java, or hybrid.");
        }

        String shortName = id.contains("/") ? id.substring(id.lastIndexOf('/') + 1) : id;
        String pascal = toPascalCase(shortName);
        String pkgName = "io.extendedweb.aloft.modules." + shortName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
        String entryClass = (type.equals("java") || type.equals("hybrid")) ? (pkgName + "." + pascal + "Module") : "";

        Path targetDir = outDir != null ? outDir.toAbsolutePath() : Path.of(shortName).toAbsolutePath();
        Files.createDirectories(targetDir);

        // 1. aloft-module.json
        String manifestJson = """
                {
                  "id": "%s",
                  "name": "%s",
                  "version": "0.1.0",
                  "description": "Aloft %s module (%s)",
                  "license": "MIT",
                  "entryClass": "%s",
                  "aloftRoot": "aloft",
                  "targets": ["web", "server", "desktop", "android", "ios"],
                  "dependencies": {}
                }
                """.formatted(id, pascal, type, id, entryClass);
        Files.writeString(targetDir.resolve(AloftModuleLoader.MANIFEST_FILE), manifestJson, StandardCharsets.UTF_8);

        // 2. .aloft component/class bundle (for aloft and hybrid modules)
        if (type.equals("aloft") || type.equals("hybrid")) {
            Path aloftDir = targetDir.resolve("aloft");
            Files.createDirectories(aloftDir);
            String aloftWidget = """
                    component %sWidget {
                        mount: Card(
                            title: '%s Module',
                            text: 'Loaded from %s'
                        )
                    }
                    """.formatted(pascal, pascal, id);
            Files.writeString(aloftDir.resolve(pascal + "Widget.aloft"), aloftWidget, StandardCharsets.UTF_8);
        }

        // 3. Java AloftModule project + ServiceLoader SPI (for java and hybrid modules)
        if (type.equals("java") || type.equals("hybrid")) {
            String artifactId = shortName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");
            Path javaDir = targetDir.resolve("src/main/java").resolve(pkgName.replace('.', '/'));
            Path spiDir = targetDir.resolve("src/main/resources/META-INF/services");
            Files.createDirectories(javaDir);
            Files.createDirectories(spiDir);

            String pom = """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <project xmlns="http://maven.apache.org/POM/4.0.0"
                             xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
                             xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
                        <modelVersion>4.0.0</modelVersion>
                        <groupId>%s</groupId>
                        <artifactId>%s</artifactId>
                        <version>0.1.0</version>
                        <properties>
                            <maven.compiler.release>25</maven.compiler.release>
                            <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
                        </properties>
                        <dependencies>
                            <dependency>
                                <groupId>io.extendedweb.aloft</groupId>
                                <artifactId>lib</artifactId>
                                <version>1.0</version>
                                <scope>provided</scope>
                            </dependency>
                        </dependencies>
                    </project>
                    """.formatted(pkgName, artifactId);
            Files.writeString(targetDir.resolve("pom.xml"), pom, StandardCharsets.UTF_8);

            String javaSrc = """
                    package %s;

                    import io.extendedweb.aloft.lib.modules.*;

                    import java.util.List;

                    public class %sModule extends AloftModule {

                        @Override
                        public AloftModuleMetadata getMetadata() {
                            return AloftModuleMetadata.builder("%s", "0.1.0")
                                    .name("%s")
                                    .description("Custom Aloft Java module")
                                    .build();
                        }

                        @Override
                        public List<AloftModuleClass> getClasses() {
                            return List.of(new %sApi());
                        }

                        @Override
                        public List<AloftClientAsset> getClientAssets(AloftModuleContext context) {
                            return List.of(
                                    AloftClientAsset.dynamicJs("%s-client",
                                            ctx -> "console.debug('[aloft] Loaded module %s');")
                            );
                        }

                        public static class %sApi extends AloftModuleClass {
                            @Override
                            public String getName() {
                                return "%s";
                            }

                            @AloftExport(value = "ping", description = "Returns a greeting from the %s module")
                            public String ping(String caller) {
                                return "pong:" + (caller == null ? "aloft" : caller);
                            }
                        }
                    }
                    """.formatted(pkgName, pascal, id, pascal, pascal, artifactId, id, pascal, pascal, pascal);
            Files.writeString(javaDir.resolve(pascal + "Module.java"), javaSrc, StandardCharsets.UTF_8);
            Files.writeString(spiDir.resolve("io.extendedweb.aloft.lib.modules.AloftModule"), entryClass + "\n", StandardCharsets.UTF_8);
        }

        return targetDir;
    }

    /**
     * Adds a module spec (local directory, JAR file, built-in module id, or registry package) to
     * {@code settings.json} and runs {@link #installModules(Path)}.
     */
    @SuppressWarnings("unchecked")
    public static InstallReport addModule(Path projectDir, String spec, String explicitId) throws IOException {
        if (spec == null || spec.isBlank()) {
            throw new IllegalArgumentException("Module spec is required (e.g. ./modules/my-mod, ./lib/mod.jar, or @extendedweb/websockets)");
        }
        Path root = projectDir.toAbsolutePath().normalize();
        Path settingsPath = resolveSettingsPath(root);
        JSONObject settings = readJsonOrEmpty(settingsPath);
        JSONObject modulesObj = settings.get("modules") instanceof JSONObject existing ? existing : new JSONObject();

        String trimmed = spec.trim();
        Path candidatePath = root.resolve(trimmed).normalize();
        String moduleId = explicitId;

        if (Files.isDirectory(candidatePath)) {
            Path manifest = candidatePath.resolve(AloftModuleLoader.MANIFEST_FILE);
            if (moduleId == null || moduleId.isBlank()) {
                moduleId = Files.isRegularFile(manifest)
                        ? AloftModuleMetadata.fromJsonFile(manifest).getId()
                        : candidatePath.getFileName().toString();
            }
            JSONObject entry = new JSONObject();
            entry.put("path", relativizeIfUnder(root, candidatePath));
            modulesObj.put(moduleId, entry);
        } else if (Files.isRegularFile(candidatePath) && trimmed.endsWith(".jar")) {
            if (moduleId == null || moduleId.isBlank()) {
                String fn = candidatePath.getFileName().toString();
                moduleId = fn.substring(0, fn.length() - 4);
            }
            JSONObject entry = new JSONObject();
            entry.put("jar", relativizeIfUnder(root, candidatePath));
            modulesObj.put(moduleId, entry);
        } else {
            // Package id (optionally id@version, e.g. @extendedweb/websockets@^1.0.0)
            String version = "^1.0.0";
            int atIdx = trimmed.lastIndexOf('@');
            if (atIdx > 0) {
                version = trimmed.substring(atIdx + 1).trim();
                trimmed = trimmed.substring(0, atIdx).trim();
            }
            if (moduleId == null || moduleId.isBlank()) moduleId = trimmed;
            modulesObj.put(moduleId, version);
        }

        settings.put("modules", modulesObj);
        writePrettyJson(settingsPath, settings);
        return installModules(root);
    }

    /**
     * Removes a module from {@code settings.json}, deletes its installed folder under {@code aloft_modules/},
     * and refreshes {@code aloft-lock.json}.
     */
    @SuppressWarnings("unchecked")
    public static InstallReport removeModule(Path projectDir, String moduleId) throws IOException {
        if (moduleId == null || moduleId.isBlank()) {
            throw new IllegalArgumentException("Module id is required");
        }
        Path root = projectDir.toAbsolutePath().normalize();
        Path settingsPath = resolveSettingsPath(root);
        JSONObject settings = readJsonOrEmpty(settingsPath);
        if (settings.get("modules") instanceof JSONObject modulesObj) {
            modulesObj.remove(moduleId.trim());
            settings.put("modules", modulesObj);
            writePrettyJson(settingsPath, settings);
        }
        Path installedDir = root.resolve("aloft_modules").resolve(moduleId.trim()).normalize();
        if (installedDir.startsWith(root.resolve("aloft_modules")) && Files.exists(installedDir)) {
            deleteRecursive(installedDir);
        }
        return installModules(root);
    }

    /**
     * Resolves every module declared in {@code settings.json}, installs local/JAR packages into
     * {@code aloft_modules/}, and writes a deterministic {@code aloft-lock.json}.
     */
    public static InstallReport installModules(Path projectDir) throws IOException {
        Path root = projectDir.toAbsolutePath().normalize();
        Path settingsPath = resolveSettingsPath(root);
        JSONObject settings = readJsonOrEmpty(settingsPath);
        ModuleList moduleList = ModuleList.fromJson(settings.get("modules"), settings.get("registry"));

        Path modulesDir = root.resolve(moduleList.getModulesDir());
        Files.createDirectories(modulesDir);

        List<String> installed = new ArrayList<>();
        List<String> builtins = new ArrayList<>();
        List<String> deferredRemote = new ArrayList<>();

        Map<String, Object> lockPackages = new LinkedHashMap<>();

        for (Module mod : moduleList.getModules()) {
            if (!mod.isEnabled()) continue;
            Map<String, Object> lockEntry = new LinkedHashMap<>();
            lockEntry.put("id", mod.getId());
            lockEntry.put("version", mod.getVersion());

            if (mod.getPath() != null && !mod.getPath().isBlank()) {
                Path srcDir = root.resolve(mod.getPath()).normalize();
                if (!Files.isDirectory(srcDir)) {
                    throw new IOException("Local module directory not found for '" + mod.getId() + "': " + srcDir);
                }
                Path destDir = modulesDir.resolve(mod.getId()).normalize();
                copyDirectoryClean(srcDir, destDir);
                String version = mod.getVersion();
                Path manifest = destDir.resolve(AloftModuleLoader.MANIFEST_FILE);
                if (Files.isRegularFile(manifest)) {
                    version = AloftModuleMetadata.fromJsonFile(manifest).getVersion();
                }
                lockEntry.put("version", version);
                lockEntry.put("source", "local");
                lockEntry.put("resolved", mod.getPath());
                lockEntry.put("integrity", computeDirectorySha256(destDir));
                installed.add(mod.getId());
            } else if (mod.getJar() != null && !mod.getJar().isBlank()) {
                Path srcJar = root.resolve(mod.getJar()).normalize();
                if (!Files.isRegularFile(srcJar)) {
                    throw new IOException("Module JAR not found for '" + mod.getId() + "': " + srcJar);
                }
                Path destDir = modulesDir.resolve(mod.getId()).normalize();
                Files.createDirectories(destDir);
                Path destJar = destDir.resolve(srcJar.getFileName());
                Files.copy(srcJar, destJar, StandardCopyOption.REPLACE_EXISTING);
                lockEntry.put("source", "jar");
                lockEntry.put("resolved", mod.getJar());
                lockEntry.put("integrity", computeFileSha256(destJar));
                installed.add(mod.getId());
            } else if (BUILTIN_MODULES.contains(mod.getId())) {
                lockEntry.put("source", "builtin");
                lockEntry.put("resolved", "classpath:" + mod.getId());
                builtins.add(mod.getId());
            } else {
                // Check if already unpacked locally under aloft_modules/<id>
                Path existingDir = modulesDir.resolve(mod.getId()).normalize();
                if (Files.isDirectory(existingDir)) {
                    String version = mod.getVersion();
                    Path manifest = existingDir.resolve(AloftModuleLoader.MANIFEST_FILE);
                    if (Files.isRegularFile(manifest)) {
                        version = AloftModuleMetadata.fromJsonFile(manifest).getVersion();
                    }
                    lockEntry.put("version", version);
                    lockEntry.put("source", "installed");
                    lockEntry.put("integrity", computeDirectorySha256(existingDir));
                    installed.add(mod.getId());
                } else {
                    lockEntry.put("source", "registry");
                    lockEntry.put("registry", moduleList.getRegistryUrl());
                    lockEntry.put("status", "deferred-remote-registry");
                    deferredRemote.add(mod.getId());
                }
            }
            lockPackages.put(mod.getId(), lockEntry);
        }

        Map<String, Object> lockRoot = new LinkedHashMap<>();
        lockRoot.put("lockfileVersion", 1);
        lockRoot.put("registry", moduleList.getRegistryUrl());
        lockRoot.put("packages", lockPackages);

        Path lockPath = root.resolve(LOCK_FILE);
        Files.writeString(lockPath, formatPrettyJson(AloftCallableRuntime.serializeToJson(lockRoot)), StandardCharsets.UTF_8);
        return new InstallReport(installed, builtins, deferredRemote, lockPath);
    }

    /**
     * Loads and returns the active {@link AloftModuleRegistry} for a project directory.
     */
    public static AloftModuleRegistry inspectModules(Path projectDir) throws IOException {
        Path root = projectDir.toAbsolutePath().normalize();
        Path settingsPath = resolveSettingsPath(root);
        AppConfig cfg = Files.isRegularFile(settingsPath) ? new AppConfig(settingsPath.toString()) : null;
        return new AloftModuleLoader().loadAll(cfg, root);
    }

    private static Path resolveSettingsPath(Path root) {
        Path settings = root.resolve("settings.json");
        if (Files.isRegularFile(settings)) return settings;
        Path fallback = root.resolve("my-project.json");
        if (Files.isRegularFile(fallback)) return fallback;
        return settings;
    }

    private static JSONObject readJsonOrEmpty(Path path) throws IOException {
        if (!Files.isRegularFile(path)) return new JSONObject();
        try {
            Object parsed = new JSONParser().parse(Files.readString(path, StandardCharsets.UTF_8));
            return parsed instanceof JSONObject obj ? obj : new JSONObject();
        } catch (Exception e) {
            throw new IOException("Failed to parse JSON file " + path + ": " + e.getMessage(), e);
        }
    }

    private static void writePrettyJson(Path path, JSONObject obj) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, formatPrettyJson(obj.toJSONString()), StandardCharsets.UTF_8);
    }

    private static String relativizeIfUnder(Path root, Path target) {
        if (target.startsWith(root)) {
            return "./" + root.relativize(target).toString().replace('\\', '/');
        }
        return target.toString().replace('\\', '/');
    }

    private static void copyDirectoryClean(Path src, Path dest) throws IOException {
        if (Files.exists(dest)) deleteRecursive(dest);
        Files.createDirectories(dest);
        try (Stream<Path> walk = Files.walk(src)) {
            for (Path p : walk.toList()) {
                Path rel = src.relativize(p);
                String relStr = rel.toString().replace('\\', '/');
                if (relStr.startsWith("target/") || relStr.equals("target") || relStr.startsWith(".git")) continue;
                Path target = dest.resolve(rel);
                if (Files.isDirectory(p)) {
                    Files.createDirectories(target);
                } else {
                    Files.createDirectories(target.getParent());
                    Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void deleteRecursive(Path path) throws IOException {
        try (Stream<Path> walk = Files.walk(path)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    private static String computeFileSha256(Path file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(Files.readAllBytes(file));
            return "sha256-" + Base64.getEncoder().encodeToString(md.digest());
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private static String computeDirectorySha256(Path dir) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (Stream<Path> walk = Files.walk(dir)) {
                List<Path> files = walk.filter(Files::isRegularFile).sorted().toList();
                for (Path f : files) {
                    String rel = dir.relativize(f).toString().replace('\\', '/');
                    md.update(rel.getBytes(StandardCharsets.UTF_8));
                    md.update((byte) 0);
                    md.update(Files.readAllBytes(f));
                    md.update((byte) 0);
                }
            }
            return "sha256-" + Base64.getEncoder().encodeToString(md.digest());
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private static String toPascalCase(String input) {
        StringBuilder sb = new StringBuilder();
        boolean upper = true;
        for (char c : input.toCharArray()) {
            if (!Character.isLetterOrDigit(c)) {
                upper = true;
            } else {
                sb.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        String res = sb.toString();
        return res.isEmpty() || !Character.isLetter(res.charAt(0)) ? "Custom" + res : res;
    }

    /**
     * Lightweight JSON pretty-printer so {@code settings.json} and {@code aloft-lock.json} stay human-readable.
     */
    public static String formatPrettyJson(String raw) {
        if (raw == null || raw.isBlank()) return "{}\n";
        StringBuilder out = new StringBuilder(raw.length() + 64);
        int indent = 0;
        boolean inStr = false;
        boolean esc = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (inStr) {
                out.append(c);
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
                continue;
            }
            switch (c) {
                case '"' -> { inStr = true; out.append(c); }
                case '{', '[' -> {
                    out.append(c);
                    // Keep empty {} or [] compact
                    int next = nextNonWs(raw, i + 1);
                    if (next != -1 && ((c == '{' && raw.charAt(next) == '}') || (c == '[' && raw.charAt(next) == ']'))) {
                        out.append(raw.charAt(next));
                        i = next;
                    } else {
                        indent++;
                        out.append('\n').append("  ".repeat(indent));
                    }
                }
                case '}', ']' -> {
                    indent = Math.max(0, indent - 1);
                    out.append('\n').append("  ".repeat(indent)).append(c);
                }
                case ',' -> out.append(",\n").append("  ".repeat(indent));
                case ':' -> out.append(": ");
                default -> {
                    if (!Character.isWhitespace(c)) out.append(c);
                }
            }
        }
        return out.append('\n').toString();
    }

    private static int nextNonWs(String s, int start) {
        for (int i = start; i < s.length(); i++) {
            if (!Character.isWhitespace(s.charAt(i))) return i;
        }
        return -1;
    }
}
