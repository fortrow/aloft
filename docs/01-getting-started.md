# 01 — Getting Started & Installation

> **Audience:** Complete beginners through experienced developers setting up Aloft for the first time.

## What Is Aloft?

Normally, building a modern app requires juggling half a dozen languages and tools: HTML and CSS for layout, JavaScript or TypeScript for interactivity, a separate backend framework for APIs and databases, SQL scripts for migrations, and completely separate projects for desktop or mobile apps.

**Aloft** brings all of that into **one clean language (`.aloft`)** and **one ahead-of-time (AOT) compiler**:

- Write your **database models**, **backend logic**, **UI components**, **pages**, **routes**, and **theme** in `.aloft`.
- Run `aloft dev` for instant local hot-reload development.
- Run `aloft build` to compile optimized production outputs for **Web + Java 25 Backend**, **Rust Native Desktop** (Windows/Linux/macOS), **Android**, **iOS**, and **Docker**.

```
                  ┌─► Web SPA + Java 25 / Jetty 12 Backend (HTTP/2, TLS 1.3, WebSockets)
                  ├─► Docker + docker-compose Production Bundle
  src/*.aloft ────┼─► Native Desktop (Rust: Windows .exe, Linux AppImage/.deb/.rpm, macOS .app)
  settings.json   ├─► Native Android (Zero-Material Rust .so + JNI AloftNativeActivity)
                  └─► Native iOS (Rust .xcframework + Swift C-FFI Bridges)
```

---

## Prerequisites

| Tool | Required? | Version | Used For |
| --- | --- | --- | --- |
| **Java (JDK)** | Required | **JDK 25** | Running the Aloft compiler, CLI, dev server, and AOT Java backend |
| **Apache Maven** | Required (source build) | **3.9+** | Building Aloft from source and packaging Java backends |
| **Rust (`cargo` / `rustc`)** | Optional | **1.80+** | Native desktop/mobile builds and building **A.IDE (`aide`)** |

Check your installed versions in a terminal:

```bash
java -version
mvn -version
rustc --version   # optional
```

---

## Installing Aloft

### Option A: Quick Install Script (Linux / macOS)

```bash
git clone https://github.com/extendedweb/aloft.git
cd aloft
./install.sh
```

### Option B: Build from Source (All Platforms)

```bash
# 1. Clone the repository
git clone https://github.com/extendedweb/aloft.git
cd aloft

# 2. Build and install all Java modules (bridge, lib, server, cli)
mvn -B install -DskipTests

# 3. Add bin/ to your PATH
export PATH="$PWD/bin:$PATH"   # On Windows PowerShell: $env:PATH = "$PWD\bin;$env:PATH"

# 4. Verify the CLI
aloft version
```

Optional — build the native Rust **A.IDE** editor:

```bash
cargo build --release --manifest-path aide/Cargo.toml
./aide/target/release/aide --help
```

---

## Create and Run Your First Project (2 Minutes)

```bash
# 1. Scaffold a new full-stack Aloft app
aloft new HelloAloft --out ./hello-aloft
cd hello-aloft

# 2. Create your database tables from your .aloft models
aloft migrate

# 3. Start the hot-reloading development server
aloft dev
```

Open **`http://localhost:8181`** in your browser! Whenever you save any `.aloft` file in `src/`, Aloft automatically recompiles and reloads the browser via `/__aloft/hmr`.

---

## Understanding Your Project Structure

When you run `aloft new HelloAloft`, Aloft creates a clean, predictable directory layout:

```text
hello-aloft/
├── settings.json          # Project metadata, database connections, security & build targets
├── aloft-lock.json        # Deterministic integrity lockfile for installed modules (auto-generated)
├── aloft_modules/         # Installed community/local modules (managed by `aloft add` / `aloft install`)
├── src/
│   ├── Project.aloft      # ::project entry point (name, theme, route groups)
│   ├── Routes.aloft       # ::routes URL-to-page mapping
│   ├── Theme.aloft        # theme color palette & light/dark mode defaults
│   ├── UserModel.aloft    # model database table definition
│   ├── HomePage.aloft     # ::page routable screen
│   └── HomeView.aloft     # component UI tree & reactive update handlers
└── dist/                  # Compiled AOT production artifacts (`aloft build`)
```

> **Tip for Beginners:** In Aloft, keep **one main declaration per `.aloft` file** (for example, `UserModel.aloft` holds `model User { ... }`, `HomePage.aloft` holds `::page HomePage { ... }`), and link files together with `source ./OtherFile.aloft` at the top.

---

## Troubleshooting Common Setup Issues

| Symptom | Fix |
| --- | --- |
| `aloft: command not found` | Add `<path-to-aloft>/bin` to your shell `PATH` (`~/.bashrc` or `~/.zshrc`), or run `/path/to/aloft/bin/aloft`. |
| `UnsupportedClassVersionError` or Java version mismatch | Ensure `java -version` reports **25**. Set `JAVA_HOME` to your JDK 25 installation. |
| `Address already in use` on port `8181` | Pass a different port: `aloft dev --port 8282`. |
| `No database connection configured` on `aloft migrate` | Check that `settings.json` has a `"databases"` entry with `"name": "default"`, or pass `--config ./settings.json`. |

---

## Next Step

Ready to build a real app from scratch? Continue to **[02 — Build Your First Full-Stack App](02-first-app-tutorial.md)**.
