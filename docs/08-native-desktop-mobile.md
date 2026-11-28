# 08 — Native Desktop (Rust), Android & iOS Compilation

> **Audience:** Intermediate → Advanced engineers shipping native desktop and mobile binaries directly from `.aloft`.

Aloft does **not** wrap your app in Electron, WebViews, or Chromium. Instead, `RustNativeEmitter` compiles your `.aloft` components, themes, universal classes, and module calls into a single memory-safe Rust crate powered by **`aloft-runtime`** (`aloft-native-rs`).

---

## Architecture of `aloft-runtime`

- **`#![forbid(unsafe_code)]`**: 100% memory-safe Rust across both `aloft-runtime` and every generated native app crate.
- **Layout & Rendering:** `taffy` (W3C Flexbox & CSS Grid) + `cosmic-text` (HarfBuzz/Swash selectable text & RTL/bidi shaping) + `tiny-skia` (anti-aliased vector controls & SVG icons) + `winit` / `softbuffer`.
- **Networking & Secrets:** TLS 1.3 via `rustls` (`AloftRpcClient`) and zeroizing secret buffers (`SecretText`).
- **Hardened Release Profiles:** Generated `.cargo/config.toml` enables PIE, full RELRO (`-Wl,-z,relro,-z,now`), NX stack (`-Wl,-z,noexecstack`), Windows NXCOMPAT/DYNAMICBASE, fat LTO, overflow checks, and symbol stripping.

---

## Separate `::project` per Native Build Type

When your desktop, Android, and iOS builds need different routes, entry pages, window titles, or bundle identifiers, define dedicated `::project` files using `target:` (or `buildType:`):

```aloft
::project DesktopApp {
    target: desktop
    name: "Acme Studio"
    version: "1.0.0"
    routes: DesktopRoutes
    theme: BrandTheme
    backendUrl: "https://api.acme.example"
}
```

```aloft
::project AndroidApp {
    target: android
    name: "Acme Mobile"
    version: "1.0.0"
    routes: MobileRoutes
    theme: BrandTheme
    backendUrl: "https://api.acme.example"
}
```

Supported native targets are `desktop`, `android`, `ios`, and `mobile` (shared fallback for both Android and iOS). When distinct native `::project` declarations exist, `AloftBuildOrchestrator` writes isolated crates (`dist/native-desktop/`, `dist/native-android/`, `dist/native-ios/`). If only one shared `::project` exists, all native targets share `dist/native/`.

> **Reminder:** Docker is **not** a `::project` build type — it is a rapid deployment export of your Java 25 `backend` server app. See **[10 — Security & Production Deployment](10-security-and-production.md)**.

---

## Compiling `.aloft` Module Calls to Native Rust

Every call to a built-in `@extendedweb/*` module class in `.aloft` compiles automatically inside `RustAstEmitter`:

```aloft
update runNative() {
    var photo = Camera.capture({ quality: 0.9 })
    var mask = Bitwise.setBit(5, 1)
    AppLinks.openUrl("https://extendedweb.io")
}
```

Emitted Rust (in `src/ui/<component>.rs`):

```rust
let mut photo = ctx.capabilities.invoke("camera", "capture", AloftRt::obj(vec![("quality", json!(0.9))])).unwrap_or(Value::Null);
let mut mask = ctx.capabilities.invoke("bitwise", "setBit", AloftRt::obj(vec![("value", json!(5)), ("bit", json!(1)), ("args", Value::Array(vec![json!(5), json!(1)]))])).unwrap_or(Value::Null);
let _ = ctx.capabilities.invoke("applinks", "openUrl", AloftRt::obj(vec![("url", json!("https://extendedweb.io")), ("args", Value::Array(vec![json!("https://extendedweb.io")]))])).unwrap_or(Value::Null);
```

At startup, `build_scene(...)` calls `crate::capabilities::register_all(&scene.ctx.capabilities)` so module-contributed native Rust handlers (`AloftTargetSpecs.RustSpec`) override the default runtime hooks automatically.

---

## Desktop Builds (Windows, Linux, macOS)

Enable desktop targets in `settings.json` or via CLI flags:

```bash
aloft build --targets desktop --out ./dist
```

Generated layout in `dist/native/`:

```text
dist/native/
├── Cargo.toml
├── .cargo/config.toml
├── src/
│   ├── lib.rs                 # Shared scene builder (Desktop + Android + iOS)
│   ├── main.rs                # Native window + headless preview + --open-url CLI
│   ├── classes/               # Compiled universal .aloft classes
│   ├── ui/                    # Compiled components & pages
│   └── capabilities/          # Module Rust bridges registered via register_all()
└── packaging/
    ├── windows/               # build-windows-exe.sh (MinGW cross) & build-windows-exe.ps1
    ├── linux/                 # AppImage (AppDir + .desktop + SVG), build-deb.sh, build-rpm.sh
    └── macos/                 # build-macos-universal.sh (arm64 + x86_64 lipo .app bundle)
```

### Useful Runtime CLI Flags on Generated Desktop Binaries

```bash
# Connect to a custom backend URL
./my-app --backend https://api.example.com

# Launch directly into a deep link or specific route
./my-app --open-url "aloft://app/dashboard"
./my-app --route "/login" --dark

# Render a deterministic headless PNG screenshot (great for visual regression CI!)
./my-app --render-preview preview.png --width 1280 --height 800 --scale 2.0
```

---

## Android Builds (Zero Material / Zero AppCompat + JNI Bridges)

```bash
aloft build --targets android --out ./dist
```

Aloft generates a lightweight, **zero-Material / zero-AppCompat** Android Gradle project under `dist/native/mobile/android/`:

- **`AloftNativeActivity.java`**: Subclasses `android.app.NativeActivity` directly, boots `lib<crate>.so` via `cargo-ndk`, captures incoming Android App Links (`onCreate` / `onNewIntent`), and exposes `invokeCapability(capability, action, paramsJson)` & `getInitialDeepLink()` for Rust JNI.
- **`capabilities/AloftCapabilityDispatcher.java`**: Unified JSON-in/JSON-out dispatcher wired to every generated module bridge (`CameraBridge`, `BluetoothBridge`, `AppLinksBridge`, `GeolocationBridge`, `BiometricsBridge`, `FileSystemBridge`, `SecureStorageBridge`, `OAuthBridge`, etc.).
- **`AndroidManifest.xml`**: Automatically aggregates every `<uses-permission>`, `<uses-feature>`, and App Links `<intent-filter>` declared by installed modules via `AloftCapabilityPermission` and `AloftTargetSpecs.AndroidSpec`.

Build the native `.so` libraries and APK:

```bash
cd dist/native
./mobile/android/build-android-apk.sh
cd mobile/android && ./gradlew assembleRelease
```

---

## iOS Builds (`.xcframework` + Swift C-FFI)

```bash
aloft build --targets ios --out ./dist
```

Generated under `dist/native/mobile/ios/`:

- **`Info.plist`**: Automatically populated with `NSCameraUsageDescription`, `NSBluetoothAlwaysUsageDescription`, `NSFaceIDUsageDescription`, `NSLocationWhenInUseUsageDescription`, and `CFBundleURLTypes` from your active modules.
- **`Entitlements.plist`**: Automatically includes `com.apple.developer.associated-domains` for Universal Links when `@extendedweb/applinks` is configured.
- **`Sources/Capabilities/AloftCapabilityDispatcher.swift` + `AloftCapabilitiesFFI.h`**:
  - Exports C-ABI functions (`@_cdecl("aloft_ios_invoke_capability")`, `@_cdecl("aloft_ios_free_string")`, `@_cdecl("aloft_ios_get_initial_url")`) routing cleanly into generated Swift bridges (`AloftCameraBridge`, `AloftAppLinksBridge`, `AloftBiometricsBridge`, `AloftSecureStorageBridge`, `AloftLifecycleBridge`, etc.).
- **`project.yml`** (XcodeGen) & **`build-ios-xcframework.sh`** for arm64 device + Simulator `.xcframework` packaging.

---

## Next Step

Want to build your own reusable `.aloft` library or cross-platform Java/Rust/Android/iOS plugin? Continue to **[09 — Authoring Custom Modules](09-custom-modules-sdk.md)**.
