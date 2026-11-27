package io.extendedweb.aloft.lib.modules;

import io.extendedweb.aloft.lib.application.config.AppConfig;

import java.nio.file.Path;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Runtime context passed to {@link AloftModule#onLoad(AloftModuleContext)} and {@link AloftModule#onStart(AloftModuleContext)}.
 * Provides access to project configuration, per-module settings from {@code settings.json}, shared inter-module
 * services, and structured logging.
 */
public class AloftModuleContext {

    private final AppConfig appConfig;
    private final Path projectRoot;
    private final Map<String, Object> moduleConfig;
    private final Map<Class<?>, Object> sharedServices;
    private final Consumer<String> logger;

    public AloftModuleContext(AppConfig appConfig,
                              Path projectRoot,
                              Map<String, Object> moduleConfig,
                              Map<Class<?>, Object> sharedServices,
                              Consumer<String> logger) {
        this.appConfig = appConfig;
        this.projectRoot = projectRoot;
        this.moduleConfig = moduleConfig == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(moduleConfig);
        this.sharedServices = sharedServices != null ? sharedServices : new ConcurrentHashMap<>();
        this.logger = logger != null ? logger : System.out::println;
    }

    public AppConfig getAppConfig() { return appConfig; }
    public Path getProjectRoot() { return projectRoot; }
    public Map<String, Object> getConfig() { return moduleConfig; }

    public String getConfigString(String key, String defaultValue) {
        Object val = moduleConfig.get(key);
        return val == null ? defaultValue : val.toString();
    }

    public boolean getConfigBoolean(String key, boolean defaultValue) {
        Object val = moduleConfig.get(key);
        if (val instanceof Boolean b) return b;
        if (val instanceof String s) return Boolean.parseBoolean(s);
        return defaultValue;
    }

    public int getConfigInt(String key, int defaultValue) {
        Object val = moduleConfig.get(key);
        if (val instanceof Number n) return n.intValue();
        if (val instanceof String s) {
            try { return Integer.parseInt(s.trim()); } catch (NumberFormatException ignored) {}
        }
        return defaultValue;
    }

    /**
     * Registers a service instance so other modules or runtime subsystems can resolve it by type.
     */
    public <T> void registerService(Class<T> serviceType, T instance) {
        if (serviceType != null && instance != null) {
            sharedServices.put(serviceType, instance);
        }
    }

    /**
     * Looks up a shared service registered by Aloft or another module.
     */
    public <T> Optional<T> getService(Class<T> serviceType) {
        Object found = sharedServices.get(serviceType);
        if (serviceType != null && serviceType.isInstance(found)) {
            return Optional.of(serviceType.cast(found));
        }
        return Optional.empty();
    }

    public void log(String message) {
        logger.accept(message);
    }
}
