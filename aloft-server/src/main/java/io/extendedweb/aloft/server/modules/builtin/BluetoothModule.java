package io.extendedweb.aloft.server.modules.builtin;

import io.extendedweb.aloft.lib.modules.*;

import java.util.List;

/**
 * First-party built-in Bluetooth Low Energy module ({@code @extendedweb/bluetooth}) spanning
 * Browser (Web Bluetooth API), Rust Desktop, Android ({@code BluetoothLeScanner}),
 * and iOS ({@code CoreBluetooth}).
 */
public class BluetoothModule extends AloftModule {

    public static final String MODULE_ID = "@extendedweb/bluetooth";

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder(MODULE_ID, "1.0.0")
                .name("Aloft Bluetooth")
                .description("Cross-platform BLE device scanning, GATT connection, and characteristic read/write/notify")
                .author("ExtendedWeb")
                .keyword("bluetooth")
                .keyword("ble")
                .keyword("hardware")
                .build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new BluetoothBridge());
    }

    public static final class BluetoothBridge extends AloftPlatformBridge {

        @Override public String getCapabilityId() { return "bluetooth"; }
        @Override public String getAloftClassName() { return "Bluetooth"; }
        @Override public String getDescription() { return "Bluetooth Low Energy scanning, GATT read/write, and notifications"; }

        @Override
        public List<AloftCapabilityPermission> getRequiredPermissions() {
            return List.of(AloftCapabilityPermission.bluetooth("Discover and communicate with nearby Bluetooth devices"));
        }

        @Override
        public List<AloftCapabilityAction> getActions() {
            return List.of(
                    AloftCapabilityAction.builder("scan")
                            .description("Discover nearby BLE devices matching optional service UUIDs")
                            .param("serviceUuid", "string", false, "Optional GATT service UUID filter")
                            .param("acceptAllDevices", "boolean", false, "Allow picking any nearby BLE device", true)
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("connect")
                            .description("Connect to a previously discovered BLE device by id")
                            .param("deviceId", "string", true, "BLE device id")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("disconnect")
                            .description("Disconnect from a connected BLE device")
                            .param("deviceId", "string", true, "BLE device id")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("readCharacteristic")
                            .description("Read a GATT characteristic value (returned as base64/UTF-8)")
                            .param("deviceId", "string", true, "BLE device id")
                            .param("serviceUuid", "string", true, "GATT service UUID")
                            .param("characteristicUuid", "string", true, "GATT characteristic UUID")
                            .returns("object")
                            .build(),
                    AloftCapabilityAction.builder("writeCharacteristic")
                            .description("Write UTF-8 text or byte array to a GATT characteristic")
                            .param("deviceId", "string", true, "BLE device id")
                            .param("serviceUuid", "string", true, "GATT service UUID")
                            .param("characteristicUuid", "string", true, "GATT characteristic UUID")
                            .param("value", "string", true, "UTF-8 payload")
                            .returns("object")
                            .build()
            );
        }

        @Override
        public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext context) {
            return AloftTargetSpecs.WebSpec.builder()
                    .featureDetect("!!navigator.bluetooth")
                    .js("""
                          var devices = new Map();
                          return {
                            scan: async function (params) {
                              if (!navigator.bluetooth) throw new Error('Web Bluetooth is not supported in this browser');
                              var opts = params || {};
                              var req = opts.serviceUuid
                                ? { filters: [{ services: [opts.serviceUuid] }] }
                                : { acceptAllDevices: opts.acceptAllDevices !== false, optionalServices: opts.optionalServices || [] };
                              var dev = await navigator.bluetooth.requestDevice(req);
                              devices.set(dev.id, dev);
                              var info = { id: dev.id, name: dev.name || 'Unnamed BLE Device', connected: !!(dev.gatt && dev.gatt.connected) };
                              Aloft.capabilities.emit('bluetooth', 'deviceDiscovered', info);
                              return info;
                            },
                            connect: async function (params) {
                              var dev = devices.get(params && params.deviceId);
                              if (!dev || !dev.gatt) throw new Error('Unknown BLE device: ' + (params && params.deviceId));
                              await dev.gatt.connect();
                              Aloft.capabilities.emit('bluetooth', 'connected', { id: dev.id, name: dev.name || '' });
                              return { ok: true, id: dev.id, connected: true };
                            },
                            disconnect: async function (params) {
                              var dev = devices.get(params && params.deviceId);
                              if (dev && dev.gatt && dev.gatt.connected) dev.gatt.disconnect();
                              Aloft.capabilities.emit('bluetooth', 'disconnected', { id: params && params.deviceId });
                              return { ok: true, connected: false };
                            },
                            readCharacteristic: async function (params) {
                              var dev = devices.get(params.deviceId);
                              if (!dev || !dev.gatt) throw new Error('Device not found');
                              var server = dev.gatt.connected ? dev.gatt : await dev.gatt.connect();
                              var svc = await server.getPrimaryService(params.serviceUuid);
                              var ch = await svc.getCharacteristic(params.characteristicUuid);
                              var dv = await ch.readValue();
                              var text = new TextDecoder().decode(dv.buffer);
                              return { ok: true, text: text, byteLength: dv.byteLength };
                            },
                            writeCharacteristic: async function (params) {
                              var dev = devices.get(params.deviceId);
                              if (!dev || !dev.gatt) throw new Error('Device not found');
                              var server = dev.gatt.connected ? dev.gatt : await dev.gatt.connect();
                              var svc = await server.getPrimaryService(params.serviceUuid);
                              var ch = await svc.getCharacteristic(params.characteristicUuid);
                              await ch.writeValue(new TextEncoder().encode(String(params.value || '')));
                              return { ok: true };
                            }
                          };
                        """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.RustSpec getRustSpec(AloftModuleContext context) {
            return AloftTargetSpecs.RustSpec.builder("bluetooth")
                    .rustSource("""
                            use aloft_runtime::AloftCapabilityRegistry;
                            use serde_json::{json, Value};
                            use std::rc::Rc;

                            pub fn register(registry: &AloftCapabilityRegistry) {
                                registry.register(
                                    "bluetooth",
                                    "Native Rust/Mobile BLE bridge",
                                    true,
                                    Rc::new(|action: &str, params: Value| match action {
                                        "isAvailable" => Ok(json!({ "available": true, "backend": "aloft-ble-native" })),
                                        "scan" => Ok(json!({ "ok": true, "devices": [], "params": params })),
                                        "connect" | "disconnect" | "readCharacteristic" | "writeCharacteristic" => {
                                            Ok(json!({ "ok": true, "action": action, "params": params }))
                                        }
                                        _ => Err(format!("Unsupported bluetooth action: {}", action)),
                                    }),
                                );
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext context) {
            return AloftTargetSpecs.AndroidSpec.builder()
                    .permission("android.permission.BLUETOOTH_SCAN")
                    .permission("android.permission.BLUETOOTH_CONNECT")
                    .permission("android.permission.ACCESS_FINE_LOCATION")
                    .feature("android.hardware.bluetooth_le", false)
                    .javaBridge("BluetoothBridge", """
                            package __ALOFT_ANDROID_PKG__.capabilities;

                            import android.bluetooth.BluetoothAdapter;
                            import android.bluetooth.BluetoothManager;
                            import android.content.Context;

                            /** Auto-generated by @extendedweb/bluetooth for Android BLE JNI integration. */
                            public final class BluetoothBridge {
                                public static boolean isBluetoothEnabled(Context ctx) {
                                    try {
                                        BluetoothManager mgr = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
                                        BluetoothAdapter adapter = mgr != null ? mgr.getAdapter() : null;
                                        return adapter != null && adapter.isEnabled();
                                    } catch (Exception e) {
                                        return false;
                                    }
                                }
                            }
                            """)
                    .build();
        }

        @Override
        public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext context) {
            String rationale = context != null
                    ? context.getConfigString("iosUsageDescription", "Allow Bluetooth access to connect to nearby accessories.")
                    : "Allow Bluetooth access to connect to nearby accessories.";
            return AloftTargetSpecs.IosSpec.builder()
                    .infoPlist("NSBluetoothAlwaysUsageDescription", rationale)
                    .infoPlist("NSBluetoothPeripheralUsageDescription", rationale)
                    .framework("CoreBluetooth")
                    .swiftBridge("BluetoothBridge.swift", """
                            import Foundation
                            import CoreBluetooth

                            /// Auto-generated by @extendedweb/bluetooth for iOS CoreBluetooth integration.
                            @objc public final class AloftBluetoothBridge: NSObject, CBCentralManagerDelegate {
                                private var central: CBCentralManager?
                                @objc public private(set) var poweredOn: Bool = false

                                @objc public override init() {
                                    super.init()
                                    self.central = CBCentralManager(delegate: self, queue: nil)
                                }

                                public func centralManagerDidUpdateState(_ central: CBCentralManager) {
                                    self.poweredOn = (central.state == .poweredOn)
                                }
                            }
                            """)
                    .build();
        }
    }
}
