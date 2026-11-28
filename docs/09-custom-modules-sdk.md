# 09 — Authoring & Distributing Custom Modules (Java, `.aloft`, Hybrid)

> **Audience:** Advanced full-stack and SDK engineers extending Aloft with reusable UI components, server middleware, custom transports, or native hardware bridges.

---

## Module Types

Aloft supports three first-class module formats:

| Type | Contains | Best For |
| --- | --- | --- |
| **`aloft`** | Pure `.aloft` components, elements, themes, models, and `aloft-module.json` | UI kits, chart components, form blocks, design themes |
| **`java`** | Compiled Java 25 JAR implementing `AloftModule` (loaded via Java `ServiceLoader` SPI) | Backend middleware, RPC transports, crypto/data engines |
| **`hybrid`** | Both `.aloft` UI components AND Java `AloftModule` + Web/Rust/Android/iOS bridges | Full-stack plugins (e.g., Stripe checkout, NFC scanner, custom auth) |

---

## Quick Start: Scaffold a Module

```bash
# Pure .aloft component library
aloft module new --name @acme/charts --type aloft --out ./acme-charts

# Java or Hybrid full-stack + cross-platform module
aloft module new --name @acme/nfc --type hybrid --out ./acme-nfc
```

Install a module into any Aloft project:

```bash
# Install from local directory, local JAR, or built-in @extendedweb/* package
aloft add ./acme-charts
aloft add ./acme-nfc/target/acme-nfc-1.0.0.jar
aloft add @extendedweb/intl

# Reconcile all modules in settings.json & verify SHA-256 lockfile integrity
aloft install

# Inspect active modules and capabilities
aloft module list

# Remove a module cleanly
aloft remove @acme/charts
```

Every installation updates `settings.json`, unpacks assets into `aloft_modules/`, and writes deterministic SHA-256 checksums into **`aloft-lock.json`**.

---

## Java Module SDK (`io.extendedweb.aloft.lib.modules`)

Add `io.extendedweb.aloft:lib:1.0` as a Maven dependency and implement `AloftModule`:

### 1. Register via Java SPI

Create `src/main/resources/META-INF/services/io.extendedweb.aloft.lib.modules.AloftModule`:

```text
com.acme.nfc.NfcAloftModule
```

### 2. Implement `AloftModule`

```java
package com.acme.nfc;

import io.extendedweb.aloft.lib.modules.*;
import java.util.List;
import java.util.Map;

public class NfcAloftModule extends AloftModule {

    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder("@acme/nfc", "1.0.0")
                .description("Cross-platform NFC tag reader & writer")
                .author("Acme Engineering")
                .license("MIT")
                .build();
    }

    @Override
    public List<AloftModuleClass> getExportedClasses() {
        return List.of(new NfcApi());
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new NfcPlatformBridge());
    }

    public static final class NfcApi extends AloftModuleClass {
        @Override
        public String getClassName() {
            return "Nfc";
        }

        @AloftExport("parseNdef")
        public Map<String, Object> parseNdef(String hexPayload) {
            return Map.of("ok", true, "bytes", hexPayload.length() / 2);
        }
    }
}
```

### 3. Add Cross-Platform Bridges (`AloftPlatformBridge`)

Override any subset of Web, Rust, Android, and iOS specs — the compiler automatically injects permissions, Gradle dependencies, `Info.plist` usage descriptions, Rust crate deps, and bridge code into the generated targets:

```java
public static final class NfcPlatformBridge extends AloftPlatformBridge {

    @Override
    public String getCapabilityId() {
        return "nfc";
    }

    @Override
    public List<AloftCapabilityPermission> getRequiredPermissions() {
        return List.of(
            AloftCapabilityPermission.custom("nfc", "Scan NFC tags")
                .android("android.permission.NFC")
                .ios("NFCReaderUsageDescription")
        );
    }

    @Override
    public AloftTargetSpecs.WebSpec getWebSpec(AloftModuleContext ctx) {
        return AloftTargetSpecs.WebSpec.builder()
            .bridgeJs("window.Aloft.native.nfc = { scan: async () => new NDEFReader().scan() };")
            .build();
    }

    @Override
    public AloftTargetSpecs.AndroidSpec getAndroidSpec(AloftModuleContext ctx) {
        return AloftTargetSpecs.AndroidSpec.builder()
            .permission("android.permission.NFC")
            .feature("android.hardware.nfc", false)
            .bridgeClass("NfcBridge", """
                package __ALOFT_ANDROID_PKG__.capabilities;
                import android.content.Context;
                public final class NfcBridge {
                    public static boolean isAvailable(Context ctx) {
                        return ctx != null && ctx.getPackageManager().hasSystemFeature("android.hardware.nfc");
                    }
                }
                """)
            .build();
    }

    @Override
    public AloftTargetSpecs.IosSpec getIosSpec(AloftModuleContext ctx) {
        return AloftTargetSpecs.IosSpec.builder()
            .framework("CoreNFC")
            .infoPlist("NFCReaderUsageDescription", "Read NFC tags")
            .swiftBridge("AloftNfcBridge.swift", """
                import Foundation
                import CoreNFC
                @objc public final class AloftNfcBridge: NSObject {
                    @objc public static func isAvailable() -> Bool {
                        return NFCNDEFReaderSession.readingAvailable
                    }
                }
                """)
            .build();
    }
}
```

### 4. Custom `through` Route Middleware & HTTP Routes

- Return `AloftModuleMiddleware` from `getMiddleware()` to register new `through <name>` route guards (e.g., `through apiKey` or `through rateTier:pro`).
- Return `AloftModuleRoute` from `getRoutes()` to mount custom HTTP endpoints (webhooks, OAuth callbacks, asset endpoints).
- Return `AloftClientAsset` (`staticJs`, `dynamicJs`, `staticCss`, `dynamicCss`) from `getClientAssets()` to inject browser scripts or styles automatically into every compiled page.
- Return `AloftTransport` or `AloftEncryptedTransport` from `getTransports()` to mount RFC 6455 WebSocket push channels or encrypted RPC envelopes on `AloftHttpServer`.

---

## Next Step

Harden and deploy your application to production in **[10 — Security & Production Deployment](10-security-and-production.md)**.
