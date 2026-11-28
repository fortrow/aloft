# 11 — A.IDE (`aide`) Guide

> **Audience:** All levels. Master Aloft's native cross-platform Rust IDE (Windows, macOS, Linux) with zero Electron or WebView bloat.

---

## Building & Launching A.IDE

```bash
# Build optimized native release binary
cargo build --release --manifest-path aide/Cargo.toml

# Launch A.IDE on your project
./aide/target/release/aide --project ./my-portal
```

### Useful CLI Flags

| Flag | Example | Description |
| --- | --- | --- |
| `--project <dir>` | `--project ./my-app` | Open an Aloft project workspace |
| `--file <path>` | `--file src/HomeView.aloft` | Open a specific file on startup |
| `--theme dark\|light` | `--theme light` | Start in Fleet Dark or Fleet Light theme |
| `--sim web\|ios\|android\|devices` | `--sim ios` | Choose initial right-pane simulator mode |
| `--bottom terminal\|problems\|run\|ai` | `--bottom problems` | Choose initial bottom dock tab |
| `--devtools` | `--devtools` | Start with the **DevTools & Capabilities Drawer** expanded |
| `--screenshot <png>` | `--screenshot shot.png` | Render a headless IDE screenshot and exit |

---

## Workbench Tour

1. **Project Navigator (Left Island):** Browse `src/`, `aloft_modules/`, Java `plugins/`, and `settings.json`. Click any file to open in a tab.
2. **Aloft & Java 25 Code Editor (Center Island):**
   - Syntax highlighting for `.aloft` directives, components, properties, and Java 25 annotations/types.
   - **Built-In LSP Autocomplete (`Ctrl+Space`):**
     - All **84 Aloft OS UI components** and context-aware property suggestions inside `ComponentName(...)` calls.
     - All **23 `@extendedweb/*` modules (25 classes)** at top level AND full dot-member completion (e.g., typing `Camera.` lists `capture`, `listDevices`, `scanQr`; typing `Crypto.` lists `sha256`, `mlKemKeyPair`, `aesGcmEncrypt`; typing `Bitwise.` lists `and`, `or`, `setBit`, `hasFlag`).
     - `#elementId` selectors, `::` directives, `variant: "..."` values, workspace symbols, and installed `aloft_modules/` `.aloft` components.
     - Java `StyleModule` overrides (`ModuleElement e.`, `T.string()`, `@Override`).
   - **Hover Docs (`F1`):** Inspect signatures and documentation for components, built-in module classes (`JFluxCrypto`), qualified methods (`Intl.t`), and workspace symbols.
   - **Go-to-Definition (`F12`):** Jump directly to any workspace or `aloft_modules/` declaration.
   - **Live Diagnostics:** Instant syntax, unclosed bracket/quote (`ALOFT002`), and Java SDK (`JAVA001`/`JAVA002`) checks surfaced in the **Problems** tab.
3. **Bottom Dock:**
   - **Terminal:** Real multi-tab interactive PTY shell with `bin/aloft` automatically injected into `PATH`.
   - **Problems:** Click any error or warning to jump straight to the offending line.
   - **Run Output:** Live logs from dev server, builds, hot reload, deep links, and DevTools mocks.
   - **AI Assistant:** Contextual `.aloft` and Java plugin helper pane.
4. **Live Simulator & DevTools Drawer (Right Island):**
   - Switch instantly between **Web**, **iOS**, **Android**, and **Devices** (physical targets).
   - **Instant Hot Preview:** Parses your active unsaved `.aloft` editor buffer directly into `aloft-runtime` and syncs with `aloft dev` (`/__aloft/hmr`).
   - **DevTools & Capabilities Drawer (`Tools` button):**
     - **LTR / RTL Toggle:** Instantly test right-to-left `@extendedweb/intl` layouts (`ar` / `en`).
     - **Deep Link Simulator:** Type any `aloft://...` or `https://...` URL and click **Link ↗** (or press `Enter`) to test Universal/App Link routing live.
     - **Hardware Mock Injectors:** One-click presets (**GPS: SF**, **Camera**, **BLE Scan**, **Bio ✓**, **Bio ✗**, **Reset**) inject deterministic mock responses into the local preview runtime AND forward them to `POST /__aloft/devtools/mock` when `aloft dev` is online.

---

## Keyboard Shortcuts

| Shortcut | Action |
| --- | --- |
| `Ctrl+P` / `Cmd+P` | Open Fuzzy Quick-Open file finder |
| `Ctrl+Space` | Trigger context-aware LSP autocomplete |
| `F1` | Toggle Hover Documentation popup at cursor |
| `F12` | Go to Definition of symbol under cursor |
| `Ctrl+S` / `Cmd+S` | Save active file, recompute diagnostics & hot-reload preview |
| `Ctrl+R` / `Cmd+R` | Force reload live simulator |
| `Ctrl+Z` / `Cmd+Z` | Undo in active editor |
| `Ctrl+V` / `Cmd+V` | Paste from system clipboard |
| `Tab` / `Enter` | Accept highlighted autocomplete suggestion |
| `Esc` | Dismiss autocomplete, hover, or Quick-Open modal |

---

## Next Step

Bookmark **[12 — CLI & `settings.json` Complete Reference](12-cli-and-config-reference.md)** for day-to-day commands and configuration keys.
