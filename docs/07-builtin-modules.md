# 07 — Built-In `@extendedweb/*` Module Library (All 23 Modules)

> **Audience:** All levels. Complete catalog and code examples for all **23 first-party modules** (25 exported classes) shipped with Aloft.

Every built-in module is auto-registered via Java SPI (`META-INF/services/io.extendedweb.aloft.lib.modules.AloftModule`) and works seamlessly across **Web**, **Java 25 Server**, **Rust Desktop**, **Android**, and **iOS** (where supported by the target OS). You can also declare them explicitly in `settings.json` or via `aloft add @extendedweb/<name>`.

---

## Master Reference Table

| Module Package | Exported Class(es) | Capability ID | Key Features |
| --- | --- | --- | --- |
| `@extendedweb/websockets` | `WebSockets` | `websockets` | Native RFC 6455 WebSockets on Jetty 12, pub/sub topics, live `::var` sync |
| `@extendedweb/encrypted-api` | `JFluxCrypto` | `encrypted-api` | **Standard JFlux 1.2.1** Encrypted API (RSA-2048 & Post-Quantum ML-KEM-512/768/1024 + HKDF + AES-GCM) |
| `@extendedweb/oauth` | `OAuth` | `oauth` | OAuth 2.0 + PKCE (S256), authorize URL builder, code exchange & refresh |
| `@extendedweb/offline` | `Offline` | `offline` | Connectivity monitor & durable offline mutation replay queue |
| `@extendedweb/camera` | `Camera` | `camera` | Still photo capture, device listing, video stream, QR/barcode scan |
| `@extendedweb/bluetooth` | `Bluetooth` | `bluetooth` | BLE peripheral scan, GATT connect, characteristic read/write/notify |
| `@extendedweb/applinks` | `AppLinks` | `applinks` | iOS Universal Links, Android App Links, custom schemes, deep-link parser |
| `@extendedweb/geolocation` | `Geolocation` | `geolocation` | GPS/network coordinates, continuous `watchPosition`, Haversine distance |
| `@extendedweb/biometrics` | `Biometrics` | `biometrics` | TouchID, FaceID, Android BiometricPrompt, WebAuthn verification |
| `@extendedweb/notifications` | `Notifications`, `Clipboard`, `Share` | `notifications`, `clipboard`, `share` | Local/push OS notifications, system clipboard, native share sheet |
| `@extendedweb/lifecycle` | `Device` | `lifecycle` | Foreground/background hooks, OS/device metadata, haptic feedback |
| `@extendedweb/filesystem` | `FileSystem` | `filesystem` | Path-traversal-safe sandboxed app storage & file picker |
| `@extendedweb/secure-storage` | `SecureStorage` | `secure-storage` | Zeroizing Rust `SecretText`, iOS Keychain, Android EncryptedSharedPreferences |
| `@extendedweb/devtools` | `DevTools` | `devtools` | Runtime capability mock injection (`POST /__aloft/devtools/mock`) & inspector |
| `@extendedweb/intl` | `Intl` | `intl` | Translations (`t`), pluralization, RTL/LTR detection, Unicode bidi isolates, locale formatting |
| `@extendedweb/encoding` | `Encoding` | `encoding` | Base64, Base64URL, Base58 (Bitcoin), Base32 (RFC 4648), Hex, URL, HTML codecs |
| `@extendedweb/crypto` | `Crypto` | `crypto` | JFlux SHA-2/SHA-3, HMAC-SHA256, AES-GCM, RSA, ML-KEM, PBKDF2, Argon2, constant-time compare |
| `@extendedweb/uuid` | `Uuid` | `uuid` | RFC 9562 UUID v4, v5 (SHA-1 namespace), time-ordered v7, NanoID, validator |
| `@extendedweb/pdf` | `Pdf` | `pdf` | Zero-dependency PDF 1.4 creation (`fromText`/`create`), metadata inspect, text extraction |
| `@extendedweb/xml` | `Xml` | `xml` | XXE-hardened XML parser (DOCTYPE disabled), serializer, XPath evaluator, escaping |
| `@extendedweb/bitwise` | `Bitwise` | `bitwise` | Functional bitwise operators (`and`, `or`, `xor`, `not`, shifts, bit/flag helpers, `popcount`) |
| `@extendedweb/csv` | `Csv` | `csv` | RFC 4180 CSV parser & serializer backed by JFlux FastCSV |
| `@extendedweb/shell` | `Shell` | `shell` | Injection-safe subprocess execution (`exec`, `run`), `which`, `env`, `cwd` |

---

## Real-Time, Auth & Encrypted Networking

### `@extendedweb/encrypted-api` (Standard JFlux 1.2.1 Implementation)
Provides end-to-end encrypted API sessions using JFlux 1.2.1's `EncryptedApiCryptoSuite`:
- **Classical:** RSA-2048 OAEP + HKDF-SHA256 + AES-256-GCM
- **Post-Quantum:** NIST FIPS 203 **ML-KEM-512 / ML-KEM-768 / ML-KEM-1024** + HKDF + AES-256-GCM

```aloft
update sendConfidentialReport() {
    var session = JFluxCrypto.handshake({ suite: "ML-KEM-768" })
    var resp = JFluxCrypto.request("/api/reports", { revenue: 420000 })
}
```

### `@extendedweb/oauth` & `@extendedweb/offline`

```aloft
update loginWithProvider() {
    var pkce = OAuth.createPkce()
    var url = OAuth.buildAuthorizeUrl({
        authorizeEndpoint: "https://auth.example.com/authorize",
        clientId: "aloft-app",
        redirectUri: "aloft://auth/callback",
        scope: "openid profile email",
        codeChallenge: pkce.challenge
    })
    AppLinks.openUrl(url)
}

update saveOfflineSafe() {
    if (!Offline.isOnline()) {
        Offline.enqueue("saveDraft", { id: 42, body: "Offline edit" })
    } else {
        Offline.flush()
    }
}
```

---

## Device, Hardware & OS Bridges

```aloft
update captureAndSecure() {
    // Camera
    var photo = Camera.capture({ quality: 0.9, facing: "environment" })

    // Biometrics + Secure Storage (Keychain / Keystore / Zeroizing SecretText)
    var ok = Biometrics.authenticate("Unlock your vault")
    if (ok) {
        SecureStorage.set("vault_key", "super-secret-value")
        Device.haptic("success")
    }

    // Geolocation & Haversine Distance
    var pos = Geolocation.getCurrentPosition({ highAccuracy: true })
    var meters = Geolocation.distanceMeters(37.7749, -122.4194, 34.0522, -118.2437)

    // Clipboard, Notifications & Share Sheet
    Clipboard.writeText("https://extendedweb.io/docs")
    Notifications.show("Copied", "Link copied to clipboard")
    Share.share({ title: "Aloft", url: "https://extendedweb.io" })

    // Sandboxed FileSystem (blocks .. path traversal automatically)
    FileSystem.writeText("notes/todo.txt", "Ship v1.0")
    var content = FileSystem.readText("notes/todo.txt")
}
```

---

## Internationalization, Encoding, Crypto & Data Utilities

### `@extendedweb/intl` (i18n + Bi-Directional RTL/LTR Text)

```aloft
update switchArabic() {
    Intl.setLocale("ar")
    var rtl = Intl.isRtl("ar")                                 // true
    var dir = Intl.direction("ar")                             // "rtl"
    var isolated = Intl.wrapBidi("Aloft 1.0", "ltr")           // Unicode LRI..PDI isolate
    var greeting = Intl.t("welcome", { name: "Ada" })
    var price = Intl.formatCurrency(49.99, "USD", "en-US")     // "$49.99"
}
```

### `@extendedweb/encoding`, `@extendedweb/crypto` & `@extendedweb/uuid`

```aloft
update cryptoDemo() {
    var b64 = Encoding.base64UrlEncode("Aloft Framework")
    var b58 = Encoding.base58Encode("extendedweb")
    var hex = Encoding.hexEncode("hello")

    var digest = Crypto.sha3_256("hello world")
    var pqKeys = Crypto.mlKemKeyPair("ML-KEM-768")
    var mac = Crypto.hmacSha256("secret-key", "payload")

    var idV7 = Uuid.v7()              // Monotonically time-sortable UUID v7
    var idV5 = Uuid.v5("6ba7b810-9dad-11d1-80b4-00c04fd430c8", "extendedweb.io")
    var shortId = Uuid.nanoid(16)
}
```

### `@extendedweb/bitwise` (Bitwise Operations as Pure Functions)

```aloft
update checkPermissions() {
    var READ = 1
    var WRITE = 2
    var ADMIN = 4
    var mask = Bitwise.or(READ, WRITE)          // 3
    mask = Bitwise.setBit(mask, 2)              // 7
    var canAdmin = Bitwise.hasFlag(mask, ADMIN) // true
    var bitsSet = Bitwise.popcount(mask)        // 3
    var bin = Bitwise.toBinary(mask)            // "111"
}
```

### `@extendedweb/pdf`, `@extendedweb/xml`, `@extendedweb/csv` & `@extendedweb/shell`

```aloft
update dataUtilities() {
    // Zero-dependency PDF generation
    var pdf = Pdf.fromText("Invoice #1042", "Total due: $199.00")

    // XXE-hardened XML parsing & XPath
    var doc = Xml.parse("<books><book id='1'>Aloft Guide</book></books>")
    var titles = Xml.xpath("<books><book>Aloft Guide</book></books>", "//book/text()")

    // RFC 4180 CSV via JFlux FastCSV
    var records = Csv.parseObjects("name,role\nAda,admin\nGrace,architect")
    var csvOut = Csv.stringifyObjects(records)

    // Safe subprocess execution (Desktop / Server only, argv-separated)
    var gitBin = Shell.which("git")
    var status = Shell.exec("git", ["status", "--short"])
}
```

---

## Next Step

See how your `.aloft` app and module calls compile into zero-unsafe Rust desktop apps, zero-Material Android APKs, and native iOS XCFrameworks in **[08 — Native Desktop, Android & iOS Compilation](08-native-desktop-mobile.md)**.
