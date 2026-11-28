# Aloft Documentation

Welcome to the official **Aloft** handbook — designed to take you from writing your very first line of `.aloft` to shipping hardened, multi-target **Web**, **Java 25 Backend**, **Rust Native Desktop**, **Android**, and **iOS** applications.

---

## Choose Your Learning Path

### 1. New to Aloft or Full-Stack Programming?
Start here for plain-English concepts, zero-friction setup, and a guided project you can run in minutes:
1. [Getting Started & Installation](01-getting-started.md) — Install Aloft, understand how projects work, and run your first app.
2. [Build Your First Full-Stack App](02-first-app-tutorial.md) — Step-by-step tutorial building a real database-backed Task Board with login and live updates.
3. [The `.aloft` Language Guide](03-language-guide.md) — Variables, templates, components, models, classes, and how universal code executes.
4. [Aloft OS UI & Theming](04-ui-and-theming.md) — Build polished interfaces with 84 built-in elements and zero raw CSS classes.

### 2. Full-Stack Web & Backend Engineers
Dive straight into data modeling, auth, real-time state, built-in libraries, and production hardening:
- [Models, Database ORM & Versioned Migrations](05-models-database-migrations.md) — JFlux 1.2.1 ORM (SQLite/MySQL/Redis), checksummed migrations, `status`, and `rollback`.
- [Routing, Auth, Middleware & Reactive State (`/state`)](06-routing-auth-reactivity.md) — `through` guards, `aloft_session` cookies, static session variables (`::var`), and WebSockets.
- [Built-In `@extendedweb/*` Modules (All 23)](07-builtin-modules.md) — WebSockets, Post-Quantum JFlux Encrypted API, Intl/RTL, Crypto, OAuth, PDF, XML, CSV, Bitwise, Shell, and hardware APIs.
- [Security & Production Deployment](10-security-and-production.md) — TLS 1.3, HTTP/2, CORS, double-submit CSRF, rate limiting, AOT JARs, Docker, and GitHub Releases.

### 3. Native, Mobile & Platform SDK Engineers
Ship native binaries, author cross-platform hardware plugins, and master A.IDE:
- [Native Desktop (Rust), Android & iOS Compilation](08-native-desktop-mobile.md) — `#![forbid(unsafe_code)]` Rust renderer, capability compilation, Android JNI (`AloftNativeActivity`), and iOS Swift C-FFI (`@_cdecl`).
- [Authoring Custom Modules (Java, `.aloft`, Hybrid)](09-custom-modules-sdk.md) — `AloftModule`, `@AloftExport`, `AloftPlatformBridge`, `AloftTransport`, and `aloft-lock.json`.
- [A.IDE (`aide`) Guide](11-aide-ide-guide.md) — LSP autocomplete, PTY terminal, multi-device simulator, and the DevTools & Capabilities Drawer.
- [CLI & `settings.json` Reference](12-cli-and-config-reference.md) — Complete flag, config schema, and environment variable reference.

---

## Complete Table of Contents

| # | Guide | Audience | Summary |
| --- | --- | --- | --- |
| 01 | [Getting Started & Installation](01-getting-started.md) | Beginner | Prerequisites, installation, scaffolding, and running `aloft dev`. |
| 02 | [First Full-Stack App Tutorial](02-first-app-tutorial.md) | Beginner | Hands-on Task Board tutorial covering themes, models, auth, and live UI. |
| 03 | [The `.aloft` Language Guide](03-language-guide.md) | Beginner → Advanced | Complete syntax and semantics for all 10 Aloft declarations. |
| 04 | [Aloft OS UI & Theming](04-ui-and-theming.md) | Beginner → Intermediate | 84 built-in elements, Radix OKLCH themes, reactive directives, and Java `StyleModule`. |
| 05 | [Models, Database ORM & Migrations](05-models-database-migrations.md) | Intermediate | JFlux ORM queries, relationships, soft deletes, and versioned migrations/rollbacks. |
| 06 | [Routing, Auth & Reactive State](06-routing-auth-reactivity.md) | Intermediate | SPA navigation, `mount()`, `through` middleware, `::var` static sync, and WebSockets. |
| 07 | [Built-In `@extendedweb/*` Modules](07-builtin-modules.md) | All Levels | Reference and examples for all 23 first-party modules (25 classes). |
| 08 | [Native Desktop, Android & iOS](08-native-desktop-mobile.md) | Advanced | Rust `aloft-runtime`, desktop installers, Android JNI, and iOS Swift C-FFI. |
| 09 | [Custom Modules SDK](09-custom-modules-sdk.md) | Advanced | Building and distributing `.aloft`, Java, and hybrid cross-platform modules. |
| 10 | [Security & Production Deployment](10-security-and-production.md) | Advanced | TLS 1.3, CORS, CSRF, Post-Quantum JFlux encryption, Docker, and CI/CD. |
| 11 | [A.IDE (`aide`) Guide](11-aide-ide-guide.md) | All Levels | Native Rust IDE features, LSP, simulator, DevTools drawer, and shortcuts. |
| 12 | [CLI & `settings.json` Reference](12-cli-and-config-reference.md) | All Levels | Exhaustive reference for `aloft` CLI commands, config keys, and env vars. |
