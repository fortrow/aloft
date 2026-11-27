package io.extendedweb.aloft.lib.modules;

import io.extendedweb.aloft.lib.application.config.AppConfig;
import io.extendedweb.aloft.lib.application.config.Module;
import io.extendedweb.aloft.lib.application.config.ModuleList;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

/**
 * Discovers and loads Aloft modules from:
 * <ol>
 *   <li>Classpath {@link ServiceLoader} ({@code META-INF/services/io.extendedweb.aloft.lib.modules.AloftModule})</li>
 *   <li>External JAR packages (containing Java {@link AloftModule} classes, {@code aloft-module.json}, and/or bundled {@code aloft/*.aloft} files)</li>
 *   <li>Local / installed package directories under {@code aloft_modules/} (supporting pure-{@code .aloft} community packages as well as hybrid JAR + {@code .aloft} modules)</li>
 * </ol>
 */
public class AloftModuleLoader {

    public static final String MANIFEST_FILE = "aloft-module.json";

    private final List<URLClassLoader> ownedClassLoaders = new ArrayList<>();

    /**
     * Loads all modules configured in {@link AppConfig} plus any classpath SPI modules.
     */
    public AloftModuleRegistry loadAll(AppConfig appConfig, Path projectRoot) throws IOException {
        AloftModuleRegistry registry = new AloftModuleRegistry();
        Path root = projectRoot != null ? projectRoot : Paths.get(System.getProperty("user.dir"));
        ModuleList moduleList = (appConfig != null && appConfig.getModules() != null)
                ? appConfig.getModules()
                : new ModuleList();

        // 1. Load configured modules from settings.json
        for (Module modCfg : moduleList.getEnabledModules()) {
            loadConfiguredModule(modCfg, appConfig, root, moduleList.getModulesDir(), registry);
        }

        // 2. Discover classpath SPI modules (skipping any already loaded by id)
        loadFromServiceLoader(Thread.currentThread().getContextClassLoader(), appConfig, root, moduleList, registry);

        // 3. Auto-discover any unpacked packages in aloft_modules/ if not explicitly listed
        Path modulesDir = root.resolve(moduleList.getModulesDir());
        if (Files.isDirectory(modulesDir)) {
            discoverModulesDirectory(modulesDir, appConfig, root, moduleList, registry);
        }

        return registry;
    }

    /**
     * Loads a single unpacked module directory (pure {@code .aloft} or hybrid JAR + {@code .aloft}).
     */
    public void loadFromDirectory(Path moduleDir,
                                  AppConfig appConfig,
                                  Path projectRoot,
                                  Map<String, Object> moduleConfig,
                                  AloftModuleRegistry registry) throws IOException {
        if (moduleDir == null || !Files.isDirectory(moduleDir)) {
            throw new IOException("Module directory not found: " + moduleDir);
        }

        Path manifestPath = moduleDir.resolve(MANIFEST_FILE);
        AloftModuleMetadata metadata = Files.isRegularFile(manifestPath)
                ? AloftModuleMetadata.fromJsonFile(manifestPath)
                : AloftModuleMetadata.builder(moduleDir.getFileName().toString(), "0.1.0").build();

        if (registry.findModule(metadata.getId()).isPresent()) return;

        // Collect bundled .aloft sources under <aloftRoot> (default "aloft/") or package root
        List<AloftSourceBundle> sources = collectDirectoryAloftSources(moduleDir, metadata);

        // Check if directory ships one or more JARs (e.g., *.jar, lib/*.jar, or target/*.jar)
        List<Path> jars = findJarsInDirectory(moduleDir);
        AloftModule javaModule = null;
        if (!jars.isEmpty()) {
            javaModule = loadModuleInstanceFromJars(jars, metadata.getEntryClass());
        } else if (metadata.getEntryClass() != null && !metadata.getEntryClass().isBlank()) {
            try {
                javaModule = instantiateModuleClass(metadata.getEntryClass(), Thread.currentThread().getContextClassLoader());
            } catch (IOException ignored) {
                // Hybrid/Java module whose JAR has not been built yet — still expose its .aloft sources & metadata
            }
        }

        AloftModuleContext ctx = new AloftModuleContext(
                appConfig, projectRoot, moduleConfig, registry.getSharedServices(), null);
        AloftModuleMetadata effectiveMeta = (javaModule != null && javaModule.getMetadata() != null)
                ? javaModule.getMetadata()
                : metadata;
        registry.register(javaModule, effectiveMeta, ctx, sources);
    }

    /**
     * Loads a single JAR module (reads {@code aloft-module.json}, discovers {@link AloftModule} via
     * {@link ServiceLoader} or {@code entryClass}, and extracts any bundled {@code aloft/*.aloft} files).
     */
    public void loadFromJar(Path jarPath,
                            AppConfig appConfig,
                            Path projectRoot,
                            Map<String, Object> moduleConfig,
                            AloftModuleRegistry registry) throws IOException {
        if (jarPath == null || !Files.isRegularFile(jarPath)) {
            throw new IOException("Module JAR not found: " + jarPath);
        }

        AloftModuleMetadata manifestMeta = null;
        List<AloftSourceBundle> jarSources = new ArrayList<>();

        try (JarFile jar = new JarFile(jarPath.toFile())) {
            JarEntry manifestEntry = jar.getJarEntry(MANIFEST_FILE);
            if (manifestEntry == null) manifestEntry = jar.getJarEntry("META-INF/" + MANIFEST_FILE);
            if (manifestEntry != null) {
                try (InputStream in = jar.getInputStream(manifestEntry)) {
                    manifestMeta = AloftModuleMetadata.fromJsonStream(in);
                }
            }
            String tempId = manifestMeta != null ? manifestMeta.getId() : stripJarExt(jarPath.getFileName().toString());
            String aloftPrefix = (manifestMeta != null ? manifestMeta.getAloftRoot() : "aloft");
            if (!aloftPrefix.endsWith("/")) aloftPrefix += "/";

            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                if (name.endsWith(".aloft") && (name.startsWith(aloftPrefix) || !name.contains("/"))) {
                    try (InputStream in = jar.getInputStream(entry)) {
                        String src = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        jarSources.add(new AloftSourceBundle(tempId, name, src));
                    }
                }
            }
        }

        String entryClass = manifestMeta != null ? manifestMeta.getEntryClass() : null;
        AloftModule instance = loadModuleInstanceFromJars(List.of(jarPath), entryClass);
        AloftModuleMetadata effectiveMeta = (instance != null && instance.getMetadata() != null)
                ? instance.getMetadata()
                : (manifestMeta != null ? manifestMeta : AloftModuleMetadata.builder(stripJarExt(jarPath.getFileName().toString()), "0.1.0").build());

        if (registry.findModule(effectiveMeta.getId()).isPresent()) return;

        AloftModuleContext ctx = new AloftModuleContext(
                appConfig, projectRoot, moduleConfig, registry.getSharedServices(), null);
        registry.register(instance, effectiveMeta, ctx, jarSources);
    }

    /**
     * Registers a Java {@link AloftModule} instance directly (ideal for unit tests or embedded server apps).
     */
    public void registerInstance(AloftModule module,
                                 AppConfig appConfig,
                                 Path projectRoot,
                                 Map<String, Object> moduleConfig,
                                 AloftModuleRegistry registry) {
        Objects.requireNonNull(module, "module");
        AloftModuleMetadata meta = Objects.requireNonNull(module.getMetadata(), "module.getMetadata()");
        if (registry.findModule(meta.getId()).isPresent()) return;
        AloftModuleContext ctx = new AloftModuleContext(
                appConfig, projectRoot, moduleConfig, registry.getSharedServices(), null);
        registry.register(module, meta, ctx, Collections.emptyList());
    }

    public void close() {
        for (URLClassLoader cl : ownedClassLoaders) {
            try { cl.close(); } catch (IOException ignored) {}
        }
        ownedClassLoaders.clear();
    }

    private void loadConfiguredModule(Module modCfg,
                                      AppConfig appConfig,
                                      Path projectRoot,
                                      String modulesDirName,
                                      AloftModuleRegistry registry) throws IOException {
        if (modCfg.getJar() != null && !modCfg.getJar().isBlank()) {
            Path jarPath = projectRoot.resolve(modCfg.getJar()).normalize();
            loadFromJar(jarPath, appConfig, projectRoot, modCfg.getConfig(), registry);
            return;
        }
        if (modCfg.getPath() != null && !modCfg.getPath().isBlank()) {
            Path dirPath = projectRoot.resolve(modCfg.getPath()).normalize();
            loadFromDirectory(dirPath, appConfig, projectRoot, modCfg.getConfig(), registry);
            return;
        }
        if (modCfg.getEntryClass() != null && !modCfg.getEntryClass().isBlank()) {
            AloftModule mod = instantiateModuleClass(modCfg.getEntryClass(), Thread.currentThread().getContextClassLoader());
            registerInstance(mod, appConfig, projectRoot, modCfg.getConfig(), registry);
            return;
        }
        // Registry package installed under aloft_modules/<id> (supports scoped @scope/pkg)
        Path installedDir = projectRoot.resolve(modulesDirName).resolve(modCfg.getId()).normalize();
        if (Files.isDirectory(installedDir)) {
            loadFromDirectory(installedDir, appConfig, projectRoot, modCfg.getConfig(), registry);
        }
    }

    private void loadFromServiceLoader(ClassLoader cl,
                                       AppConfig appConfig,
                                       Path projectRoot,
                                       ModuleList moduleList,
                                       AloftModuleRegistry registry) {
        ServiceLoader<AloftModule> loader = ServiceLoader.load(AloftModule.class, cl);
        for (AloftModule mod : loader) {
            AloftModuleMetadata meta = mod.getMetadata();
            if (meta == null || registry.findModule(meta.getId()).isPresent()) continue;
            Map<String, Object> cfg = moduleList.findById(meta.getId())
                    .map(Module::getConfig)
                    .orElse(Collections.emptyMap());
            boolean enabled = moduleList.findById(meta.getId()).map(Module::isEnabled).orElse(true);
            if (!enabled) continue;
            AloftModuleContext ctx = new AloftModuleContext(
                    appConfig, projectRoot, cfg, registry.getSharedServices(), null);
            registry.register(mod, meta, ctx, Collections.emptyList());
        }
    }

    private void discoverModulesDirectory(Path modulesDir,
                                          AppConfig appConfig,
                                          Path projectRoot,
                                          ModuleList moduleList,
                                          AloftModuleRegistry registry) throws IOException {
        try (Stream<Path> entries = Files.list(modulesDir)) {
            List<Path> list = entries.sorted().toList();
            for (Path entry : list) {
                if (Files.isRegularFile(entry) && entry.getFileName().toString().endsWith(".jar")) {
                    loadFromJar(entry, appConfig, projectRoot, Collections.emptyMap(), registry);
                } else if (Files.isDirectory(entry)) {
                    String name = entry.getFileName().toString();
                    if (name.startsWith("@")) {
                        // Scoped packages: aloft_modules/@extendedweb/<pkg>
                        try (Stream<Path> scoped = Files.list(entry)) {
                            for (Path pkgDir : scoped.sorted().toList()) {
                                if (Files.isDirectory(pkgDir)) {
                                    String fullId = name + "/" + pkgDir.getFileName().toString();
                                    Map<String, Object> cfg = moduleList.findById(fullId).map(Module::getConfig).orElse(Collections.emptyMap());
                                    loadFromDirectory(pkgDir, appConfig, projectRoot, cfg, registry);
                                }
                            }
                        }
                    } else if (Files.isRegularFile(entry.resolve(MANIFEST_FILE)) || hasAloftFiles(entry)) {
                        Map<String, Object> cfg = moduleList.findById(name).map(Module::getConfig).orElse(Collections.emptyMap());
                        loadFromDirectory(entry, appConfig, projectRoot, cfg, registry);
                    }
                }
            }
        }
    }

    private AloftModule loadModuleInstanceFromJars(List<Path> jars, String explicitEntryClass) throws IOException {
        URL[] urls = new URL[jars.size()];
        for (int i = 0; i < jars.size(); i++) {
            urls[i] = jars.get(i).toUri().toURL();
        }
        URLClassLoader cl = new URLClassLoader(urls, AloftModule.class.getClassLoader());
        ownedClassLoaders.add(cl);

        if (explicitEntryClass != null && !explicitEntryClass.isBlank()) {
            return instantiateModuleClass(explicitEntryClass, cl);
        }
        ServiceLoader<AloftModule> sl = ServiceLoader.load(AloftModule.class, cl);
        for (AloftModule mod : sl) {
            return mod;
        }
        return null;
    }

    private AloftModule instantiateModuleClass(String className, ClassLoader cl) throws IOException {
        try {
            Class<?> raw = Class.forName(className, true, cl);
            if (!AloftModule.class.isAssignableFrom(raw)) {
                throw new IOException("Module entryClass does not extend AloftModule: " + className);
            }
            return (AloftModule) raw.getDeclaredConstructor().newInstance();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Failed to instantiate AloftModule '" + className + "': " + e.getMessage(), e);
        }
    }

    private List<AloftSourceBundle> collectDirectoryAloftSources(Path moduleDir, AloftModuleMetadata metadata) throws IOException {
        Path aloftDir = moduleDir.resolve(metadata.getAloftRoot());
        Path scanRoot = Files.isDirectory(aloftDir) ? aloftDir : moduleDir;
        List<AloftSourceBundle> out = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(scanRoot)) {
            List<Path> files = walk
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".aloft"))
                    .sorted()
                    .toList();
            for (Path file : files) {
                String rel = moduleDir.relativize(file).toString().replace('\\', '/');
                String src = Files.readString(file, StandardCharsets.UTF_8);
                out.add(new AloftSourceBundle(metadata.getId(), rel, src));
            }
        }
        return out;
    }

    private List<Path> findJarsInDirectory(Path dir) throws IOException {
        List<Path> jars = new ArrayList<>();
        try (Stream<Path> top = Files.list(dir)) {
            top.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".jar"))
                    .sorted()
                    .forEach(jars::add);
        }
        Path libDir = dir.resolve("lib");
        if (Files.isDirectory(libDir)) {
            try (Stream<Path> libs = Files.list(libDir)) {
                libs.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().endsWith(".jar"))
                        .sorted()
                        .forEach(jars::add);
            }
        }
        Path targetDir = dir.resolve("target");
        if (jars.isEmpty() && Files.isDirectory(targetDir)) {
            try (Stream<Path> targets = Files.list(targetDir)) {
                targets.filter(Files::isRegularFile)
                        .filter(p -> p.getFileName().toString().endsWith(".jar"))
                        .filter(p -> !p.getFileName().toString().startsWith("original-"))
                        .sorted()
                        .forEach(jars::add);
            }
        }
        return jars;
    }

    private boolean hasAloftFiles(Path dir) throws IOException {
        try (Stream<Path> walk = Files.walk(dir, 3)) {
            return walk.anyMatch(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".aloft"));
        }
    }

    private static String stripJarExt(String name) {
        return name.endsWith(".jar") ? name.substring(0, name.length() - 4) : name;
    }
}
