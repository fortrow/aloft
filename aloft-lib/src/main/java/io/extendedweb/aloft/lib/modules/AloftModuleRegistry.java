package io.extendedweb.aloft.lib.modules;

import io.extendedweb.aloft.lib.StyleModule;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runtime registry aggregating all capabilities registered by loaded {@link AloftModule} instances
 * and pure-{@code .aloft} community packages.
 */
public class AloftModuleRegistry {

    private final List<LoadedModule> loadedModules = new ArrayList<>();
    private final Map<String, LoadedModule> byId = new LinkedHashMap<>();
    private final Map<String, AloftModuleClass> classesByName = new LinkedHashMap<>();
    private final Map<String, AloftModuleMiddleware> middlewareByName = new LinkedHashMap<>();
    private final List<AloftModuleMiddleware> globalMiddleware = new ArrayList<>();
    private final List<AloftClientAsset> clientAssets = new ArrayList<>();
    private final Map<String, AloftTransport> transportsByProtocol = new LinkedHashMap<>();
    private final Map<String, AloftPlatformBridge> bridgesByCapability = new LinkedHashMap<>();
    private final Map<String, AloftModuleContext> bridgeContexts = new LinkedHashMap<>();
    private final List<RegisteredRoute> moduleRoutes = new ArrayList<>();
    private final List<AloftSourceBundle> aloftSources = new ArrayList<>();
    private final Map<Class<?>, Object> sharedServices = new ConcurrentHashMap<>();
    private StyleModule customStyleModule;

    public record RegisteredRoute(AloftModuleRoute route, AloftModuleContext context, String moduleId) {}

    public synchronized void register(AloftModule module,
                                      AloftModuleMetadata metadata,
                                      AloftModuleContext context,
                                      List<AloftSourceBundle> discoveredSources) {
        Objects.requireNonNull(metadata, "metadata");
        String id = metadata.getId();
        if (byId.containsKey(id)) {
            throw new IllegalStateException("Duplicate Aloft module id: " + id);
        }

        LoadedModule entry = new LoadedModule(metadata, module, context);
        loadedModules.add(entry);
        byId.put(id, entry);

        if (discoveredSources != null) {
            aloftSources.addAll(discoveredSources);
        }
        if (module == null) {
            // Pure .aloft community package (no Java entrypoint)
            return;
        }

        module.onLoad(context);

        for (AloftModuleClass cls : safeList(module.getClasses())) {
            registerClass(cls);
        }
        for (AloftModuleMiddleware mw : safeList(module.getMiddleware())) {
            if (mw == null || mw.getName() == null || mw.getName().isBlank()) continue;
            middlewareByName.put(mw.getName(), mw);
            if (mw.isGlobal()) {
                globalMiddleware.add(mw);
            }
        }
        globalMiddleware.sort(Comparator.comparingInt(AloftModuleMiddleware::getOrder));

        for (AloftClientAsset asset : safeList(module.getClientAssets(context))) {
            if (asset != null) clientAssets.add(asset);
        }

        for (AloftTransport transport : safeList(module.getTransports())) {
            if (transport == null || transport.getProtocolId() == null) continue;
            transportsByProtocol.put(transport.getProtocolId(), transport);
            AloftClientAsset adapter = transport.getClientAdapter(context);
            if (adapter != null) clientAssets.add(adapter);
        }

        for (AloftPlatformBridge bridge : safeList(module.getPlatformBridges())) {
            if (bridge == null || bridge.getCapabilityId() == null) continue;
            bridgesByCapability.put(bridge.getCapabilityId(), bridge);
            bridgeContexts.put(bridge.getCapabilityId(), context);
            AloftClientAsset webAsset = bridge.getWebBridgeAsset(context);
            if (webAsset != null) clientAssets.add(webAsset);
            AloftModuleClass companionClass = bridge.getAloftClass();
            if (companionClass != null) {
                registerClass(companionClass);
            } else if (!bridge.getActions().isEmpty()) {
                registerClass(bridge.createDynamicAloftClass(context));
            }
        }

        for (AloftModuleRoute route : safeList(module.getRoutes(context))) {
            if (route != null) moduleRoutes.add(new RegisteredRoute(route, context, id));
        }

        StyleModule style = module.getStyleModule();
        if (style != null) {
            this.customStyleModule = style;
        }

        for (AloftSourceBundle src : safeList(module.getAloftSources())) {
            if (src != null) aloftSources.add(src);
        }

        clientAssets.sort(Comparator.comparingInt(AloftClientAsset::getOrder));
    }

    private void registerClass(AloftModuleClass cls) {
        if (cls == null || cls.getName() == null || cls.getName().isBlank()) return;
        classesByName.put(cls.getName(), cls);
        if (cls.getNamespace() != null && !cls.getNamespace().isBlank()) {
            classesByName.put(cls.getNamespace() + "." + cls.getName(), cls);
        }
    }

    public synchronized void startAll() {
        for (LoadedModule entry : loadedModules) {
            if (entry.module() != null) {
                entry.module().onStart(entry.context());
                for (AloftTransport t : safeList(entry.module().getTransports())) {
                    if (t != null) t.onMount(entry.context());
                }
            }
        }
    }

    public synchronized void stopAll() {
        ListIterator<LoadedModule> it = loadedModules.listIterator(loadedModules.size());
        while (it.hasPrevious()) {
            LoadedModule entry = it.previous();
            if (entry.module() != null) {
                try { entry.module().onStop(); } catch (Exception ignored) {}
            }
        }
    }

    public Map<Class<?>, Object> getSharedServices() { return sharedServices; }
    public List<LoadedModule> getLoadedModules() { return Collections.unmodifiableList(loadedModules); }
    public Optional<LoadedModule> findModule(String id) { return Optional.ofNullable(byId.get(id)); }
    public Optional<AloftModuleClass> findClass(String name) { return Optional.ofNullable(classesByName.get(name)); }
    public Map<String, AloftModuleClass> getClasses() { return Collections.unmodifiableMap(classesByName); }
    public Optional<AloftModuleMiddleware> findMiddleware(String name) { return Optional.ofNullable(middlewareByName.get(name)); }
    public List<AloftModuleMiddleware> getGlobalMiddleware() { return Collections.unmodifiableList(globalMiddleware); }
    public List<AloftClientAsset> getClientAssets() { return Collections.unmodifiableList(clientAssets); }
    public List<AloftClientAsset> getClientAssetsForRoute(String route) {
        List<AloftClientAsset> out = new ArrayList<>();
        for (AloftClientAsset a : clientAssets) {
            if (a.appliesToRoute(route)) out.add(a);
        }
        return Collections.unmodifiableList(out);
    }
    public Optional<AloftTransport> findTransport(String protocolId) { return Optional.ofNullable(transportsByProtocol.get(protocolId)); }
    public Collection<AloftTransport> getTransports() { return Collections.unmodifiableCollection(transportsByProtocol.values()); }
    public Optional<AloftPlatformBridge> findPlatformBridge(String capabilityId) { return Optional.ofNullable(bridgesByCapability.get(capabilityId)); }
    public Collection<AloftPlatformBridge> getPlatformBridges() { return Collections.unmodifiableCollection(bridgesByCapability.values()); }
    public AloftModuleContext getBridgeContext(String capabilityId) { return bridgeContexts.get(capabilityId); }
    public List<RegisteredRoute> getModuleRoutes() { return Collections.unmodifiableList(moduleRoutes); }
    public List<Map<String, Object>> describeCapabilities() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AloftPlatformBridge b : bridgesByCapability.values()) {
            out.add(b.describe());
        }
        return Collections.unmodifiableList(out);
    }
    public List<AloftSourceBundle> getAllAloftSources() { return Collections.unmodifiableList(aloftSources); }
    public Optional<StyleModule> getCustomStyleModule() { return Optional.ofNullable(customStyleModule); }

    /**
     * Collects all capability permissions required across all registered {@link AloftPlatformBridge}s
     * for a given build target (e.g. Android manifest permissions or iOS Info.plist keys).
     */
    public List<AloftCapabilityPermission> getRequiredPermissions(AloftPlatformTarget target) {
        Map<String, AloftCapabilityPermission> dedup = new LinkedHashMap<>();
        for (AloftPlatformBridge bridge : bridgesByCapability.values()) {
            if (target != null && !bridge.getSupportedTargets().contains(target)) continue;
            for (AloftCapabilityPermission perm : safeList(bridge.getRequiredPermissions())) {
                if (perm != null) dedup.putIfAbsent(perm.getId(), perm);
            }
        }
        return Collections.unmodifiableList(new ArrayList<>(dedup.values()));
    }

    private static <T> List<T> safeList(List<T> in) {
        return in == null ? Collections.emptyList() : in;
    }

    public record LoadedModule(
            AloftModuleMetadata metadata,
            AloftModule module,
            AloftModuleContext context
    ) {
        public boolean isPureAloft() {
            return module == null;
        }
    }
}
