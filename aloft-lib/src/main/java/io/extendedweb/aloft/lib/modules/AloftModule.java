package io.extendedweb.aloft.lib.modules;

import io.extendedweb.aloft.lib.StyleModule;

import java.util.Collections;
import java.util.List;

/**
 * Primary extension entrypoint for Java-backed Aloft add-on modules.
 *
 * <p>To create an Aloft module in Java:
 * <ol>
 *   <li>Extend {@code AloftModule} and override {@link #getMetadata()} plus whichever capability hooks you need.</li>
 *   <li>Register the subclass in {@code META-INF/services/io.extendedweb.aloft.lib.modules.AloftModule}
 *       (for automatic {@link java.util.ServiceLoader} discovery) or declare {@code "entryClass"} in
 *       {@code aloft-module.json}.</li>
 *   <li>Optionally bundle community {@code .aloft} files (components, elements, classes, models, themes)
 *       under {@code aloft/} in your JAR or package directory, or return them from {@link #getAloftSources()}.</li>
 * </ol>
 *
 * <p>Every capability hook defaults to empty, so a middleware-only, WebSocket-only, hardware-bridge-only,
 * or pure {@code .aloft} hybrid module only overrides the methods it uses.
 */
public abstract class AloftModule {

    private AloftModuleContext context;

    /**
     * Module manifest (id, version, description, supported platforms, dependencies).
     */
    public abstract AloftModuleMetadata getMetadata();

    /**
     * Called once after the module is discovered and before routes/compiler initialize.
     */
    public void onLoad(AloftModuleContext context) {
        this.context = context;
        initialize(new String[0]);
    }

    /**
     * Called when the Aloft HTTP server / runtime starts serving traffic.
     */
    public void onStart(AloftModuleContext context) {
        this.context = context;
    }

    /**
     * Called on graceful server shutdown.
     */
    public void onStop() {
    }

    /**
     * Returns the current {@link AloftModuleContext} once loaded.
     */
    public AloftModuleContext getContext() {
        return context;
    }

    /**
     * Java-backed classes callable directly from {@code .aloft} source code.
     */
    public List<AloftModuleClass> getClasses() {
        AloftModuleClass[] legacy = getModuleClasses();
        return (legacy == null || legacy.length == 0) ? Collections.emptyList() : List.of(legacy);
    }

    /**
     * Custom route / API / {@code /state} middleware contributed by this module (usable via {@code through <name>}).
     */
    public List<AloftModuleMiddleware> getMiddleware() {
        return Collections.emptyList();
    }

    /**
     * Dynamic or static client-side JavaScript &amp; CSS assets injected into web pages or the SPA client bundle.
     */
    public List<AloftClientAsset> getClientAssets(AloftModuleContext context) {
        return Collections.emptyList();
    }

    /**
     * Custom communication transports (WebSockets, SSE, encrypted API envelopes, custom RPC channels).
     */
    public List<AloftTransport> getTransports() {
        return Collections.emptyList();
    }

    /**
     * Platform / hardware integrations (Bluetooth, Camera, App Links, Biometrics, NFC, Geolocation, Filesystem, etc.).
     */
    public List<AloftPlatformBridge> getPlatformBridges() {
        return Collections.emptyList();
    }

    /**
     * Optional dynamic HTTP endpoints contributed by this module (for example
     * {@code /.well-known/apple-app-site-association} and {@code /.well-known/assetlinks.json} for App Links).
     */
    public List<AloftModuleRoute> getRoutes(AloftModuleContext context) {
        return Collections.emptyList();
    }

    /**
     * Optional custom {@link StyleModule} (CSS framework adapter) supplied by this module.
     */
    public StyleModule getStyleModule() {
        return null;
    }

    /**
     * Optional {@code .aloft} source files bundled programmatically by this module (in addition to any
     * {@code .aloft} files discovered automatically under the package's {@code aloft/} folder or JAR resources).
     */
    public List<AloftSourceBundle> getAloftSources() {
        return Collections.emptyList();
    }

    // ---- Legacy compatibility hooks (non-abstract defaults so new modules don't have to implement them) ----

    protected AloftModuleClass[] getModuleClasses() {
        return new AloftModuleClass[0];
    }

    protected void initialize(String[] args) {
    }

    public Object invoke(AloftModuleClass moduleClass, String function, Object... args) throws Exception {
        if (moduleClass == null) throw new IllegalArgumentException("moduleClass is required");
        return moduleClass.invoke(function, args);
    }
}
