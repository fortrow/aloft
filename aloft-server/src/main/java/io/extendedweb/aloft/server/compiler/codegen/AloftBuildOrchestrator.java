package io.extendedweb.aloft.server.compiler.codegen;

import com.fortrow.jflux.todash.__;
import io.extendedweb.aloft.bridge.AloftJson;
import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.BuildConfig;
import io.extendedweb.aloft.server.compiler.codegen.backend.JavaBackendEmitter;
import io.extendedweb.aloft.server.compiler.codegen.docker.DockerEmitter;
import io.extendedweb.aloft.server.compiler.codegen.rust.RustNativeEmitter;
import io.extendedweb.aloft.server.compiler.compile.base.AloftCompiler;
import io.extendedweb.aloft.server.compiler.ir.AloftAppIR;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

/**
 * Orchestrates multi-target Aloft compilation from {@code settings.json} + {@code ::project}
 * into {@code dist/}:
 * <ul>
 *   <li><b>backend</b>: AOT Java 25 HTTP/HTTPS server + Web / Mobile-Web PWA (Jetty 12 + JFlux 1.2.1)</li>
 *   <li><b>docker</b>: Multi-stage JDK 25 Dockerfile + docker-compose.yml</li>
 *   <li><b>native</b>: Unified hardened Rust cross-compile workspace powering Desktop (Windows {@code .exe},
 *       Linux {@code AppImage}/{@code .deb}/{@code .rpm}, macOS {@code .app}/{@code .dmg}) and Mobile
 *       (Android zero-Material {@code .so}, iOS {@code .xcframework})</li>
 * </ul>
 */
public final class AloftBuildOrchestrator {

    public static final class BuildReport {
        private final Path outDir;
        private final Map<String, List<Path>> artifactsByTarget;
        private final List<Path> packagedArtifacts;
        private final List<String> notes;
        private final List<String> errors;
        private final AloftAppIR ir;

        public BuildReport(
                Path outDir,
                Map<String, List<Path>> artifactsByTarget,
                List<Path> packagedArtifacts,
                List<String> notes,
                List<String> errors,
                AloftAppIR ir
        ) {
            this.outDir = outDir;
            this.artifactsByTarget = Collections.unmodifiableMap(new LinkedHashMap<>(artifactsByTarget));
            this.packagedArtifacts = Collections.unmodifiableList(new ArrayList<>(packagedArtifacts));
            this.notes = Collections.unmodifiableList(new ArrayList<>(notes));
            this.errors = Collections.unmodifiableList(new ArrayList<>(errors));
            this.ir = ir;
        }

        public Path getOutDir() { return outDir; }
        public Map<String, List<Path>> getArtifactsByTarget() { return artifactsByTarget; }
        public List<Path> getPackagedArtifacts() { return packagedArtifacts; }
        public List<String> getNotes() { return notes; }
        public List<String> getErrors() { return errors; }
        public AloftAppIR getIr() { return ir; }
        public boolean isSuccess() { return errors.isEmpty(); }
    }

    private AloftBuildOrchestrator() { }

    public static BuildReport build(String configPath, String srcPath, List<String> targetOverrides, String outDirOverride) {
        return build(configPath, srcPath, targetOverrides, outDirOverride, false);
    }

    public static BuildReport build(
            String configPath,
            String srcPath,
            List<String> targetOverrides,
            String outDirOverride,
            boolean runPackaging
    ) {
        Map<String, List<Path>> artifacts = new LinkedHashMap<>();
        List<Path> packaged = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        File cfgFile = AppConfig.resolveConfigFile(configPath, new File("."));
        AppConfig appConfig = null;
        if (cfgFile != null && cfgFile.exists()) {
            appConfig = new AppConfig(cfgFile.getAbsolutePath());
        }

        AloftCompiler compiler;
        if (srcPath != null && !srcPath.isBlank()) {
            File src = new File(srcPath);
            if (!src.exists()) {
                errors.add("Source path does not exist: " + src.getAbsolutePath());
                return new BuildReport(Path.of(outDirOverride != null ? outDirOverride : "dist"), artifacts, packaged, notes, errors, null);
            }
            compiler = src.isDirectory() ? new AloftCompiler(src.getAbsolutePath(), false) : new AloftCompiler(src, false);
        } else if (appConfig != null && appConfig.getEntryPoint() != null) {
            compiler = new AloftCompiler(appConfig, false);
        } else {
            errors.add("No --src provided and no project-file configured in " + (cfgFile != null ? cfgFile.getName() : "settings.json"));
            return new BuildReport(Path.of(outDirOverride != null ? outDirOverride : "dist"), artifacts, packaged, notes, errors, null);
        }

        if (compiler.hasErrors()) {
            errors.addAll(compiler.getErrors());
            return new BuildReport(Path.of(outDirOverride != null ? outDirOverride : "dist"), artifacts, packaged, notes, errors, null);
        }

        AloftAppIR ir = AloftAppIR.from(compiler);
        AloftAppIR backendIr = AloftAppIR.from(compiler, "backend");
        AloftAppIR desktopIr = AloftAppIR.from(compiler, "desktop");
        AloftAppIR androidIr = AloftAppIR.from(compiler, "android");
        AloftAppIR iosIr = AloftAppIR.from(compiler, "ios");

        BuildConfig bc = ir.getBuildConfig();
        if (appConfig != null && compiler.getConfig() == null) {
            bc = compiler.getProjectObject() != null
                    ? compiler.getProjectObject().resolveBuildConfig(appConfig)
                    : appConfig.getBuildConfig();
        }
        if (targetOverrides != null && !targetOverrides.isEmpty()) {
            bc.selectTargets(targetOverrides);
        }

        Path outRoot = Path.of((outDirOverride != null && !outDirOverride.isBlank()) ? outDirOverride : bc.getOutDir());
        try {
            Files.createDirectories(outRoot);
            boolean needBackend = bc.getBackend().isEnabled()
                    || bc.getDocker().isEnabled()
                    || (bc.getDesktop().isEnabled() && bc.getDesktop().isExportBackend());
            boolean needNative = bc.getDesktop().isEnabled() || bc.getAndroid().isEnabled() || bc.getIos().isEnabled();

            if (needBackend) {
                artifacts.put("backend", new JavaBackendEmitter().emit(backendIr, outRoot.resolve("backend")));
            }
            // Docker is strictly a rapid deployment export of the compiled Java 25 server app
            if (bc.getDocker().isEnabled()) {
                artifacts.put("docker", new DockerEmitter().emit(backendIr, outRoot.resolve("docker")));
            }
            if (needNative) {
                boolean distinctNativeProjects =
                        !desktopIr.getProjectId().equals(androidIr.getProjectId())
                                || !desktopIr.getProjectId().equals(iosIr.getProjectId())
                                || !androidIr.getProjectId().equals(iosIr.getProjectId());
                if (distinctNativeProjects) {
                    if (bc.getDesktop().isEnabled()) {
                        desktopIr.getBuildConfig().getDesktop().setEnabled(true);
                        desktopIr.getBuildConfig().getAndroid().setEnabled(false);
                        desktopIr.getBuildConfig().getIos().setEnabled(false);
                        artifacts.put("native-desktop", new RustNativeEmitter().emit(desktopIr, outRoot.resolve("native-desktop")));
                    }
                    if (bc.getAndroid().isEnabled()) {
                        androidIr.getBuildConfig().getDesktop().setEnabled(false);
                        androidIr.getBuildConfig().getAndroid().setEnabled(true);
                        androidIr.getBuildConfig().getIos().setEnabled(false);
                        artifacts.put("native-android", new RustNativeEmitter().emit(androidIr, outRoot.resolve("native-android")));
                    }
                    if (bc.getIos().isEnabled()) {
                        iosIr.getBuildConfig().getDesktop().setEnabled(false);
                        iosIr.getBuildConfig().getAndroid().setEnabled(false);
                        iosIr.getBuildConfig().getIos().setEnabled(true);
                        artifacts.put("native-ios", new RustNativeEmitter().emit(iosIr, outRoot.resolve("native-ios")));
                    }
                } else {
                    desktopIr.getBuildConfig().getDesktop().setEnabled(bc.getDesktop().isEnabled());
                    desktopIr.getBuildConfig().getAndroid().setEnabled(bc.getAndroid().isEnabled());
                    desktopIr.getBuildConfig().getIos().setEnabled(bc.getIos().isEnabled());
                    artifacts.put("native", new RustNativeEmitter().emit(desktopIr, outRoot.resolve("native")));
                }
            }

            if (runPackaging) {
                runPackageSteps(backendIr, bc, outRoot, artifacts, packaged, notes, errors);
            }

            // Write build-manifest.json
            Map<String, Object> manifest = new LinkedHashMap<>();
            manifest.put("project", ir.getDisplayName());
            Map<String, String> projectMap = new LinkedHashMap<>();
            compiler.getRegister().getProjectsByBuildType().forEach((k, v) -> projectMap.put(k, v.getDisplayName()));
            manifest.put("projectsByBuildType", projectMap);
            manifest.put("package", ir.getPackageName());
            manifest.put("version", ir.getVersion());
            manifest.put("styleFramework", bc.getStyleFramework());
            manifest.put("selectableText", bc.isSelectableText());
            manifest.put("nativeEngine", "rust (taffy + cosmic-text + tiny-skia + winit)");
            manifest.put("dockerExport", "Java 25 server rapid deployment container");
            Map<String, Integer> counts = new LinkedHashMap<>();
            for (Map.Entry<String, List<Path>> e : artifacts.entrySet()) {
                counts.put(e.getKey(), e.getValue().size());
            }
            manifest.put("targets", counts);
            List<String> pkgPaths = new ArrayList<>();
            for (Path p : packaged) pkgPaths.add(outRoot.relativize(p).toString());
            manifest.put("packaged", pkgPaths);
            Files.writeString(outRoot.resolve("build-manifest.json"), AloftJson.stringify(manifest), StandardCharsets.UTF_8);

            __.printPrettyLn("Aloft build complete -> " + outRoot.toAbsolutePath() + " (" + String.join(", ", artifacts.keySet()) + ")", __.TextColor.GREEN);
        } catch (IOException e) {
            errors.add("Build IO error: " + e.getMessage());
        } finally {
            if (appConfig != null) appConfig.closeDbs();
        }

        return new BuildReport(outRoot, artifacts, packaged, notes, errors, ir);
    }

    private static void runPackageSteps(
            AloftAppIR ir,
            BuildConfig bc,
            Path outRoot,
            Map<String, List<Path>> artifacts,
            List<Path> packaged,
            List<String> notes,
            List<String> errors
    ) throws IOException {
        String slug = ir.getProjectId().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]+", "-");

        // 1. Package AOT Backend JAR
        if (artifacts.containsKey("backend")) {
            Path backendDir = outRoot.resolve("backend");
            Path jarOut = backendDir.resolve("target").resolve(slug + "-backend-" + ir.getVersion() + ".jar");
            String err = compileAndPackageJar(
                    backendDir.resolve("src/main/java"),
                    backendDir.resolve("src/main/resources"),
                    jarOut,
                    ir.getPackageName() + ".AloftApplication"
            );
            if (err != null) {
                errors.add("Backend packaging failed: " + err);
            } else {
                packaged.add(jarOut);
                notes.add("Packaged AOT backend JAR: " + jarOut);
            }
        }

        // 2. Compile Rust Native Desktop binary & Linux .deb (when cargo is available)
        if (artifacts.containsKey("native")) {
            String cargoBin = resolveCargoBinary();
            Path nativeDir = outRoot.resolve("native");
            if (cargoBin == null) {
                notes.add("Cargo not found on PATH; Rust cross-compile workspace emitted at " + nativeDir);
                return;
            }
            boolean releaseMode = !"false".equalsIgnoreCase(System.getenv("ALOFT_RUST_RELEASE"));
            Path sharedTargetDir = locateSharedRustTargetDir();
            List<String> cmd = new ArrayList<>();
            cmd.add(cargoBin);
            cmd.add("build");
            if (releaseMode) cmd.add("--release");

            Map<String, String> env = new LinkedHashMap<>();
            if (sharedTargetDir != null) {
                env.put("CARGO_TARGET_DIR", sharedTargetDir.toString());
            }
            String cargoBinDir = Path.of(cargoBin).getParent() != null ? Path.of(cargoBin).getParent().toString() : "";
            String pathEnv = System.getenv("PATH");
            if (!cargoBinDir.isEmpty()) {
                env.put("PATH", cargoBinDir + File.pathSeparator + (pathEnv != null ? pathEnv : ""));
            }

            try {
                int code = runProcess(nativeDir, cmd, env);
                if (code != 0) {
                    errors.add("Rust native compilation failed (cargo exited with code " + code + ")");
                    return;
                }
                Path targetBase = sharedTargetDir != null ? sharedTargetDir : nativeDir.resolve("target");
                Path builtBin = targetBase.resolve(releaseMode ? "release" : "debug").resolve(slug);
                if (Files.exists(builtBin)) {
                    Path outBin = nativeDir.resolve("target/bin").resolve(slug);
                    Files.createDirectories(outBin.getParent());
                    Files.copy(builtBin, outBin, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    outBin.toFile().setExecutable(true);
                    packaged.add(outBin);
                    notes.add("Compiled hardened Rust native binary: " + outBin);

                    // Package standalone native Linux .deb (zero JVM!) when dpkg-deb is present
                    if (bc.getDesktop().hasPlatform("linux") && bc.getDesktop().hasLinuxFormat("deb") && commandExists("dpkg-deb")) {
                        Path debOut = buildNativeLinuxDeb(ir, nativeDir, outBin, slug);
                        if (debOut != null) {
                            packaged.add(debOut);
                            notes.add("Built standalone Rust Linux .deb package: " + debOut);
                        }
                    }
                }
            } catch (Exception e) {
                errors.add("Rust native packaging error: " + e.getMessage());
            }
        }
    }

    private static Path buildNativeLinuxDeb(AloftAppIR ir, Path nativeDir, Path bin, String slug) {
        try {
            Path stage = nativeDir.resolve("target/deb-stage");
            Files.createDirectories(stage.resolve("DEBIAN"));
            Files.createDirectories(stage.resolve("usr/bin"));
            Path destBin = stage.resolve("usr/bin").resolve(slug);
            Files.copy(bin, destBin, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            destBin.toFile().setExecutable(true);
            String control = "Package: " + slug + "\n"
                    + "Version: " + ir.getVersion() + "\n"
                    + "Section: utils\n"
                    + "Priority: optional\n"
                    + "Architecture: amd64\n"
                    + "Maintainer: Aloft Compiler <dev@aloft.dev>\n"
                    + "Description: " + ir.getDisplayName() + " (Native Rust Aloft Application)\n";
            Files.writeString(stage.resolve("DEBIAN/control"), control, StandardCharsets.UTF_8);
            Path outDir = nativeDir.resolve("target/installers/linux");
            Files.createDirectories(outDir);
            Path debFile = outDir.resolve(slug + "_" + ir.getVersion() + "_amd64.deb");
            int code = runProcess(nativeDir, List.of("dpkg-deb", "--build", stage.toAbsolutePath().toString(), debFile.toAbsolutePath().toString()), Map.of());
            return (code == 0 && Files.exists(debFile)) ? debFile : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String resolveCargoBinary() {
        if (commandExists("cargo")) return "cargo";
        Path homeCargo = Path.of(System.getProperty("user.home", "/root"), ".cargo/bin/cargo");
        if (Files.isExecutable(homeCargo)) return homeCargo.toAbsolutePath().toString();
        return null;
    }

    private static Path locateSharedRustTargetDir() {
        for (Path p : List.of(Path.of("aloft-native-rs/target"), Path.of("../aloft-native-rs/target"))) {
            if (Files.isDirectory(p.getParent())) return p.toAbsolutePath().normalize();
        }
        return null;
    }

    private static String compileAndPackageJar(
            Path srcRoot,
            Path resourcesRoot,
            Path jarOut,
            String mainClass
    ) throws IOException {
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        if (javac == null) return "JDK javac compiler unavailable on this runtime";

        List<File> javaFiles = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(srcRoot)) {
            walk.filter(p -> p.toString().endsWith(".java")).map(Path::toFile).forEach(javaFiles::add);
        }
        if (javaFiles.isEmpty()) return "No Java files found in " + srcRoot;

        Path classesDir = jarOut.getParent().resolve("classes");
        Files.createDirectories(classesDir);

        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fm = javac.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromFiles(javaFiles);
            List<String> opts = List.of("-d", classesDir.toString(), "-cp", System.getProperty("java.class.path"));
            boolean ok = Boolean.TRUE.equals(javac.getTask(null, fm, diagnostics, opts, null, units).call());
            if (!ok) {
                StringBuilder sb = new StringBuilder();
                for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) sb.append(d).append("\n");
                return sb.toString();
            }
        }

        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, mainClass);

        Files.createDirectories(jarOut.getParent());
        try (JarOutputStream jos = new JarOutputStream(new FileOutputStream(jarOut.toFile()), manifest)) {
            addDirectoryToJar(classesDir, jos);
            if (resourcesRoot != null && Files.isDirectory(resourcesRoot)) {
                addDirectoryToJar(resourcesRoot, jos);
            }
        }
        return null;
    }

    private static void addDirectoryToJar(Path rootDir, JarOutputStream jos) throws IOException {
        try (Stream<Path> walk = Files.walk(rootDir)) {
            for (Path p : walk.filter(Files::isRegularFile).toList()) {
                String entryName = rootDir.relativize(p).toString().replace('\\', '/');
                jos.putNextEntry(new JarEntry(entryName));
                Files.copy(p, jos);
                jos.closeEntry();
            }
        }
    }

    private static boolean commandExists(String cmd) {
        try {
            Process p = new ProcessBuilder("sh", "-c", "command -v " + cmd + " >/dev/null 2>&1").start();
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static int runProcess(Path workDir, List<String> cmd, Map<String, String> extraEnv) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(workDir.toFile());
        pb.environment().putAll(extraEnv);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        try (var in = p.getInputStream()) {
            in.readAllBytes();
        }
        return p.waitFor();
    }
}
