package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.util.List;

/**
 * First-party built-in Geolocation module ({@code @extendedweb/geolocation}) spanning
 * Browser ({@code navigator.geolocation}), Rust Desktop, Android ({@code LocationManager}),
 * and iOS ({@code CoreLocation}).
 */
public class GeolocationModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/geolocation";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Geolocation")
                .description("Cross-platform GPS / network geolocation and continuous position watching")
                .author("ExtendedWeb")
                .keyword("geolocation")
                .keyword("gps")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new GeolocationBridge());
    }

    public static final class GeolocationBridge extends AloftPlatformBridge {
        @Override public String getCapabilityId() { return "geolocation"; }
        @Override public String getAloftClassName() { return "Geolocation"; }
        @Override public String getDescription() { return "Current GPS coordinates and live location tracking"; }

        @Override
        public List<AloftCapabilityPermission> getRequiredPermissions() {
            return List.of(AloftCapabilityPermission.location("Provide location-aware features"));
        }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("getCurrentPosition")
                            .description("Read current latitude, longitude, and accuracy")
                            .param("highAccuracy", "boolean", false, "Request GPS high accuracy", true)
                            .param("timeoutMs", "number", false, "Timeout in milliseconds", 10000)
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("watchPosition")
                            .description("Subscribe to live position updates via geolocation::position events")
                            .eventStream(true)
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("clearWatch")
                            .description("Stop watching position updates")
                            .param("watchId", "number", true, "Active watch handle")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("!!navigator.geolocation")
                    .permissionsPolicy("geolocation=(self)")
                    .js("""
                          return {
                            getCurrentPosition: function (params) {
                              var opts = params || {};
                              return new Promise(function (resolve, reject) {
                                if (!navigator.geolocation) return reject(new Error('Geolocation unavailable'));
                                navigator.geolocation.getCurrentPosition(
                                  function (pos) {
                                    resolve({
                                      lat: pos.coords.latitude,
                                      lng: pos.coords.longitude,
                                      accuracy: pos.coords.accuracy,
                                      altitude: pos.coords.altitude,
                                      timestamp: pos.timestamp
                                    });
                                  },
                                  function (err) { reject(new Error(err.message || 'Geolocation failed')); },
                                  { enableHighAccuracy: opts.highAccuracy !== false, timeout: opts.timeoutMs || 10000 }
                                );
                              });
                            },
                            watchPosition: async function (params) {
                              var opts = params || {};
                              var wid = navigator.geolocation.watchPosition(function (pos) {
                                Aloft.capabilities.emit('geolocation', 'position', {
                                  lat: pos.coords.latitude, lng: pos.coords.longitude, accuracy: pos.coords.accuracy, timestamp: pos.timestamp
                                });
                              }, null, { enableHighAccuracy: opts.highAccuracy !== false });
                              return { ok: true, watchId: wid };
                            },
                            clearWatch: async function (params) {
                              if (params && params.watchId !== undefined) navigator.geolocation.clearWatch(params.watchId);
                              return { ok: true };
                            }
                          };
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("geolocation")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                registry.register(
                                    "geolocation",
                                    "Native Geolocation bridge",
                                    true,
                                    Rc::new(|action: &str, params: Value| Ok(json!({ "ok": true, "capability": "geolocation", "action": action, "params": params }))),
                                );
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .permission("android.permission.ACCESS_FINE_LOCATION")
                    .permission("android.permission.ACCESS_COARSE_LOCATION")
                    .feature("android.hardware.location.gps", false)
                    .javaBridge("GeolocationBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.content.Context;
                            import android.location.LocationManager;

                            /** Auto-generated by @extendedweb/geolocation for Android LocationManager integration. */
                            public final class GeolocationBridge {
                                public static boolean isGpsEnabled(Context ctx) {
                                    LocationManager lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
                                    return lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            String rationale = context != null
                    ? context.getConfigString("iosUsageDescription", "Allow location access for location-aware features.")
                    : "Allow location access for location-aware features.";
            return AloftTargetSpecs.IosSpec.builder()
                    .infoPlist("NSLocationWhenInUseUsageDescription", rationale)
                    .framework("CoreLocation")
                    .swiftBridge("GeolocationBridge.swift", """
                            import Foundation
                            import CoreLocation

                            /// Auto-generated by @extendedweb/geolocation for iOS CoreLocation integration.
                            @objc public final class AloftGeolocationBridge: NSObject {
                                @objc public static func isLocationEnabled() -> Bool {
                                    return CLLocationManager.locationServicesEnabled()
                                }
                            }
                            """)
                    .build();
        }
    }
}
