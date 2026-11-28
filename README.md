<p align="center">
  <img src="aloft_icon_sm.png" alt="Aloft Logo" width="96" />
</p>

<h1 align="center">Aloft</h1>

<p align="center">
  <strong>A unified full-stack programming language, AOT multi-target compiler, OS UI design system, and native IDE.</strong>
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPLv3-blue.svg" alt="License: GPLv3" /></a>
  <img src="https://img.shields.io/badge/Java-25-orange.svg" alt="Java 25" />
  <img src="https://img.shields.io/badge/Rust-1.80%2B-black.svg" alt="Rust" />
  <img src="https://img.shields.io/badge/Jetty-12%20Core-green.svg" alt="Jetty 12" />
  <img src="https://img.shields.io/badge/Package-io.extendedweb.aloft-blueviolet.svg" alt="io.extendedweb.aloft" />
</p>

---

**Aloft** (`.aloft`) is a single-language full-stack framework where models, queries, universal classes, server callables, reactive UI components, pages, routes, middleware, and themes are written together and compiled ahead-of-time (AOT) to **Web SPA**, **Java 25 + Jetty 12 Backend**, **Rust Native Desktop**, **Android**, **iOS**, and **Docker**.

---

## Highlights

- **Unified `.aloft` Language**: Declare `model`, `query`, `class`, `::callable`, `component`, `element`, `theme`, `::page`, `::routes`, and `::project` in one clean object-oriented syntax (`io.extendedweb.aloft`).
- **Aloft OS UI (84 Built-In Elements)**: Framework-agnostic UI elements powered by Radix 12-step OKLCH color scales, light/dark themes, Windows 11 desktop ergonomics, and macOS/iOS polish — with zero CSS classes in `.aloft` source and a swappable `StyleModule`.
- **Reactive SPA + State Protocol (`/state`)**:
  - `mount()` for component replacement (inside both components and pages) and `goto` / `<Link>` for client-side page transitions.
  - Minimal web-only `localStorage` HTML view caching with SHA-256 content hashes.
  - Session-linked static model variables (`::var`, e.g. `*::name` on `User`) with zero redundant fetches and native automatic re-rendering everywhere `${User::name}` is referenced (no per-component boilerplate listeners).
  - Reactive templates (`${User::name}`), conditional visibility (`show` / `visibleIf`), and list rendering (`repeat` / `forEach` + `as`) across Web and Rust native runtimes.
  - Built-in `through` route middleware (`auth`, `guest`, `admin`, `role:<name>`, and custom module middleware) with HttpOnly `aloft_session` cookies, `login(user)`, and `logout()`.
- **23 Built-In `@extendedweb/*` Modules & Module SDK**:
  - Extend Aloft in Java via `aloft-lib` (`AloftModule`, `@AloftExport`, `AloftModuleMiddleware`, `AloftClientAsset`, `AloftTransport`, `AloftEncryptedTransport`, `AloftPlatformBridge`, `AloftCapabilityPermission`) or distribute pure-`.aloft` packages with deterministic `aloft-lock.json` integrity hashes.
  - Ships with **23 built-in first-party modules** covering RFC 6455 WebSockets, **JFlux 1.2.1 Encrypted API** (RSA-2048 & Post-Quantum ML-KEM-512/768/1024 + HKDF + AES-GCM), Intl/RTL bidi text, Encoding, Crypto, UUID v4/v5/v7, PDF, XML/XPath, Bitwise, CSV, Shell, OAuth PKCE, Offline queue, Camera, Bluetooth, App Links, Geolocation, Biometrics, Notifications/Clipboard/Share, Device/Lifecycle, Sandboxed FileSystem, SecureStorage, and DevTools.
- **Native Rust, Android JNI & iOS Swift FFI**: Compiles `.aloft` UI and module calls directly into `#![forbid(unsafe_code)]` Rust (`aloft-runtime`), zero-Material Android (`AloftNativeActivity` + `AloftCapabilityDispatcher`), and iOS `.xcframework` (`@_cdecl("aloft_ios_invoke_capability")`).
- **Production Database & HTTP Hardening**: Versioned `_aloft_migrations` (`aloft migrate [up|status|rollback]`), Jetty 12 Core + JDK 25 Virtual Threads, HTTP/2, TLS 1.3, per-IP rate limiting, configurable CORS preflight, and opt-in double-submit CSRF protection.
- **A.IDE (`aide`)**: Native Rust IDE with `.aloft` & Java 25 LSP autocomplete (84 UI elements + all 23 `@extendedweb/*` modules), embedded PTY terminal, `Ctrl+P` fuzzy quick-open, multi-device live simulator, and a collapsible **DevTools & Capabilities Drawer** (LTR/RTL toggle, deep link simulator, hardware mock presets).

---

## Documentation

Browse the complete **[Aloft Documentation Handbook](docs/README.md)** — structured progressively from beginner tutorials to advanced native & production architecture:

| Track | Guides |
| --- | --- |
| **Start Here (Beginners)** | [01 — Getting Started](docs/01-getting-started.md) · [02 — First Full-Stack App Tutorial](docs/02-first-app-tutorial.md) · [03 — `.aloft` Language Guide](docs/03-language-guide.md) · [04 — Aloft OS UI & Theming](docs/04-ui-and-theming.md) |
| **Full-Stack Engineering** | [05 — Models, ORM & Migrations](docs/05-models-database-migrations.md) · [06 — Routing, Auth & `/state`](docs/06-routing-auth-reactivity.md) · [07 — All 23 `@extendedweb/*` Modules](docs/07-builtin-modules.md) · [10 — Security & Production](docs/10-security-and-production.md) |
| **Native, Mobile & SDK** | [08 — Rust Desktop, Android & iOS](docs/08-native-desktop-mobile.md) · [09 — Custom Modules SDK](docs/09-custom-modules-sdk.md) · [11 — A.IDE (`aide`) Guide](docs/11-aide-ide-guide.md) · [12 — CLI & `settings.json` Reference](docs/12-cli-and-config-reference.md) |

---

## Example `.aloft` Application

```aloft
theme AppTheme {
    primary: '#2563eb'
}

model User {
    id int
    *::name string      // * = required, :: = session-linked static variable
    *email string       // * = required
    (password) string   // (var_name) = private / hidden from clients & JSON
    role string = "member"
}

component AccountHeader {
    mount: Navbar(
        brand: 'Aloft Portal',
        end: Row(children: [
            // ${User::name} syncs automatically across views & tabs via the session — no per-component listener needed
            Text(text: 'Signed in as ${User::name}'),
            Button(text: 'Sign Out', onClick: 'signOut')
        ])
    )

    update signOut() {
        logout();
        goto '/login';
    }
}

::page DashboardPage through auth {
    title: 'Dashboard'
    child: Container(children: [
        AccountHeader(),
        Card(title: 'Welcome back, ${User::name}')
    ])
}

::routes default {
    DashboardPage: /dashboard
}

::project PortalApp {
    theme: AppTheme
    routes: [ default ]
}
```

---

## Repository Layout

| Directory | Description |
| --- | --- |
| [`aloft-lib`](aloft-lib/) | Core Java runtime library, 84 UI elements, `StyleModule` / `DefaultModule` (Aloft OS UI), JFlux ORM models, and the **Aloft Module SDK** (`io.extendedweb.aloft.lib.modules`). |
| [`aloft-server`](aloft-server/) | ANTLR4 `.aloft` compiler, Jetty 12 Core HTTP/2 + TLS 1.3 + RFC 6455 WebSocket engine, `DebugServer` with HMR, AOT multi-target emitters, `@extendedweb/websockets`, and package manager CLI. |
| [`aloft-bridge`](aloft-bridge/) | Shared reactive state, style resolution, JSON, and native renderer bridge contracts. |
| [`aloft-cli`](aloft-cli/) | Legacy CLI scaffolding utilities. |
| [`aloft-native-rs`](aloft-native-rs/) | Native Rust UI runtime and reactive DOM/style engine for desktop targets. |
| [`aide`](aide/) | Native Rust **A.IDE** editor with LSP autocomplete, PTY shell, `Ctrl+P` quick-open, and live simulator. |
| [`bin`](bin/) | Cross-platform `aloft` (`bin/aloft` & `bin/aloft.cmd`) CLI entrypoints. |
| [`docs`](docs/README.md) | Complete beginner-to-advanced Aloft documentation handbook (12 guides). |
| [`aloft-docs`](aloft-docs/) | Docusaurus documentation site scaffold. |
| [`syntax-examples`](syntax-examples/) | Sample `.aloft` language snippets and grammar reference ([`Aloft.bnf`](Aloft.bnf)). |

---

## Prerequisites

- **JDK 25** (for `aloft-bridge`, `aloft-lib`, `aloft-server`, `aloft-cli`)
- **Apache Maven 3.9+**
- **Rust toolchain (`cargo` / `rustc`)** *(optional — required only for `aloft-native-rs` and `aide`)*

---

## Building from Source

```bash
# 1. Build and run all Java tests (bridge, lib, server, cli)
mvn -B test
mvn -B install -DskipTests

# 2. (Optional) Build and test the Rust native runtime & A.IDE
cargo test --manifest-path aloft-native-rs/Cargo.toml
cargo test --manifest-path aide/Cargo.toml
cargo build --release --manifest-path aide/Cargo.toml
```

Add `bin/` to your `PATH` (or run `./bin/aloft` directly):

```bash
export PATH="$PWD/bin:$PATH"
aloft version
```

---

## Quick Start

```bash
# Scaffold a new full-stack Aloft app
aloft new MyPortal --out ./my-portal
cd my-portal

# Run database model migrations (auto-discovers settings.json)
aloft migrate

# Start the live hot-reload dev server (http://localhost:8181)
aloft dev

# Compile an AOT production build
aloft build --targets web,backend
```

### CLI Reference

| Command | Description |
| --- | --- |
| `aloft new <Name> [--out <dir>]` | Scaffold a full-stack `.aloft` project with `settings.json`, auth, static model vars, and theme. |
| `aloft dev [--port 8181] [--config settings.json]` | Start the live file-watching dev server with HMR (`/__aloft/hmr`) and WebSockets (`/ws`). |
| `aloft migrate [up\|status\|rollback] [--steps N] [--config settings.json]` | Versioned schema migrations, status inspection, and batch rollbacks via `_aloft_migrations`. |
| `aloft build [--targets web,backend,desktop,android,ios,docker] [--package]` | Ahead-of-time compile project targets into `dist/`. |
| `aloft module new --name @scope/pkg --type aloft\|java\|hybrid [--out <dir>]` | Scaffold a new `.aloft`, Java, or hybrid Aloft module. |
| `aloft module list` | Inspect loaded modules and their capabilities in the current project. |
| `aloft add <./local-module \| ./mod.jar \| @extendedweb/websockets>` | Add a module to `settings.json`, install to `aloft_modules/`, and update `aloft-lock.json`. |
| `aloft install` | Install configured modules and generate deterministic `aloft-lock.json` integrity hashes. |
| `aloft remove <module-id>` | Remove a module from `settings.json`, `aloft_modules/`, and `aloft-lock.json`. |

---

## Writing a Java Add-On Module

Extend [`AloftModule`](aloft-lib/src/main/java/io/extendedweb/aloft/lib/modules/AloftModule.java) in `aloft-lib` and register your class in `META-INF/services/io.extendedweb.aloft.lib.modules.AloftModule`:

```java
public class CameraModule extends AloftModule {
    @Override
    public AloftModuleMetadata getMetadata() {
        return AloftModuleMetadata.builder("@extendedweb/camera", "1.0.0").build();
    }

    @Override
    public List<AloftPlatformBridge> getPlatformBridges() {
        return List.of(new AloftPlatformBridge() {
            @Override public String getCapabilityId() { return "camera"; }
            @Override public List<AloftCapabilityPermission> getRequiredPermissions() {
                return List.of(AloftCapabilityPermission.camera("Take profile photos"));
            }
            @Override public AloftClientAsset getWebBridgeAsset(AloftModuleContext ctx) {
                return AloftClientAsset.dynamicJs("web-camera-bridge",
                    c -> "window.Aloft.native.camera = { capture: () => navigator.mediaDevices.getUserMedia({ video: true }) };");
            }
        });
    }
}
```

Or generate a complete starter with:

```bash
aloft module new --name @myorg/camera --type hybrid
```

---

## Contributing

Contributions are welcome! See [CONTRIBUTING.md](CONTRIBUTING.md) for development setup and test guidelines.

## License

Aloft is licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE) for details.
