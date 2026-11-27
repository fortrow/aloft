package io.extendedweb.aloft.lib.modules;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.Function;

/**
 * Represents a client-side JavaScript or CSS asset contributed by an {@link AloftModule}.
 *
 * <p>Supports both static classpath assets (e.g., {@code /assets/my-module.js}) and <em>dynamic</em>
 * runtime-generated JavaScript (e.g., injecting WebSocket endpoints, public encryption keys, or
 * platform bridge bootstrap code tailored to the current {@link AloftModuleContext}).
 */
public final class AloftClientAsset {

    public enum AssetType {
        JAVASCRIPT("application/javascript; charset=utf-8"),
        ES_MODULE("application/javascript; charset=utf-8"),
        STYLESHEET("text/css; charset=utf-8");

        private final String mimeType;
        AssetType(String mimeType) { this.mimeType = mimeType; }
        public String getMimeType() { return mimeType; }
    }

    public enum Placement {
        HEAD,
        BODY_END,
        INLINE_BUNDLE
    }

    private final String id;
    private final String mountPath;
    private final AssetType type;
    private final Placement placement;
    private final int order;
    private final String routePrefix;
    private final Function<AloftModuleContext, String> contentSupplier;

    private AloftClientAsset(String id,
                             String mountPath,
                             AssetType type,
                             Placement placement,
                             int order,
                             String routePrefix,
                             Function<AloftModuleContext, String> contentSupplier) {
        this.id = Objects.requireNonNull(id, "asset id");
        this.mountPath = mountPath;
        this.type = Objects.requireNonNull(type, "asset type");
        this.placement = placement != null ? placement : Placement.BODY_END;
        this.order = order;
        this.routePrefix = routePrefix;
        this.contentSupplier = Objects.requireNonNull(contentSupplier, "contentSupplier");
    }

    public String getId() { return id; }
    public String getMountPath() { return mountPath; }
    public AssetType getType() { return type; }
    public Placement getPlacement() { return placement; }
    public int getOrder() { return order; }
    public String getRoutePrefix() { return routePrefix; }

    public boolean appliesToRoute(String route) {
        if (routePrefix == null || routePrefix.isBlank() || "*".equals(routePrefix)) return true;
        return route != null && route.startsWith(routePrefix);
    }

    public String render(AloftModuleContext context) {
        String content = contentSupplier.apply(context);
        return content != null ? content : "";
    }

    /**
     * Creates a dynamic JavaScript asset generated from module/app configuration at runtime.
     */
    public static AloftClientAsset dynamicJs(String id, Function<AloftModuleContext, String> generator) {
        return new AloftClientAsset(id, "/__aloft/modules/" + sanitize(id) + ".js",
                AssetType.JAVASCRIPT, Placement.BODY_END, 100, "*", generator);
    }

    /**
     * Creates an inline JavaScript snippet appended directly to {@code /js/client.js} (runs inside the SPA bundle).
     */
    public static AloftClientAsset bundleJs(String id, int order, Function<AloftModuleContext, String> generator) {
        return new AloftClientAsset(id, "/__aloft/modules/" + sanitize(id) + ".js",
                AssetType.JAVASCRIPT, Placement.INLINE_BUNDLE, order, "*", generator);
    }

    /**
     * Creates a static JavaScript asset loaded from a classpath resource inside the module JAR.
     */
    public static AloftClientAsset classpathJs(String id, Class<?> ownerClass, String resourcePath) {
        return new AloftClientAsset(id, "/__aloft/modules/" + sanitize(id) + ".js",
                AssetType.JAVASCRIPT, Placement.BODY_END, 100, "*", ctx -> readResource(ownerClass, resourcePath));
    }

    /**
     * Creates a CSS asset (static or dynamic) injected into {@code <head>}.
     */
    public static AloftClientAsset dynamicCss(String id, Function<AloftModuleContext, String> generator) {
        return new AloftClientAsset(id, "/__aloft/modules/" + sanitize(id) + ".css",
                AssetType.STYLESHEET, Placement.HEAD, 100, "*", generator);
    }

    public static AloftClientAsset classpathCss(String id, Class<?> ownerClass, String resourcePath) {
        return new AloftClientAsset(id, "/__aloft/modules/" + sanitize(id) + ".css",
                AssetType.STYLESHEET, Placement.HEAD, 100, "*", ctx -> readResource(ownerClass, resourcePath));
    }

    public AloftClientAsset forRoutePrefix(String prefix) {
        return new AloftClientAsset(id, mountPath, type, placement, order, prefix, contentSupplier);
    }

    public AloftClientAsset withOrder(int newOrder) {
        return new AloftClientAsset(id, mountPath, type, placement, newOrder, routePrefix, contentSupplier);
    }

    public AloftClientAsset withPlacement(Placement newPlacement) {
        return new AloftClientAsset(id, mountPath, type, newPlacement, order, routePrefix, contentSupplier);
    }

    private static String readResource(Class<?> owner, String path) {
        String normalized = path.startsWith("/") ? path : "/" + path;
        try (InputStream in = owner.getResourceAsStream(normalized)) {
            if (in == null) return "";
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static String sanitize(String id) {
        return id.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
