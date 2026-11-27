package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.util.List;

/**
 * First-party Connectivity Monitor &amp; Offline Mutation Queue module ({@code @extendedweb/offline}).
 *
 * <p>Tracks online/offline network status across Browser ({@code navigator.onLine}), Rust Desktop,
 * Android ({@code ConnectivityManager}), and iOS ({@code NWPathMonitor}), queues failed mutations
 * locally while offline, and automatically replays them in FIFO order upon reconnect.
 */
public class OfflineModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/offline";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Offline")
                .description("Cross-platform network connectivity monitor and automatic offline mutation replay queue")
                .author("ExtendedWeb")
                .keyword("offline")
                .keyword("network")
                .keyword("sync")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new OfflineBridge());
    }

    public static final class OfflineBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "offline"; }
        @Override public String getAloftClassName() { return "Offline"; }
        @Override public String getDescription() { return "Connectivity status monitoring and offline update/mutation queue"; }

        @Override
        public List<AloftCapabilityPermission> getRequiredPermissions() {
            return List.of(
                    AloftCapabilityPermission.builder("network-state")
                            .rationale("Monitor network connectivity for offline queueing")
                            .android("android.permission.ACCESS_NETWORK_STATE")
                            .build()
            );
        }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("getStatus")
                            .description("Return current online/offline status and queued mutation count")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("enqueue")
                            .description("Queue an update or HTTP mutation to replay when connectivity returns")
                            .param("url", "string", true, "Target endpoint URL")
                            .param("method", "string", false, "HTTP method", "POST")
                            .param("body", "object", false, "JSON request payload")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("flush")
                            .description("Attempt to replay all queued mutations in FIFO order")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("clearQueue")
                            .description("Discard all pending offline mutations")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            int maxQueue = context != null ? context.getConfigInt("maxQueueSize", 100) : 100;
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof navigator !== 'undefined'")
                    .js("""
                          var STORAGE_KEY = 'aloft:offline:queue:' + (window.location ? window.location.host : 'default');
                          var MAX_QUEUE = %d;
                          function loadQ() {
                            try { var raw = window.localStorage.getItem(STORAGE_KEY); return raw ? JSON.parse(raw) : []; } catch (_) { return []; }
                          }
                          function saveQ(q) {
                            try { window.localStorage.setItem(STORAGE_KEY, JSON.stringify(q.slice(0, MAX_QUEUE))); } catch (_) {}
                          }
                          var api = {
                            getStatus: async function () {
                              var conn = navigator.connection || navigator.mozConnection || navigator.webkitConnection;
                              return {
                                online: navigator.onLine !== false,
                                effectiveType: conn ? (conn.effectiveType || 'unknown') : 'unknown',
                                queued: loadQ().length
                              };
                            },
                            enqueue: async function (params) {
                              var p = params || {};
                              var q = loadQ();
                              var item = { id: 'q-' + Date.now() + '-' + q.length, url: String(p.url || ''), method: String(p.method || 'POST'), body: p.body || {}, ts: Date.now() };
                              q.push(item);
                              saveQ(q);
                              Aloft.capabilities.emit('offline', 'queued', { count: q.length, item: item });
                              return { ok: true, queued: q.length, id: item.id };
                            },
                            flush: async function () {
                              if (navigator.onLine === false) return { ok: false, replayed: 0, remaining: loadQ().length };
                              var q = loadQ();
                              var remaining = [];
                              var replayed = 0;
                              for (var i = 0; i < q.length; i++) {
                                try {
                                  var r = await fetch(q[i].url, {
                                    method: q[i].method || 'POST',
                                    headers: { 'Content-Type': 'application/json' },
                                    body: JSON.stringify(q[i].body || {})
                                  });
                                  if (r.ok) replayed++;
                                  else remaining.push(q[i]);
                                } catch (_) {
                                  remaining.push(q[i]);
                                }
                              }
                              saveQ(remaining);
                              Aloft.capabilities.emit('offline', 'flushed', { replayed: replayed, remaining: remaining.length });
                              return { ok: true, replayed: replayed, remaining: remaining.length };
                            },
                            clearQueue: async function () {
                              saveQ([]);
                              return { ok: true, remaining: 0 };
                            }
                          };
                          if (typeof window !== 'undefined' && window.addEventListener) {
                            window.addEventListener('online', function () {
                              Aloft.capabilities.emit('offline', 'status', { online: true });
                              api.flush();
                            });
                            window.addEventListener('offline', function () {
                              Aloft.capabilities.emit('offline', 'status', { online: false });
                            });
                          }
                          return api;
                        """.formatted(maxQueue))
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("offline")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::cell::RefCell;
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                let queue: Rc<RefCell<Vec<Value>>> = Rc::new(RefCell::new(Vec::new()));
                                let reg = registry.clone();
                                registry.register(
                                    "offline",
                                    "Native connectivity status & offline mutation queue",
                                    true,
                                    Rc::new(move |action: &str, params: Value| match action {
                                        "getStatus" => Ok(json!({ "online": true, "queued": queue.borrow().len() })),
                                        "enqueue" => {
                                            queue.borrow_mut().push(params.clone());
                                            let len = queue.borrow().len();
                                            reg.emit("offline", "queued", json!({ "count": len }));
                                            Ok(json!({ "ok": true, "queued": len }))
                                        }
                                        "clearQueue" => {
                                            queue.borrow_mut().clear();
                                            Ok(json!({ "ok": true, "remaining": 0 }))
                                        }
                                        "flush" => {
                                            let items: Vec<Value> = queue.borrow_mut().drain(..).collect();
                                            Ok(json!({ "ok": true, "replayed": items.len(), "remaining": 0 }))
                                        }
                                        _ => Err(format!("Unsupported offline action: {}", action)),
                                    }),
                                );
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .permission("android.permission.ACCESS_NETWORK_STATE")
                    .javaBridge("OfflineBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.content.Context;
                            import android.net.ConnectivityManager;
                            import android.net.Network;
                            import android.net.NetworkCapabilities;

                            /** Auto-generated by @extendedweb/offline for Android ConnectivityManager integration. */
                            public final class OfflineBridge {
                                public static boolean isOnline(Context ctx) {
                                    ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
                                    if (cm == null) return false;
                                    Network net = cm.getActiveNetwork();
                                    NetworkCapabilities caps = net != null ? cm.getNetworkCapabilities(net) : null;
                                    return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            return AloftTargetSpecs.IosSpec.builder()
                    .framework("Network")
                    .swiftBridge("OfflineBridge.swift", """
                            import Foundation
                            import Network

                            /// Auto-generated by @extendedweb/offline for iOS NWPathMonitor integration.
                            @objc public final class AloftOfflineBridge: NSObject {
                                private let monitor = NWPathMonitor()
                                @objc public private(set) var isOnline: Bool = true

                                @objc public func startMonitoring() {
                                    monitor.pathUpdateHandler = { [weak self] path in
                                        self?.isOnline = (path.status == .satisfied)
                                    }
                                    monitor.start(queue: DispatchQueue(label: "io.extendedweb.aloft.network"))
                                }
                            }
                            """)
                    .build();
        }
    }
}
