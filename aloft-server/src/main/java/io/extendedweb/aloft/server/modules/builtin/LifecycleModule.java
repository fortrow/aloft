package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.util.List;
import java.util.Map;

/**
 * First-party App Lifecycle, Device Info, Haptics, &amp; Hardware Back-Button module
 * ({@code @extendedweb/lifecycle}) across Browser, Rust Desktop, Android, and iOS.
 */
public class LifecycleModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/lifecycle";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Lifecycle & Device")
                .description("App foreground/background events, device info, tactile haptics, and Android back-button routing")
                .author("ExtendedWeb")
                .keyword("lifecycle")
                .keyword("device")
                .keyword("haptics")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new LifecycleBridge());
    }

    public static final class LifecycleBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "lifecycle"; }
        @Override public String getAloftClassName() { return "Device"; }
        @Override public String getDescription() { return "App foreground/background lifecycle, device info, and haptic feedback"; }

        @Override
        public List<AloftCapabilityPermission> getRequiredPermissions() {
            return List.of(
                    AloftCapabilityPermission.builder("vibrate")
                            .rationale("Provide tactile haptic feedback")
                            .android("android.permission.VIBRATE")
                            .build()
            );
        }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("info")
                            .description("Return platform, OS, viewport, and locale metadata")
                            .returns("object")
                            .async(false)
                            .build(),
                    AloftCapabilityAction.builder("haptic")
                            .description("Trigger tactile haptic feedback ('light', 'medium', 'heavy', 'success', 'error')")
                            .param("style", "string", false, "Haptic impact style", "medium")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("state")
                            .description("Return current app foreground/background state")
                            .returns("object")
                            .async(false)
                            .build()
            );
        }

        @Override
        public Object invokeAction(String action, Map<String, Object> params, AloftModuleContext context) {
            if ("info".equals(action)) {
                return Map.of(
                        "platform", "server",
                        "os", System.getProperty("os.name", "unknown"),
                        "arch", System.getProperty("os.arch", "unknown"),
                        "java", System.getProperty("java.version", "25")
                );
            }
            if ("state".equals(action)) {
                return Map.of("state", "active", "foreground", true);
            }
            throw new UnsupportedOperationException("Client-only action: " + action);
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("typeof window !== 'undefined'")
                    .js("""
                          if (typeof document !== 'undefined' && document.addEventListener) {
                            document.addEventListener('visibilitychange', function () {
                              var active = !document.hidden;
                              Aloft.capabilities.emit('lifecycle', active ? 'resume' : 'pause', { state: active ? 'active' : 'background', foreground: active });
                            });
                          }
                          return {
                            info: function () {
                              return {
                                platform: 'web',
                                userAgent: navigator.userAgent || '',
                                language: navigator.language || 'en',
                                viewport: { width: window.innerWidth, height: window.innerHeight, dpr: window.devicePixelRatio || 1 },
                                darkMode: !!(window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches)
                              };
                            },
                            state: function () {
                              var fg = typeof document === 'undefined' ? true : !document.hidden;
                              return { state: fg ? 'active' : 'background', foreground: fg };
                            },
                            haptic: async function (params) {
                              var style = (params && params.style) || 'medium';
                              var pattern = style === 'heavy' ? [30] : style === 'error' ? [20, 40, 20] : style === 'light' ? [10] : [18];
                              var ok = !!(navigator.vibrate && navigator.vibrate(pattern));
                              return { ok: ok, style: style };
                            }
                          };
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("lifecycle")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                registry.register(
                                    "lifecycle",
                                    "Native app lifecycle, device info, and haptics",
                                    true,
                                    Rc::new(|action: &str, params: Value| match action {
                                        "info" => Ok(json!({
                                            "platform": std::env::consts::OS,
                                            "arch": std::env::consts::ARCH
                                        })),
                                        "state" => Ok(json!({ "state": "active", "foreground": true })),
                                        "haptic" => Ok(json!({ "ok": true, "style": params.get("style").and_then(|v| v.as_str()).unwrap_or("medium") })),
                                        _ => Err(format!("Unsupported lifecycle action: {}", action)),
                                    }),
                                );
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .permission("android.permission.VIBRATE")
                    .javaBridge("LifecycleBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.content.Context;
                            import android.os.Build;
                            import android.os.VibrationEffect;
                            import android.os.Vibrator;

                            /** Auto-generated by @extendedweb/lifecycle for Android haptics & device metadata. */
                            public final class LifecycleBridge {
                                public static void haptic(Context ctx, String style) {
                                    Vibrator vib = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
                                    if (vib == null || !vib.hasVibrator()) return;
                                    long ms = "heavy".equals(style) ? 35 : ("light".equals(style) ? 10 : 20);
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
                                    } else {
                                        vib.vibrate(ms);
                                    }
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            return AloftTargetSpecs.IosSpec.builder()
                    .framework("UIKit")
                    .swiftBridge("LifecycleBridge.swift", """
                            import Foundation
                            import UIKit

                            /// Auto-generated by @extendedweb/lifecycle for iOS haptics & device info.
                            @objc public final class AloftLifecycleBridge: NSObject {
                                @objc public static func haptic(_ style: String) {
                                    DispatchQueue.main.async {
                                        let gen: UIImpactFeedbackGenerator
                                        switch style {
                                        case "light": gen = UIImpactFeedbackGenerator(style: .light)
                                        case "heavy": gen = UIImpactFeedbackGenerator(style: .heavy)
                                        default: gen = UIImpactFeedbackGenerator(style: .medium)
                                        }
                                        gen.impactOccurred()
                                    }
                                }
                            }
                            """)
                    .build();
        }
    }
}
