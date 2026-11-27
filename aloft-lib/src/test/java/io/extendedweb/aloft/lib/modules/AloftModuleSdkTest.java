package io.extendedweb.aloft.lib.modules;

import io.extendedweb.aloft.lib.application.config.Module;
import io.extendedweb.aloft.lib.application.config.ModuleList;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class AloftModuleSdkTest {

    static class BluetoothClass extends AloftModuleClass {
        @Override
        public String getName() {
            return "Bluetooth";
        }

        @Override
        public String getNamespace() {
            return "hardware";
        }

        @AloftExport(value = "scan", description = "Scan nearby BLE peripherals")
        public List<String> scanDevices(int timeoutMs) {
            return List.of("BLE-Sensor-" + timeoutMs + "ms", "BLE-Beacon");
        }
    }

    static class XorEncryptedTransport extends AloftEncryptedTransport {
        private final byte key;

        XorEncryptedTransport(byte key) {
            this.key = key;
        }

        @Override
        public String getEndpointPath() {
            return "/state";
        }

        @Override
        protected byte[] decryptPayload(byte[] cipherBytes, String sessionId, Map<String, String> headers) {
            return xor(cipherBytes);
        }

        @Override
        protected byte[] encryptPayload(byte[] plainBytes, String sessionId, Map<String, String> headers) {
            return xor(plainBytes);
        }

        private byte[] xor(byte[] in) {
            byte[] out = new byte[in.length];
            for (int i = 0; i < in.length; i++) out[i] = (byte) (in[i] ^ key);
            return out;
        }

        @Override
        public AloftClientAsset getClientAdapter(AloftModuleContext context) {
            return AloftClientAsset.bundleJs("xor-encrypted-adapter", 10,
                    ctx -> "window.AloftEncryptedTransport = { header: '" + getEncryptionHeaderName() + "' };");
        }
    }

    static class HardwareAndSecurityModule extends AloftModule {
        boolean started = false;
        boolean stopped = false;

        @Override
        public AloftModuleMetadata getMetadata() {
            return AloftModuleMetadata.builder("@extendedweb/demo-suite", "1.2.0")
                    .description("Demo middleware, dynamic JS, encrypted transport, and Bluetooth bridge")
                    .targets(AloftPlatformTarget.WEB, AloftPlatformTarget.ANDROID, AloftPlatformTarget.IOS)
                    .build();
        }

        @Override
        public void onLoad(AloftModuleContext context) {
            super.onLoad(context);
            context.registerService(String.class, "demo-suite-ready");
        }

        @Override
        public void onStart(AloftModuleContext context) {
            super.onStart(context);
            this.started = true;
        }

        @Override
        public void onStop() {
            this.stopped = true;
        }

        @Override
        public List<AloftModuleMiddleware> getMiddleware() {
            return List.of(new AloftModuleMiddleware() {
                @Override public String getName() { return "apiKey"; }
                @Override public int getOrder() { return 20; }
                @Override
                public Outcome handle(RequestContext request) {
                    String expected = getContext().getConfigString("apiKey", "secret");
                    String provided = request.getHeader("X-Api-Key");
                    return expected.equals(provided)
                            ? Outcome.allowWithHeaders(Map.of("X-Auth-Module", "apiKey"))
                            : Outcome.deny(403, "Invalid API key");
                }
            });
        }

        @Override
        public List<AloftClientAsset> getClientAssets(AloftModuleContext context) {
            String wsUrl = context.getConfigString("wsUrl", "wss://example.io/ws");
            return List.of(
                    AloftClientAsset.dynamicJs("demo-realtime-config",
                            ctx -> "window.__ALOFT_WS_URL = '" + wsUrl + "';").withOrder(50)
            );
        }

        @Override
        public List<AloftTransport> getTransports() {
            return List.of(new XorEncryptedTransport((byte) 0x5A));
        }

        @Override
        public List<AloftPlatformBridge> getPlatformBridges() {
            return List.of(new AloftPlatformBridge() {
                @Override public String getCapabilityId() { return "bluetooth"; }
                @Override public List<AloftCapabilityPermission> getRequiredPermissions() {
                    return List.of(AloftCapabilityPermission.bluetooth("Connect to nearby sensors"));
                }
                @Override public AloftModuleClass getAloftClass() { return new BluetoothClass(); }
                @Override public AloftClientAsset getWebBridgeAsset(AloftModuleContext context) {
                    return AloftClientAsset.dynamicJs("web-bluetooth-bridge",
                            ctx -> "window.Aloft.native.bluetooth = { scan: () => navigator.bluetooth.requestDevice({}) };")
                            .withOrder(30);
                }
                @Override public Map<AloftPlatformTarget, String> getNativePluginDescriptors() {
                    return Map.of(
                            AloftPlatformTarget.ANDROID, "io.extendedweb.aloft.android.BluetoothPlugin",
                            AloftPlatformTarget.IOS, "AloftBluetoothPlugin"
                    );
                }
            });
        }

        @Override
        public List<AloftSourceBundle> getAloftSources() {
            return List.of(new AloftSourceBundle(
                    "@extendedweb/demo-suite",
                    "aloft/BluetoothPicker.aloft",
                    "component BluetoothPicker { mount: Button(text: 'Scan Bluetooth') }"
            ));
        }
    }

    @Test
    void javaAddonModuleCapabilitiesAndLifecycle() throws Exception {
        AloftModuleLoader loader = new AloftModuleLoader();
        AloftModuleRegistry registry = new AloftModuleRegistry();
        HardwareAndSecurityModule mod = new HardwareAndSecurityModule();

        loader.registerInstance(mod, null, null, Map.of("apiKey", "top-secret", "wsUrl", "wss://api.extendedweb.io/ws"), registry);
        registry.startAll();

        assertTrue(mod.started);
        assertEquals(Optional.of("demo-suite-ready"), mod.getContext().getService(String.class));

        // 1. Exported Java class + @AloftExport auto-coercion
        AloftModuleClass bt = registry.findClass("Bluetooth").orElseThrow();
        assertSame(bt, registry.findClass("hardware.Bluetooth").orElseThrow());
        assertTrue(bt.getExportedMethods().containsKey("scan"));
        Object scanned = bt.invoke("scan", "2500"); // String coerced to int
        assertEquals(List.of("BLE-Sensor-2500ms", "BLE-Beacon"), scanned);

        // 2. Named middleware (through apiKey)
        AloftModuleMiddleware mw = registry.findMiddleware("apiKey").orElseThrow();
        AloftModuleMiddleware.RequestContext badReq = new AloftModuleMiddleware.RequestContext(
                "POST", "/state", "s1", null, null, false, true, Map.of("X-Api-Key", "wrong"), Map.of());
        assertFalse(mw.handle(badReq).isAllowed());
        assertEquals(403, mw.handle(badReq).getStatusCode());

        AloftModuleMiddleware.RequestContext goodReq = new AloftModuleMiddleware.RequestContext(
                "POST", "/state", "s1", "u1", "admin", true, true, Map.of("x-api-key", "top-secret"), Map.of());
        AloftModuleMiddleware.Outcome ok = mw.handle(goodReq);
        assertTrue(ok.isAllowed());
        assertEquals("apiKey", ok.getResponseHeaders().get("X-Auth-Module"));

        // 3. Dynamic JS assets (ordered: transport adapter 10 -> bridge 30 -> dynamic config 50)
        List<AloftClientAsset> assets = registry.getClientAssets();
        assertEquals(3, assets.size());
        assertEquals("xor-encrypted-adapter", assets.get(0).getId());
        assertEquals("web-bluetooth-bridge", assets.get(1).getId());
        assertEquals("demo-realtime-config", assets.get(2).getId());
        assertTrue(assets.get(2).render(mod.getContext()).contains("wss://api.extendedweb.io/ws"));

        // 4. Encrypted transport encode/decode round-trip
        AloftTransport transport = registry.findTransport("encrypted-api").orElseThrow();
        byte[] plain = "{\"route\":\"/dashboard\"}".getBytes(StandardCharsets.UTF_8);
        byte[] cipher = transport.encodeOutbound(plain, Map.of("X-Aloft-Encrypted", "true"), "s1");
        assertFalse(Arrays.equals(plain, cipher));
        byte[] decoded = transport.decodeInbound(cipher, Map.of("X-Aloft-Encrypted", "true"), "s1");
        assertArrayEquals(plain, decoded);

        // 5. Platform bridge permissions per target
        List<AloftCapabilityPermission> androidPerms = registry.getRequiredPermissions(AloftPlatformTarget.ANDROID);
        assertEquals(1, androidPerms.size());
        assertEquals("android.permission.BLUETOOTH_CONNECT", androidPerms.get(0).getPlatformKey(AloftPlatformTarget.ANDROID));
        assertEquals("NSBluetoothAlwaysUsageDescription", androidPerms.get(0).getPlatformKey(AloftPlatformTarget.IOS));

        // 6. Bundled .aloft sources
        assertEquals(1, registry.getAllAloftSources().size());
        assertTrue(registry.getAllAloftSources().get(0).getSource().contains("BluetoothPicker"));

        registry.stopAll();
        assertTrue(mod.stopped);
    }

    @Test
    void pureAloftCommunityPackageDiscoveryAndConfigParsing(@TempDir Path tempProject) throws Exception {
        // Create aloft_modules/@community/charts with aloft-module.json + .aloft files (no Java required)
        Path pkgDir = tempProject.resolve("aloft_modules/@community/charts");
        Files.createDirectories(pkgDir.resolve("aloft"));
        Files.writeString(pkgDir.resolve("aloft-module.json"), """
                {
                  "id": "@community/charts",
                  "version": "2.1.0",
                  "description": "Pure .aloft chart components",
                  "targets": ["web", "desktop"],
                  "aloftRoot": "aloft"
                }
                """);
        Files.writeString(pkgDir.resolve("aloft/LineChart.aloft"),
                "component LineChart { mount: Card(title: 'Line Chart') }\n");

        AloftModuleLoader loader = new AloftModuleLoader();
        AloftModuleRegistry registry = loader.loadAll(null, tempProject);

        AloftModuleRegistry.LoadedModule loaded = registry.findModule("@community/charts").orElseThrow();
        assertTrue(loaded.isPureAloft());
        assertEquals("2.1.0", loaded.metadata().getVersion());
        assertTrue(loaded.metadata().supportsTarget(AloftPlatformTarget.WEB));
        assertFalse(loaded.metadata().supportsTarget(AloftPlatformTarget.IOS));
        assertEquals(1, registry.getAllAloftSources().size());
        assertEquals("@community/charts/aloft/LineChart.aloft", registry.getAllAloftSources().get(0).getVirtualFileName());

        // Verify settings.json "modules" + "registry" parsing
        JSONObject settings = (JSONObject) new JSONParser().parse("""
                {
                  "registry": { "url": "https://registry.extendedweb.io", "dir": "aloft_modules" },
                  "modules": {
                    "@community/charts": "^2.0.0",
                    "local-camera": { "path": "./modules/camera", "config": { "resolution": "1080p" } }
                  }
                }
                """);
        ModuleList moduleList = ModuleList.fromJson(settings.get("modules"), settings.get("registry"));
        assertEquals("https://registry.extendedweb.io", moduleList.getRegistryUrl());
        assertEquals(2, moduleList.getModules().size());
        Module cam = moduleList.findById("local-camera").orElseThrow();
        assertEquals("local", cam.getSource());
        assertEquals("./modules/camera", cam.getPath());
        assertEquals("1080p", cam.getConfig().get("resolution"));
    }
}
