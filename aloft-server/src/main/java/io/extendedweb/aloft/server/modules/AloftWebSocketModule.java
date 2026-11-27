package io.extendedweb.aloft.server.modules;

import io.extendedweb.aloft.lib.modules.*;
import io.extendedweb.aloft.server.base.http.engine.AloftSessionManager;
import io.extendedweb.aloft.server.compiler.runtime.AloftCallableRuntime;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * First-party Aloft WebSocket module ({@code @extendedweb/websockets}) built on the
 * {@code aloft-lib} {@link AloftModule} SDK.
 *
 * <p>Provides real-time state and static-variable synchronization across all browser tabs belonging
 * to the same user or session:
 * <ul>
 *   <li>When a user updates a static model variable (e.g. {@code User::name}) in Tab 1, Tab 2 immediately
 *       receives a WebSocket {@code staticUpdate} event, updates {@code Aloft.store}, fires
 *       {@code on User::name(...)}, and re-renders {@code ${User::name}} without polling.</li>
 *   <li>When Tab 1 changes shared client state or triggers {@code logout()}, all other tabs in the same
 *       session/user receive {@code stateSync} or {@code clearSession} immediately over WebSocket.</li>
 *   <li>Exposes the {@code WebSockets} {@link AloftModuleClass} ({@code WebSockets.broadcast(...)},
 *       {@code WebSockets.sendToUser(...)}, {@code WebSockets.connectionCount()}) directly to {@code .aloft} code.</li>
 * </ul>
 */
public class AloftWebSocketModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/websockets";
    public static final String DEFAULT_ENDPOINT = "/ws";

    private final WebSocketHubTransport transport;
    private final WebSocketsAloftClass aloftClass;

    public AloftWebSocketModule() {
        this(DEFAULT_ENDPOINT);
    }

    public AloftWebSocketModule(String endpointPath) {
        String ep = (endpointPath == null || endpointPath.isBlank()) ? DEFAULT_ENDPOINT : endpointPath.trim();
        this.transport = new WebSocketHubTransport(ep);
        this.aloftClass = new WebSocketsAloftClass(this.transport);
    }

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft WebSockets")
                .description("Real-time cross-tab state and static variable sync over WebSockets")
                .author("ExtendedWeb")
                .targets(AloftPlatformTarget.WEB, AloftPlatformTarget.SERVER, AloftPlatformTarget.DESKTOP, AloftPlatformTarget.ANDROID, AloftPlatformTarget.IOS)
                .keyword("websockets")
                .keyword("realtime")
                .keyword("state-sync")
                .build();
    }

    @Override
    public void onLoad(AloftModuleContext context) {
        super.onLoad(context);
        if (context != null) {
            String configuredEndpoint = context.getConfigString("endpoint", null);
            if (configuredEndpoint != null && !configuredEndpoint.isBlank()) {
                transport.setEndpointPath(configuredEndpoint);
            }
            context.registerService(WebSocketHubTransport.class, transport);
            context.registerService(AloftWebSocketModule.class, this);
            // Register bidirectional server->client capability RPC invoker so server-side .aloft/Java code
            // can dynamically invoke browser/mobile capabilities (Camera, Bluetooth, AppLinks, Notifications, etc.)!
            context.registerService(AloftPlatformBridge.RemoteCapabilityInvoker.class,
                    (capId, action, params) -> {
                        AloftSessionManager.AloftSession active = AloftSessionManager.getActiveSession();
                        String uid = (active != null && active.getUserId() != null) ? String.valueOf(active.getUserId()) : null;
                        String sid = active != null ? active.getId() : null;
                        return transport.invokeClientCapability(uid, sid, capId, action, params, 8000L);
                    });
        }
    }

    @Override
    public void onStop() {
        transport.closeAll();
    }

    @Override
    public List<AloftModuleClass> getClasses() {
        return List.of(aloftClass);
    }

    @Override
    public List<AloftTransport> getTransports() {
        return List.of(transport);
    }

    public WebSocketHubTransport getTransport() {
        return transport;
    }

    /**
     * Connects this WebSocket module to an {@link AloftSessionManager} so every per-session
     * static variable change or logout automatically pushes to all open browser tabs of that session/user.
     */
    public void bindToSessionManager(AloftSessionManager sessionManager) {
        if (sessionManager == null) return;
        sessionManager.addSessionEventListener((session, eventType, payload) -> {
            if (session == null) return;
            Map<String, Object> frame = new LinkedHashMap<>();
            frame.put("type", eventType);
            if (payload != null) frame.putAll(payload);
            String json = AloftCallableRuntime.serializeToJson(frame);
            String uid = session.getUserId() != null ? String.valueOf(session.getUserId()) : null;
            if (uid != null && !uid.isBlank()) {
                transport.sendToUserOrSession(uid, session.getId(), json, null);
            } else {
                transport.sendToSession(session.getId(), json, null);
            }
        });
    }

    // =========================================================================
    // Java class exposed to .aloft code: WebSockets.broadcast / sendToUser / ...
    // =========================================================================

    public static final class WebSocketsAloftClass extends AloftModuleClass {
        private final WebSocketHubTransport hub;

        WebSocketsAloftClass(WebSocketHubTransport hub) {
            this.hub = hub;
        }

        @Override
        public String getName() {
            return "WebSockets";
        }

        @AloftExport(value = "broadcast", description = "Broadcast a JSON event to all connected WebSocket clients")
        public int broadcast(String event, Object data) {
            Map<String, Object> msg = new LinkedHashMap<>();
            msg.put("type", "event");
            msg.put("event", event != null ? event : "message");
            msg.put("data", data);
            return hub.broadcastAll(AloftCallableRuntime.serializeToJson(msg));
        }

        @AloftExport(value = "sendToUser", description = "Push a JSON event to every open tab for a specific userId")
        public int sendToUser(String userId, String event, Object data) {
            Map<String, Object> msg = new LinkedHashMap<>();
            msg.put("type", "event");
            msg.put("event", event != null ? event : "message");
            msg.put("data", data);
            return hub.sendToUserOrSession(userId, null, AloftCallableRuntime.serializeToJson(msg), null);
        }

        @AloftExport(value = "syncState", description = "Push state patch to all open tabs of the active session/user")
        public int syncState(Object statePatch) {
            AloftSessionManager.AloftSession active = AloftSessionManager.getActiveSession();
            if (active == null) return 0;
            Map<String, Object> msg = new LinkedHashMap<>();
            msg.put("type", "stateSync");
            msg.put("state", statePatch);
            String json = AloftCallableRuntime.serializeToJson(msg);
            String uid = active.getUserId() != null ? String.valueOf(active.getUserId()) : null;
            return hub.sendToUserOrSession(uid, active.getId(), json, null);
        }

        @AloftExport(value = "connectionCount", description = "Returns the number of currently open WebSocket connections")
        public int connectionCount() {
            return hub.getActiveConnectionCount();
        }
    }

    // =========================================================================
    // AloftTransport implementation: WebSocket Hub + Cross-Tab Sync Protocol
    // =========================================================================

    public static final class WebSocketHubTransport implements AloftTransport {

        private volatile String endpointPath;
        private final Map<String, Session> connections = new ConcurrentHashMap<>();
        private final Map<String, CopyOnWriteArrayList<Session>> bySessionId = new ConcurrentHashMap<>();
        private final Map<String, CopyOnWriteArrayList<Session>> byUserId = new ConcurrentHashMap<>();
        private final Map<String, java.util.concurrent.CompletableFuture<Object>> pendingCapabilityCalls = new ConcurrentHashMap<>();

        public WebSocketHubTransport(String endpointPath) {
            this.endpointPath = endpointPath;
        }

        public void setEndpointPath(String endpointPath) {
            if (endpointPath != null && !endpointPath.isBlank()) {
                this.endpointPath = endpointPath.startsWith("/") ? endpointPath : "/" + endpointPath;
            }
        }

        @Override public String getProtocolId() { return "websocket"; }
        @Override public String getEndpointPath() { return endpointPath; }
        @Override public boolean supportsServerPush() { return true; }

        @Override
        public void onConnect(Session session) {
            if (session == null) return;
            connections.put(session.getConnectionId(), session);
            if (session.getAloftSessionId() != null && !session.getAloftSessionId().isBlank()) {
                bySessionId.computeIfAbsent(session.getAloftSessionId(), k -> new CopyOnWriteArrayList<>()).add(session);
            }
            if (session.getUserId() != null && !session.getUserId().isBlank()) {
                byUserId.computeIfAbsent(session.getUserId(), k -> new CopyOnWriteArrayList<>()).add(session);
            }
            // Greet newly connected tab with its connection id and session scope
            Map<String, Object> hello = new LinkedHashMap<>();
            hello.put("type", "connected");
            hello.put("connectionId", session.getConnectionId());
            if (session.getAloftSessionId() != null) hello.put("sessionId", session.getAloftSessionId());
            if (session.getUserId() != null) hello.put("userId", session.getUserId());
            session.sendText(AloftCallableRuntime.serializeToJson(hello));
        }

        @Override
        public void onMessage(Session sender, Envelope message) {
            if (sender == null || message == null || message.getPayload() == null) return;
            String raw = message.getPayload().trim();
            if (raw.isEmpty()) return;
            try {
                Object parsed = new JSONParser().parse(raw);
                if (!(parsed instanceof JSONObject obj)) return;
                String type = obj.get("type") != null ? String.valueOf(obj.get("type")) : "";
                switch (type) {
                    case "ping" -> sender.sendText("{\"type\":\"pong\"}");
                    case "stateSync", "staticSync", "routeSync" -> {
                        // Relay tab state/static updates to all OTHER open tabs of the same user/session
                        Map<String, Object> relay = new LinkedHashMap<>();
                        for (Object k : obj.keySet()) relay.put(String.valueOf(k), obj.get(k));
                        relay.put("originConnectionId", sender.getConnectionId());
                        String json = AloftCallableRuntime.serializeToJson(relay);
                        sendToUserOrSession(sender.getUserId(), sender.getAloftSessionId(), json, sender.getConnectionId());
                    }
                    case "broadcast" -> {
                        // Relay custom event to same session/user tabs (or all if scope == "all")
                        String scope = obj.get("scope") != null ? String.valueOf(obj.get("scope")) : "session";
                        Map<String, Object> relay = new LinkedHashMap<>();
                        relay.put("type", "event");
                        relay.put("event", obj.get("event") != null ? String.valueOf(obj.get("event")) : "message");
                        relay.put("data", obj.get("data"));
                        relay.put("originConnectionId", sender.getConnectionId());
                        String json = AloftCallableRuntime.serializeToJson(relay);
                        if ("all".equalsIgnoreCase(scope)) {
                            broadcastAllExcept(json, sender.getConnectionId());
                        } else {
                            sendToUserOrSession(sender.getUserId(), sender.getAloftSessionId(), json, sender.getConnectionId());
                        }
                    }
                    case "capabilityResponse" -> {
                        String reqId = obj.get("requestId") != null ? String.valueOf(obj.get("requestId")) : null;
                        if (reqId != null) {
                            java.util.concurrent.CompletableFuture<Object> fut = pendingCapabilityCalls.remove(reqId);
                            if (fut != null) {
                                boolean ok = !(obj.get("ok") instanceof Boolean b) || b;
                                if (ok) fut.complete(obj.get("result"));
                                else fut.completeExceptionally(new RuntimeException(
                                        obj.get("error") != null ? String.valueOf(obj.get("error")) : "Client capability error"));
                            }
                        }
                    }
                    case "capabilityEvent" -> {
                        // Relay hardware/OS capability events (e.g. deepLink, bluetooth deviceDiscovered) across sibling tabs
                        Map<String, Object> relay = new LinkedHashMap<>();
                        for (Object k : obj.keySet()) relay.put(String.valueOf(k), obj.get(k));
                        relay.put("originConnectionId", sender.getConnectionId());
                        sendToUserOrSession(sender.getUserId(), sender.getAloftSessionId(),
                                AloftCallableRuntime.serializeToJson(relay), sender.getConnectionId());
                    }
                    default -> { }
                }
            } catch (Exception ignored) { }
        }

        /**
         * Sends a live {@code capabilityRequest} over WebSocket to a connected client tab for the given
         * user/session and awaits its {@code capabilityResponse}.
         */
        public Object invokeClientCapability(String userId, String sessionId,
                                             String capabilityId, String action,
                                             Map<String, Object> params, long timeoutMs) throws Exception {
            Session target = findFirstOpenSession(userId, sessionId);
            if (target == null) {
                throw new IllegalStateException("No open WebSocket client connected for capability '" + capabilityId + "." + action + "'");
            }
            String reqId = UUID.randomUUID().toString();
            java.util.concurrent.CompletableFuture<Object> fut = new java.util.concurrent.CompletableFuture<>();
            pendingCapabilityCalls.put(reqId, fut);
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("type", "capabilityRequest");
            req.put("requestId", reqId);
            req.put("capability", capabilityId);
            req.put("action", action);
            req.put("params", params != null ? params : Map.of());
            target.sendText(AloftCallableRuntime.serializeToJson(req));
            try {
                return fut.get(timeoutMs > 0 ? timeoutMs : 8000L, java.util.concurrent.TimeUnit.MILLISECONDS);
            } finally {
                pendingCapabilityCalls.remove(reqId);
            }
        }

        private Session findFirstOpenSession(String userId, String sessionId) {
            if (sessionId != null && !sessionId.isBlank()) {
                List<Session> list = bySessionId.get(sessionId);
                if (list != null) {
                    for (Session s : list) if (s != null && s.isOpen()) return s;
                }
            }
            if (userId != null && !userId.isBlank()) {
                List<Session> list = byUserId.get(userId);
                if (list != null) {
                    for (Session s : list) if (s != null && s.isOpen()) return s;
                }
            }
            for (Session s : connections.values()) {
                if (s != null && s.isOpen()) return s;
            }
            return null;
        }

        @Override
        public void onDisconnect(Session session, String reason) {
            if (session == null) return;
            connections.remove(session.getConnectionId());
            if (session.getAloftSessionId() != null) {
                CopyOnWriteArrayList<Session> list = bySessionId.get(session.getAloftSessionId());
                if (list != null) {
                    list.remove(session);
                    if (list.isEmpty()) bySessionId.remove(session.getAloftSessionId());
                }
            }
            if (session.getUserId() != null) {
                CopyOnWriteArrayList<Session> list = byUserId.get(session.getUserId());
                if (list != null) {
                    list.remove(session);
                    if (list.isEmpty()) byUserId.remove(session.getUserId());
                }
            }
        }

        public int sendToSession(String sessionId, String json, String excludeConnectionId) {
            if (sessionId == null || sessionId.isBlank()) return 0;
            return deliverToList(bySessionId.get(sessionId), json, excludeConnectionId, new HashSet<>());
        }

        public int sendToUserOrSession(String userId, String sessionId, String json, String excludeConnectionId) {
            Set<String> delivered = new HashSet<>();
            int count = 0;
            if (userId != null && !userId.isBlank()) {
                count += deliverToList(byUserId.get(userId), json, excludeConnectionId, delivered);
            }
            if (sessionId != null && !sessionId.isBlank()) {
                count += deliverToList(bySessionId.get(sessionId), json, excludeConnectionId, delivered);
            }
            return count;
        }

        public int broadcastAll(String json) {
            return broadcastAllExcept(json, null);
        }

        public int broadcastAllExcept(String json, String excludeConnectionId) {
            int count = 0;
            for (Session s : connections.values()) {
                if (excludeConnectionId != null && excludeConnectionId.equals(s.getConnectionId())) continue;
                if (s.isOpen()) {
                    s.sendText(json);
                    count++;
                }
            }
            return count;
        }

        private int deliverToList(List<Session> list, String json, String excludeConnectionId, Set<String> seen) {
            if (list == null || list.isEmpty()) return 0;
            int count = 0;
            for (Session s : list) {
                if (s == null || !s.isOpen()) continue;
                if (excludeConnectionId != null && excludeConnectionId.equals(s.getConnectionId())) continue;
                if (seen.add(s.getConnectionId())) {
                    s.sendText(json);
                    count++;
                }
            }
            return count;
        }

        public int getActiveConnectionCount() {
            int n = 0;
            for (Session s : connections.values()) {
                if (s.isOpen()) n++;
            }
            return n;
        }

        public void closeAll() {
            for (Session s : new ArrayList<>(connections.values())) {
                try { s.close(1001, "Server shutdown"); } catch (Exception ignored) { }
            }
            connections.clear();
            bySessionId.clear();
            byUserId.clear();
        }

        @Override
        public AloftClientAsset getClientAdapter(AloftModuleContext context) {
            String ep = this.endpointPath;
            return AloftClientAsset.bundleJs("aloft-websockets-sync", 20, ctx -> buildClientSyncJs(ep));
        }

        private static String buildClientSyncJs(String ep) {
            String safeEp = ep.replace("'", "\\'");
            return """
                    (function () {
                      if (typeof window === 'undefined' || !window.Aloft) return;
                      var endpoint = '%s';
                      var ws = null;
                      var retryMs = 800;
                      var maxRetryMs = 15000;
                      var applyingRemote = false;
                      var listeners = new Map();

                      function buildWsUrl() {
                        var proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
                        return proto + '//' + window.location.host + endpoint;
                      }

                      function emitEvent(name, detail) {
                        var set = listeners.get(name);
                        if (set) set.forEach(function (fn) { try { fn(detail); } catch (_) {} });
                        var wild = listeners.get('*');
                        if (wild) wild.forEach(function (fn) { try { fn(name, detail); } catch (_) {} });
                      }

                      function handleIncoming(msg) {
                        if (!msg || typeof msg !== 'object') return;
                        applyingRemote = true;
                        try {
                          if (msg.type === 'staticUpdate' || msg.type === 'staticSync') {
                            if (window.Aloft.store && typeof window.Aloft.store.applyStaticPayload === 'function') {
                              window.Aloft.store.applyStaticPayload(msg);
                            }
                            emitEvent('staticUpdate', msg);
                          } else if (msg.type === 'stateSync' && msg.state && typeof msg.state === 'object') {
                            if (window.Aloft.store && typeof window.Aloft.store.commit === 'function') {
                              window.Aloft.store.commit(msg.state);
                            }
                            emitEvent('stateSync', msg.state);
                          } else if (msg.type === 'clearSession') {
                            if (window.Aloft.store && typeof window.Aloft.store.clearSession === 'function') {
                              window.Aloft.store.clearSession();
                            }
                            emitEvent('clearSession', msg);
                          } else if (msg.type === 'event') {
                            emitEvent(msg.event || 'message', msg.data);
                          } else if (msg.type === 'capabilityRequest' && msg.requestId) {
                            if (window.Aloft.capabilities && typeof window.Aloft.capabilities.invoke === 'function') {
                              Promise.resolve(window.Aloft.capabilities.invoke(msg.capability, msg.action, msg.params || {}))
                                .then(function (result) {
                                  sendJson({ type: 'capabilityResponse', requestId: msg.requestId, ok: true, result: result });
                                })
                                .catch(function (err) {
                                  sendJson({ type: 'capabilityResponse', requestId: msg.requestId, ok: false, error: (err && err.message) ? err.message : String(err) });
                                });
                            } else {
                              sendJson({ type: 'capabilityResponse', requestId: msg.requestId, ok: false, error: 'Capabilities runtime unavailable' });
                            }
                          } else if (msg.type === 'capabilityEvent' && msg.capability && msg.event) {
                            if (window.Aloft.capabilities && typeof window.Aloft.capabilities.emit === 'function') {
                              window.Aloft.capabilities.emit(msg.capability, msg.event, msg.data, true);
                            }
                          } else if (msg.type === 'connected') {
                            emitEvent('connected', msg);
                          }
                        } finally {
                          applyingRemote = false;
                        }
                      }

                      function sendJson(obj) {
                        if (ws && ws.readyState === 1) {
                          try { ws.send(JSON.stringify(obj)); return true; } catch (_) {}
                        }
                        return false;
                      }

                      function connect() {
                        if (typeof WebSocket === 'undefined') return;
                        try {
                          ws = new WebSocket(buildWsUrl());
                        } catch (_) {
                          scheduleReconnect();
                          return;
                        }
                        ws.onopen = function () { retryMs = 800; };
                        ws.onmessage = function (ev) {
                          try { handleIncoming(JSON.parse(ev.data)); } catch (_) {}
                        };
                        ws.onclose = function () { scheduleReconnect(); };
                        ws.onerror = function () { try { ws.close(); } catch (_) {} };
                      }

                      function scheduleReconnect() {
                        setTimeout(connect, retryMs);
                        retryMs = Math.min(maxRetryMs, Math.floor(retryMs * 1.6));
                      }

                      // Forward local store state changes to other open tabs of the same session/user
                      if (window.Aloft.store && typeof window.Aloft.store.subscribe === 'function') {
                        window.Aloft.store.subscribe(function (key, val) {
                          if (applyingRemote) return;
                          var patch = {};
                          patch[key] = val;
                          sendJson({ type: 'stateSync', state: patch });
                        });
                      }

                      window.Aloft.ws = {
                        send: sendJson,
                        broadcast: function (event, data, scope) {
                          return sendJson({ type: 'broadcast', event: event, data: data, scope: scope || 'session' });
                        },
                        on: function (event, fn) {
                          if (!listeners.has(event)) listeners.set(event, new Set());
                          listeners.get(event).add(fn);
                          return function () { var s = listeners.get(event); if (s) s.delete(fn); };
                        },
                        isConnected: function () { return !!(ws && ws.readyState === 1); }
                      };

                      connect();
                    })();
                    """.formatted(safeEp);
        }
    }
}
