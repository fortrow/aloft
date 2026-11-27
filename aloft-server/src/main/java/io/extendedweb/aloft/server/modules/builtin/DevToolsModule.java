package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;
import io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * First-party Dev-Only Capability Simulator &amp; Live State Inspector ({@code @extendedweb/devtools}).
 *
 * <p>Solves the development edge case of testing hardware/OS capabilities (Camera, Bluetooth,
 * Geolocation, Biometrics, App Links) on desktop machines or CI without physical sensors:
 * <ul>
 *   <li>{@code GET /__aloft/devtools}: returns active mock overrides, registered capability schemas, and runtime metadata.</li>
 *   <li>{@code POST /__aloft/devtools/mock}: registers or clears a mock response for {@code capability.action}.</li>
 *   <li>Browser client exposes {@code Aloft.devtools.mock(cap, action, result)}, {@code clearMocks()},
 *       {@code simulateDeepLink(url)}, and {@code inspect()} (only active in dev/debug mode).</li>
 * </ul>
 */
public class DevToolsModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/devtools";

    private final Map<String, Object> serverMocks = new ConcurrentHashMap<>();

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft DevTools")
                .description("Dev-only hardware capability simulator, mock harness, and live state/session inspector")
                .author("ExtendedWeb")
                .keyword("devtools")
                .keyword("mocking")
                .keyword("inspector")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new DevToolsBridge(serverMocks));
    }

    @Override
    public List<AloftModuleRoute> getRoutes(AloftModuleContext context) {
        return List.of(
                AloftModuleRoute.get("/__aloft/devtools", (req, ctx) -> {
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("ok", true);
                    out.put("module", MODULE_ID);
                    out.put("mocks", new LinkedHashMap<>(serverMocks));
                    out.put("sessionId", req.sessionId());
                    out.put("userId", req.userId());
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(out));
                }),
                AloftModuleRoute.post("/__aloft/devtools/mock", (req, ctx) -> {
                    String raw = req.body() == null ? "" : new String(req.body(), StandardCharsets.UTF_8);
                    Object parsed = raw.isBlank() ? new JSONObject() : new JSONParser().parse(raw);
                    if (!(parsed instanceof JSONObject obj)) {
                        return AloftModuleRoute.RouteResponse.json(400, "{\"ok\":false,\"error\":\"Expected JSON object\"}");
                    }
                    if (Boolean.TRUE.equals(obj.get("clear"))) {
                        serverMocks.clear();
                        return AloftModuleRoute.RouteResponse.okJson("{\"ok\":true,\"cleared\":true}");
                    }
                    String cap = obj.get("capability") != null ? String.valueOf(obj.get("capability")).trim() : "";
                    String act = obj.get("action") != null ? String.valueOf(obj.get("action")).trim() : "";
                    if (cap.isEmpty() || act.isEmpty()) {
                        return AloftModuleRoute.RouteResponse.json(400, "{\"ok\":false,\"error\":\"capability and action required\"}");
                    }
                    String key = cap + "." + act;
                    Object result = obj.get("result");
                    if (result == null) serverMocks.remove(key);
                    else serverMocks.put(key, result);
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("ok", true);
                    out.put("key", key);
                    out.put("mockCount", serverMocks.size());
                    return AloftModuleRoute.RouteResponse.okJson(AloftCallableRuntime.serializeToJson(out));
                })
        );
    }

    public Map<String, Object> getServerMocks() {
        return Collections.unmodifiableMap(serverMocks);
    }

    public static final class DevToolsBridge extends AloftPlatformBridge {
        private final Map<String, Object> serverMocks;

        DevToolsBridge(Map<String, Object> serverMocks) {
            this.serverMocks = serverMocks;
        }

        @Override public String getCapabilityId() { return "devtools"; }
        @Override public String getAloftClassName() { return "DevTools"; }
        @Override public String getDescription() { return "Dev-only capability simulator and live runtime inspector"; }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("mock")
                            .description("Register a mock response for a capability action (e.g. geolocation.getCurrentPosition)")
                            .param("capability", "string", true, "Capability id")
                            .param("action", "string", true, "Action name")
                            .param("result", "object", true, "Mocked return payload")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("clearMocks")
                            .description("Clear all active capability mocks")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("getMock")
                            .description("Read an active server-side mock payload")
                            .param("capability", "string", true, "Capability id")
                            .param("action", "string", true, "Action name")
                            .returns("object")
                            .async(false)
                            .build(),
                    AloftCapabilityAction.builder("inspect")
                            .description("Return a live snapshot of registered capabilities and mocks")
                            .returns("object")
                            .async(false)
                            .build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            return switch (action) {
                case "mock" -> {
                    String cap = String.valueOf(params.getOrDefault("capability", "")).trim();
                    String act = String.valueOf(params.getOrDefault("action", "")).trim();
                    Object res = params.get("result");
                    if (!cap.isEmpty() && !act.isEmpty() && res != null) {
                        serverMocks.put(cap + "." + act, res);
                    }
                    yield Map.of("ok", true, "key", cap + "." + act, "mockCount", serverMocks.size());
                }
                case "clearMocks" -> {
                    serverMocks.clear();
                    yield Map.of("ok", true, "mockCount", 0);
                }
                case "getMock" -> {
                    String key = params.get("capability") + "." + params.get("action");
                    yield serverMocks.get(key);
                }
                case "inspect" -> Map.of("ok", true, "mocks", new LinkedHashMap<>(serverMocks));
                default -> throw new UnsupportedOperationException("Unknown devtools action: " + action);
            };
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof window !== 'undefined' && window.__aloftDev === true")
                    .js("""
                          var mocks = new Map();
                          var origInvoke = Aloft.capabilities.invoke.bind(Aloft.capabilities);
                          Aloft.capabilities.invoke = async function (id, action, params) {
                            var key = String(id) + '.' + String(action);
                            if (window.__aloftDev === true && mocks.has(key)) {
                              var mockVal = mocks.get(key);
                              return typeof mockVal === 'function' ? await mockVal(params || {}) : mockVal;
                            }
                            return await origInvoke(id, action, params);
                          };
                          var api = {
                            mock: function (params) {
                              var p = params || {};
                              var key = String(p.capability || '') + '.' + String(p.action || '');
                              if (key.length > 1) mocks.set(key, p.result);
                              return { ok: true, key: key, count: mocks.size };
                            },
                            clearMocks: function () {
                              mocks.clear();
                              return { ok: true, count: 0 };
                            },
                            simulateDeepLink: function (params) {
                              var url = (params && params.url) ? String(params.url) : '/';
                              return Aloft.capabilities.invoke('applinks', 'openUrl', { url: url });
                            },
                            inspect: function () {
                              return {
                                devMode: !!window.__aloftDev,
                                route: Aloft.router ? Aloft.router.current() : '/',
                                state: Aloft.store ? Aloft.store.snapshot() : {},
                                staticVersions: Aloft.store ? Aloft.store.staticVersions() : {},
                                capabilities: Aloft.capabilities.list(),
                                mocks: Array.from(mocks.keys()),
                                wsConnected: !!(Aloft.ws && Aloft.ws.isConnected())
                              };
                            }
                          };
                          Aloft.devtools = api;
                          return api;
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("devtools")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                let reg = registry.clone();
                                registry.register(
                                    "devtools",
                                    "DevTools capability inspector & mock helper",
                                    true,
                                    Rc::new(move |action: &str, params: Value| match action {
                                        "inspect" => Ok(json!({ "ok": true, "capabilities": reg.list() })),
                                        "simulateDeepLink" => {
                                            let url = params.get("url").and_then(|v| v.as_str()).unwrap_or("/");
                                            let route = reg.handle_incoming_deep_link(url);
                                            Ok(json!({ "ok": true, "route": route }))
                                        }
                                        _ => Ok(json!({ "ok": true, "action": action, "params": params })),
                                    }),
                                );
                            }
                            """)
                    .build();
        }
    }
}
