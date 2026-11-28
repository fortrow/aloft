# 12 — CLI & `settings.json` Complete Reference

> **Audience:** All levels. Quick-reference cheat sheet for every `aloft` CLI command, `settings.json` option, and environment variable.

---

## 1. `aloft` CLI Commands

### Project Lifecycle

| Command | Description |
| --- | --- |
| `aloft version` | Print Aloft CLI, Aloft OS UI, Java, and Rust versions. |
| `aloft new <Name> [--out <dir>]` | Scaffold a full-stack `.aloft` project (`settings.json`, models, auth, theme, pages). |
| `aloft dev [--port 8181] [--config settings.json] [--src <dir>] [--secure] [--public]` | Start the live file-watching dev server with HMR (`/__aloft/hmr`), DevTools mock API (`/__aloft/devtools/mock`), capability introspection (`/__aloft/capabilities`), and WebSockets (`/ws`). |
| `aloft check [--src <dir>]` | Validate `.aloft` syntax and types without producing a full release build. |
| `aloft build [--config settings.json] [--src <dir>] [--out ./dist] [--targets web,backend,desktop,android,ios,docker] [--package]` | Ahead-of-time compile requested targets into `dist/`. |
| `aloft serve [--localhost] [--ipv6] [--balanced]` | Start the production HTTP/HTTPS server. |
| `aloft debug [--port 8181] [--secure] [--public] [--config settings.json]` | Start the debug server directly. |

### Versioned Database Migrations

| Command | Description |
| --- | --- |
| `aloft migrate [up] [--config settings.json] [--src <dir>]` | Apply pending or schema-modified model migrations in a new versioned batch in `_aloft_migrations`. Skips unchanged checksums. |
| `aloft migrate status [--config settings.json] [--src <dir>]` | Print `APPLIED`, `PENDING`, or `MODIFIED` state, batch, and version tag for every compiled model. |
| `aloft migrate rollback [--steps N] [--config settings.json]` | Roll back the last `N` batches (default `1`), dropping newly created tables and preserving tables from earlier retained batches. |

### Module & Package Management

| Command | Description |
| --- | --- |
| `aloft module new --name @scope/pkg --type aloft\|java\|hybrid [--out <dir>]` | Scaffold a new `.aloft`, Java SPI, or hybrid module. |
| `aloft module list` | List all loaded modules, versions, exported classes, and capabilities. |
| `aloft add <./local-dir \| ./mod.jar \| @extendedweb/pkg>` | Add a module to `settings.json`, install to `aloft_modules/`, and update `aloft-lock.json`. |
| `aloft install` | Install all modules declared in `settings.json` and verify/write SHA-256 hashes in `aloft-lock.json`. |
| `aloft remove <module-id>` | Uninstall a module from `settings.json`, `aloft_modules/`, and `aloft-lock.json`. |

---

## 2. Complete `settings.json` Schema

```json
{
  "project": {
    "name": "MyPortal",
    "package": "com.example.myportal",
    "version": "1.0.0",
    "build-type": "debug",
    "project-file": "src/Project.aloft"
  },
  "server": {
    "endpoints": {
      "javascript": "/js",
      "stylesheets": "/css"
    },
    "debug": {
      "port": 8181
    },
    "public": {
      "public-domain": "app.example.com",
      "https": false,
      "redirect-http-to-https": false,
      "http2": true,
      "rate-limit-per-minute": 600,
      "max-body-bytes": 4194304,
      "max-uri-length": 4096,
      "idle-timeout-ms": 30000,
      "ports": {
        "http": 8080,
        "https": 8443
      },
      "ssl": {
        "certificate-filepath": "",
        "certificate-key-filepath": "",
        "certificate-chain-filepath": ""
      },
      "cors": {
        "enabled": true,
        "allowed-origins": ["https://app.example.com"],
        "allowed-methods": ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
        "allowed-headers": ["Content-Type", "Authorization", "X-Aloft-CSRF-Token"],
        "allow-credentials": true,
        "max-age-seconds": 600
      },
      "csrf": {
        "enabled": false,
        "cookie-name": "aloft_csrf",
        "header-name": "X-Aloft-CSRF-Token",
        "exempt-paths": ["/health", "/__aloft/hmr"]
      }
    }
  },
  "databases": [
    {
      "connection": {
        "name": "default",
        "type": "sqlite",
        "path": "app.sqlite"
      }
    }
  ],
  "build": {
    "web": {
      "enabled": true,
      "pwa": false,
      "theme-color": "#2563eb"
    },
    "backend": {
      "enabled": true,
      "mode": "fullstack",
      "http-port": 8080,
      "https": false,
      "https-port": 8443
    },
    "docker": {
      "enabled": false,
      "compose": true
    },
    "desktop": {
      "enabled": false,
      "platforms": ["windows", "linux", "macos"],
      "linux-formats": ["appimage", "deb", "rpm"],
      "api-base-url": "http://localhost:8080",
      "window-width": 1200,
      "window-height": 800
    },
    "android": {
      "enabled": false,
      "application-id": "com.example.myportal",
      "min-sdk": 26,
      "target-sdk": 35,
      "compile-sdk": 35
    },
    "ios": {
      "enabled": false,
      "bundle-id": "com.example.myportal",
      "deployment-target": "16.0"
    }
  },
  "modules": [
    "@extendedweb/websockets",
    "@extendedweb/intl",
    "@extendedweb/crypto"
  ]
}
```

---

## 3. Environment Variables

| Variable | Target | Purpose |
| --- | --- | --- |
| `ALOFT_PORT` | AOT Java Backend | Override HTTP listening port (default `8080`). |
| `ALOFT_HTTPS_PORT` | AOT Java Backend | Override HTTPS listening port (default `8443`). |
| `ALOFT_SQLITE_PATH` | AOT Java Backend | Override SQLite database file path at runtime. |
| `ALOFT_CORS_ORIGINS` | AOT Java Backend | Comma-separated allowlist of CORS origins (enables CORS automatically). |
| `ALOFT_CSRF_ENABLED` | AOT Java Backend | Set to `true` to enforce double-submit cookie CSRF protection. |
| `ALOFT_API_URL` | Rust Native Desktop | Override backend RPC base URL (alternative to `--backend`). |

---

Back to **[Documentation Hub](README.md)**.
