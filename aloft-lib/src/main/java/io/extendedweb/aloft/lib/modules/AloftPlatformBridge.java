package io.extendedweb.aloft.lib.modules;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Base class for native / hardware / OS capability bridges supplied by an {@link AloftModule}
 * — such as Bluetooth, Camera, Biometrics, NFC, Geolocation, Push Notifications, or Filesystem access.
 *
 * <p>A single {@code AloftPlatformBridge} can declare:
 * <ul>
 *   <li>Which {@link AloftPlatformTarget} runtimes it supports (Web, Desktop, Android, iOS, Server).</li>
 *   <li>Required OS/browser {@link AloftCapabilityPermission} entries (automatically merged into Android/iOS manifests).</li>
 *   <li>An optional browser JS bridge ({@link #getWebBridgeAsset(AloftModuleContext)}) exposing Web APIs like
 *       {@code navigator.bluetooth} or {@code navigator.mediaDevices.getUserMedia}.</li>
 *   <li>Optional native bridge snippets / descriptors for Desktop (Rust), Android (Kotlin), and iOS (Swift).</li>
 *   <li>Server/JVM fallback or companion actions callable from {@code .aloft} code via {@link #invokeAction(String, Map)}.</li>
 * </ul>
 */
public abstract class AloftPlatformBridge {

    /**
     * Unique capability identifier exposed to {@code .aloft} &amp; client bridges
     * (e.g., {@code "bluetooth"}, {@code "camera"}, {@code "biometrics"}).
     */
    public abstract String getCapabilityId();

    /**
     * Platforms supported by this bridge. Defaults to Web, Desktop, Android, and iOS.
     */
    public Set<AloftPlatformTarget> getSupportedTargets() {
        return EnumSet.of(
                AloftPlatformTarget.WEB,
                AloftPlatformTarget.DESKTOP,
                AloftPlatformTarget.ANDROID,
                AloftPlatformTarget.IOS
        );
    }

    /**
     * OS / browser permissions required to use this capability.
     */
    public List<AloftCapabilityPermission> getRequiredPermissions() {
        return Collections.emptyList();
    }

    /**
     * Optional dynamic or static JS bridge mounted on the web target (e.g. {@code window.Aloft.native.bluetooth}).
     */
    public AloftClientAsset getWebBridgeAsset(AloftModuleContext context) {
        return null;
    }

    /**
     * Optional native code / FFI descriptor for non-web targets (e.g., Rust crate dependency, Kotlin class, Swift plugin).
     */
    public Map<AloftPlatformTarget, String> getNativePluginDescriptors() {
        return Collections.emptyMap();
    }

    /**
     * Optional companion {@link AloftModuleClass} so {@code .aloft} code can call e.g. {@code Camera.capture()}.
     */
    public AloftModuleClass getAloftClass() {
        return null;
    }

    /**
     * Invokes a named bridge action when executed on the JVM / server runtime or in tests.
     */
    public Object invokeAction(String action, Map<String, Object> params) throws Exception {
        throw new UnsupportedOperationException(
                "Action '" + action + "' is not supported on JVM for capability '" + getCapabilityId() + "'");
    }
}
