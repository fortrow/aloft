package io.extendedweb.aloft.lib.modules;

import java.util.*;

/**
 * Dynamic, multi-platform capability bridge supplied by an {@link AloftModule} — enabling Java
 * module developers to expose Browser (Web), Rust Desktop, Android, and iOS capabilities
 * (Camera, Bluetooth, App Links, Geolocation, Biometrics, Notifications, Clipboard, Share, NFC, etc.)
 * through one cohesive, dynamically-dispatched API.
 *
 * <p>Key dynamic features:
 * <ul>
 *   <li>Declare {@link #getActions()} once to automatically generate schema metadata (for A.IDE LSP &amp;
 *       capability introspection) AND an {@code .aloft}-callable {@link AloftModuleClass} (via
 *       {@link #createDynamicAloftClass(AloftModuleContext)}).</li>
 *   <li>Provide per-target dynamic bindings via {@link #getWebSpec(AloftModuleContext)},
 *       {@link #getRustSpec(AloftModuleContext)}, {@link #getAndroidSpec(AloftModuleContext)}, and
 *       {@link #getIosSpec(AloftModuleContext)} parameterized by the project's {@code settings.json} config.</li>
 *   <li>Supports live server→client invocation via a registered {@link RemoteCapabilityInvoker}
 *       (for example over {@code @extendedweb/websockets}) as well as local JVM execution via
 *       {@link #invokeAction(String, Map, AloftModuleContext)}.</li>
 * </ul>
 */
public abstract class AloftPlatformBridge {

    @FunctionalInterface
    public interface RemoteCapabilityInvoker {
        Object invokeOnClient(String capabilityId, String action, Map<String, Object> params) throws Exception;
    }

    /**
     * Unique capability identifier (e.g., {@code "camera"}, {@code "bluetooth"}, {@code "applinks"}).
     */
    public abstract String getCapabilityId();

    /**
     * PascalCase class name exposed to {@code .aloft} code (e.g. {@code "Camera"}, {@code "Bluetooth"}, {@code "AppLinks"}).
     * Defaults to capitalizing {@link #getCapabilityId()}.
     */
    public String getAloftClassName() {
        String id = getCapabilityId();
        if (id == null || id.isBlank()) return "Capability";
        StringBuilder sb = new StringBuilder();
        boolean up = true;
        for (char c : id.toCharArray()) {
            if (!Character.isLetterOrDigit(c)) {
                up = true;
            } else {
                sb.append(up ? Character.toUpperCase(c) : c);
                up = false;
            }
        }
        return sb.toString();
    }

    /**
     * Short description shown in capability introspection &amp; A.IDE autocomplete.
     */
    public String getDescription() {
        return "Platform capability '" + getCapabilityId() + "'";
    }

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
     * Declares all callable actions and event streams supported by this capability.
     */
    public List<AloftCapabilityAction> getActions() {
        return Collections.emptyList();
    }

    /**
     * OS / browser permissions required to use this capability.
     */
    public List<AloftCapabilityPermission> getRequiredPermissions() {
        return Collections.emptyList();
    }

    /**
     * Dynamic Browser / Web target specification (JS implementation, feature detection, Permissions-Policy).
     */
    public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
        return null;
    }

    /**
     * Dynamic Rust target specification (Rust module source, Cargo crate dependencies, feature flags).
     */
    public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
        return null;
    }

    /**
     * Dynamic Android target specification (permissions, hardware features, intent filters, Gradle deps, Java/JNI bridge).
     */
    public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
        return null;
    }

    /**
     * Dynamic iOS target specification (Info.plist keys, URL schemes, Universal Links associated domains, entitlements, Swift bridge).
     */
    public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
        return null;
    }

    /**
     * Builds the web client JS bundle asset automatically from {@link #getWebSpec(AloftModuleContext)}.
     * Subclasses may override directly for custom asset placement.
     */
    public AloftClientAsset getWebBridgeAsset(AloftModuleContext context) {
        AloftTargetSpecs.WebSpec spec = getWebSpec(context);
        if (spec == null || spec.getJsImplementation().isBlank()) return null;
        String capId = getCapabilityId();
        String detect = spec.getFeatureDetectExpression();
        String body = spec.getJsImplementation();
        return AloftClientAsset.bundleJs("aloft-cap-" + capId, 35, ctx -> """
                (function () {
                  if (typeof window === 'undefined' || !window.Aloft || !window.Aloft.capabilities) return;
                  var capImpl = (function (Aloft) {
                %s
                  })(window.Aloft);
                  if (capImpl && typeof capImpl === 'object') {
                    if (typeof capImpl.isAvailable !== 'function') {
                      capImpl.isAvailable = function () { try { return Boolean(%s); } catch (_) { return false; } };
                    }
                    window.Aloft.capabilities.register('%s', capImpl);
                  }
                })();
                """.formatted(body, detect, capId.replace("'", "\\'")));
    }

    /**
     * Optional native plugin descriptor map (legacy convenience; prefer typed target specs above).
     */
    public Map<AloftPlatformTarget, String> getNativePluginDescriptors() {
        return Collections.emptyMap();
    }

    /**
     * Optional custom {@link AloftModuleClass}. If {@code null} and {@link #getActions()} is non-empty,
     * {@link AloftModuleRegistry} automatically synthesizes a dynamic {@link AloftModuleClass} exposing
     * every declared action directly to {@code .aloft} code!
     */
    public AloftModuleClass getAloftClass() {
        return null;
    }

    /**
     * Context-aware JVM/server action invocation. Defaults to delegating to {@link #invokeAction(String, Map)}.
     */
    public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) throws Exception {
        // If a RemoteCapabilityInvoker (e.g., WebSocket client bridge) is registered in shared services,
        // subclasses may choose to use it or handle locally. Default falls back to legacy 2-arg method.
        return invokeAction(action, params);
    }

    /**
     * Invokes a named bridge action on the JVM / server runtime or in tests.
     */
    public Object invokeAction(String action, Map<String, Object> params) throws Exception {
        throw new UnsupportedOperationException(
                "Action '" + action + "' is not implemented on JVM for capability '" + getCapabilityId() + "'");
    }

    /**
     * Produces a JSON-serializable descriptor of this capability (id, targets, permissions, actions)
     * for runtime introspection, A.IDE LSP autocomplete, and cross-platform manifest generation.
     */
    public Map<String, Object> describe() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", getCapabilityId());
        out.put("className", getAloftClassName());
        out.put("description", getDescription());
        List<String> tList = new ArrayList<>();
        for (AloftPlatformTarget t : getSupportedTargets()) tList.add(t.getId());
        out.put("targets", tList);
        List<String> perms = new ArrayList<>();
        for (AloftCapabilityPermission p : getRequiredPermissions()) perms.add(p.getId());
        out.put("permissions", perms);
        List<Map<String, Object>> actList = new ArrayList<>();
        for (AloftCapabilityAction a : getActions()) actList.add(a.toSchemaMap());
        out.put("actions", actList);
        return out;
    }

    /**
     * Synthesizes a dynamic {@link AloftModuleClass} backed by this bridge's {@link #getActions()},
     * enabling {@code .aloft} code to call e.g. {@code Camera.capture({ quality: 0.9 })} or
     * {@code AppLinks.buildLink({ path: '/invite/123' })} with zero manual boilerplate.
     */
    public final AloftModuleClass createDynamicAloftClass(AloftModuleContext context) {
        AloftPlatformBridge self = this;
        return new AloftModuleClass() {
            @Override
            public String getName() {
                return self.getAloftClassName();
            }

            @Override
            public Map<String, ExportedMethodInfo> getExportedMethods() {
                Map<String, ExportedMethodInfo> out = new LinkedHashMap<>();
                out.put("describe", new ExportedMethodInfo("describe", "Inspect capability metadata and actions", true, "Map", List.of()));
                for (AloftCapabilityAction a : self.getActions()) {
                    List<String> pt = new ArrayList<>();
                    for (AloftCapabilityAction.ParamSpec p : a.getParams()) pt.add(p.type());
                    out.put(a.getName(), new ExportedMethodInfo(a.getName(), a.getDescription(), true, a.getReturnType(), pt));
                }
                return Collections.unmodifiableMap(out);
            }

            @Override
            @SuppressWarnings("unchecked")
            public Object invoke(String methodName, Object... args) throws Exception {
                if ("describe".equals(methodName)) {
                    return self.describe();
                }
                Map<String, Object> paramMap = new LinkedHashMap<>();
                if (args != null && args.length == 1 && args[0] instanceof Map<?, ?> m) {
                    for (Map.Entry<?, ?> e : m.entrySet()) {
                        paramMap.put(String.valueOf(e.getKey()), e.getValue());
                    }
                } else if (args != null && args.length > 0) {
                    // Bind positional args to declared ParamSpecs (and also store arg0, arg1...)
                    List<AloftCapabilityAction.ParamSpec> specs = List.of();
                    for (AloftCapabilityAction a : self.getActions()) {
                        if (a.getName().equals(methodName)) {
                            specs = a.getParams();
                            break;
                        }
                    }
                    for (int i = 0; i < args.length; i++) {
                        if (i < specs.size()) {
                            paramMap.put(specs.get(i).name(), args[i]);
                        }
                        paramMap.put("arg" + i, args[i]);
                    }
                }
                // Try local/context handler first; if unsupported on JVM and a RemoteCapabilityInvoker is available,
                // dispatch dynamically to the connected client (browser/mobile/desktop) over WebSocket!
                try {
                    return self.invokeAction(methodName, paramMap, context);
                } catch (UnsupportedOperationException uoe) {
                    if (context != null) {
                        Optional<RemoteCapabilityInvoker> remote = context.getService(RemoteCapabilityInvoker.class);
                        if (remote.isPresent()) {
                            return remote.get().invokeOnClient(self.getCapabilityId(), methodName, paramMap);
                        }
                    }
                    throw uoe;
                }
            }
        };
    }
}
