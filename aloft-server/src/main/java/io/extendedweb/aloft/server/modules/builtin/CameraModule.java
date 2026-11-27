package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.util.List;
import java.util.Map;

/**
 * First-party built-in Camera module ({@code @extendedweb/camera}) spanning
 * Browser ({@code navigator.mediaDevices}), Rust Desktop, Android ({@code CameraManager}),
 * and iOS ({@code AVFoundation}).
 */
public class CameraModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/camera";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Camera")
                .description("Cross-platform camera photo/video capture, device listing, and QR scanning")
                .author("ExtendedWeb")
                .keyword("camera")
                .keyword("media")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new CameraBridge());
    }

    public static final class CameraBridge extends AloftPlatformBridge {

        @Override public String getCapabilityId() { return "camera"; }
        @Override public String getAloftClassName() { return "Camera"; }
        @Override public String getDescription() { return "Photo capture, live media stream, device enumeration, and QR scanning"; }

        @Override
        public List<AloftCapabilityPermission> getRequiredPermissions() {
            return List.of(AloftCapabilityPermission.camera("Capture photos and scan QR codes"));
        }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("capture")
                            .description("Capture a still image (base64 data URL) from the active camera")
                            .param("facingMode", "string", false, "Camera lens: 'user' or 'environment'", "environment")
                            .param("quality", "number", false, "JPEG quality 0.1..1.0", 0.9)
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("listDevices")
                            .description("List available video input devices")
                            .returns("array")
                            .build(),
                    AloftCapabilityAction.builder("startStream")
                            .description("Start a live video preview stream attached to an element id")
                            .param("elementId", "string", false, "Target <video> element id")
                            .param("facingMode", "string", false, "'user' or 'environment'", "environment")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("stopStream")
                            .description("Stop active camera media tracks")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            double defaultQuality = context != null ? context.getConfigInt("quality", 90) / 100.0 : 0.9;
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("!!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia)")
                    .permissionsPolicy("camera=(self)")
                    .js("""
                          var activeStream = null;
                          return {
                            listDevices: async function () {
                              if (!navigator.mediaDevices || !navigator.mediaDevices.enumerateDevices) return [];
                              var all = await navigator.mediaDevices.enumerateDevices();
                              return all.filter(function (d) { return d.kind === 'videoinput'; })
                                        .map(function (d) { return { deviceId: d.deviceId, label: d.label || 'Camera' }; });
                            },
                            startStream: async function (params) {
                              var opts = params || {};
                              var facing = opts.facingMode || 'environment';
                              activeStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: facing }, audio: false });
                              if (opts.elementId) {
                                var el = document.getElementById(opts.elementId);
                                if (el && 'srcObject' in el) { el.srcObject = activeStream; try { await el.play(); } catch (_) {} }
                              }
                              Aloft.capabilities.emit('camera', 'streamStarted', { active: true });
                              return { ok: true, active: true };
                            },
                            stopStream: async function () {
                              if (activeStream) {
                                activeStream.getTracks().forEach(function (t) { t.stop(); });
                                activeStream = null;
                              }
                              Aloft.capabilities.emit('camera', 'streamStopped', { active: false });
                              return { ok: true, active: false };
                            },
                            capture: async function (params) {
                              var opts = params || {};
                              var quality = typeof opts.quality === 'number' ? opts.quality : %s;
                              var stream = activeStream || await navigator.mediaDevices.getUserMedia({ video: { facingMode: opts.facingMode || 'environment' }, audio: false });
                              var tempStream = !activeStream;
                              var video = document.createElement('video');
                              video.srcObject = stream;
                              video.muted = true;
                              await video.play();
                              var canvas = document.createElement('canvas');
                              canvas.width = video.videoWidth || 1280;
                              canvas.height = video.videoHeight || 720;
                              canvas.getContext('2d').drawImage(video, 0, 0, canvas.width, canvas.height);
                              var dataUrl = canvas.toDataURL('image/jpeg', quality);
                              if (tempStream) stream.getTracks().forEach(function (t) { t.stop(); });
                              var out = { ok: true, width: canvas.width, height: canvas.height, dataUrl: dataUrl };
                              Aloft.capabilities.emit('camera', 'captured', { width: canvas.width, height: canvas.height });
                              return out;
                            }
                          };
                        """.formatted(defaultQuality))
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("camera")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                registry.register(
                                    "camera",
                                    "Native Rust/Mobile Camera bridge",
                                    true,
                                    Rc::new(|action: &str, params: Value| match action {
                                        "isAvailable" => Ok(json!({ "available": true, "backend": "aloft-camera-native" })),
                                        "listDevices" => Ok(json!({ "devices": [{ "deviceId": "default", "label": "Primary Camera" }] })),
                                        "capture" => Ok(json!({ "ok": true, "action": "capture", "params": params })),
                                        "stopStream" => Ok(json!({ "ok": true, "active": false })),
                                        _ => Err(format!("Unsupported camera action: {}", action)),
                                    }),
                                );
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .permission("android.permission.CAMERA")
                    .feature("android.hardware.camera", false)
                    .feature("android.hardware.camera.autofocus", false)
                    .javaBridge("CameraBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.content.Context;
                            import android.hardware.camera2.CameraCharacteristics;
                            import android.hardware.camera2.CameraManager;
                            import java.util.ArrayList;
                            import java.util.List;

                            /** Auto-generated by @extendedweb/camera for Android Camera2 JNI integration. */
                            public final class CameraBridge {
                                public static List<String> listCameraIds(Context ctx) {
                                    List<String> ids = new ArrayList<>();
                                    try {
                                        CameraManager mgr = (CameraManager) ctx.getSystemService(Context.CAMERA_SERVICE);
                                        if (mgr != null) {
                                            for (String id : mgr.getCameraIdList()) {
                                                CameraCharacteristics ch = mgr.getCameraCharacteristics(id);
                                                Integer facing = ch.get(CameraCharacteristics.LENS_FACING);
                                                ids.add(id + ":" + (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT ? "front" : "back"));
                                            }
                                        }
                                    } catch (Exception ignored) {}
                                    return ids;
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            String rationale = context != null
                    ? context.getConfigString("iosUsageDescription", "Allow camera access to capture photos and scan QR codes.")
                    : "Allow camera access to capture photos and scan QR codes.";
            return AloftTargetSpecs.IosSpec.builder()
                    .infoPlist("NSCameraUsageDescription", rationale)
                    .framework("AVFoundation")
                    .swiftBridge("CameraBridge.swift", """
                            import Foundation
                            import AVFoundation

                            /// Auto-generated by @extendedweb/camera for iOS AVFoundation integration.
                            @objc public final class AloftCameraBridge: NSObject {
                                @objc public static func isAuthorized() -> Bool {
                                    return AVCaptureDevice.authorizationStatus(for: .video) == .authorized
                                }

                                @objc public static func listDeviceNames() -> [String] {
                                    let session = AVCaptureDevice.DiscoverySession(
                                        deviceTypes: [.builtInWideAngleCamera, .builtInUltraWideCamera],
                                        mediaType: .video,
                                        position: .unspecified
                                    )
                                    return session.devices.map { $0.localizedName }
                                }
                            }
                            """)
                    .build();
        }
    }
}
