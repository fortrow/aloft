# 10 — Security Architecture, Hardening & Production Deployment

> **Audience:** Full-stack & DevOps engineers hardening and deploying Aloft applications in production.

---

## 1. Built-In Server Security Posture (`AloftHttpServer`)

Every Aloft production server runs on **Jetty 12 Core** with **JDK 25 Virtual Threads**, HTTP/2, and `AloftSecurityPolicy` enforced on every request:

- **Strict Method Allowlist:** Rejects unexpected HTTP verbs with `405 Method Not Allowed`.
- **Path-Traversal & Injection Blocking:** Rejects null bytes (`%00`), backslashes (`\`, `%5c`), double-encoded traversals (`%252e`, `..`), control characters, and oversized URIs (`414`) before routing.
- **Size-Bounded Request Bodies:** Fails fast on declared `Content-Length` and enforces streaming byte limits (`413 Payload Too Large`).
- **Per-IP Token-Bucket Rate Limiting:** Lock-free per-IP rate limiter with `X-RateLimit-Remaining` and `429 Too Many Requests` + `Retry-After`.
- **TLS 1.3 & Strong Cipher Suites:** Defaults to `TLSv1.3` (optional `TLSv1.2` fallback), disables legacy SSL/TLSv1/TLSv1.1 and renegotiation, supports JFlux `JavaKeyStore` / PEM keypairs / automatic 308 HTTP-to-HTTPS permanent redirects.
- **Security Headers by Default:** `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy`, `Permissions-Policy`, `Cross-Origin-Opener-Policy`, `Content-Security-Policy`, and `Strict-Transport-Security` (HSTS on HTTPS).

---

## 2. Configuring CORS & Double-Submit CSRF Protection

### In `settings.json` (`server.public`)

```json
{
  "server": {
    "public": {
      "public-domain": "app.example.com",
      "https": true,
      "redirect-http-to-https": true,
      "http2": true,
      "rate-limit-per-minute": 600,
      "max-body-bytes": 4194304,
      "ports": { "http": 80, "https": 443 },
      "ssl": {
        "certificate-filepath": "/etc/ssl/certs/fullchain.pem",
        "certificate-key-filepath": "/etc/ssl/private/privkey.pem"
      },
      "cors": {
        "enabled": true,
        "allowed-origins": ["https://app.example.com", "https://admin.example.com"],
        "allowed-methods": ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
        "allowed-headers": ["Content-Type", "Authorization", "X-Aloft-CSRF-Token"],
        "allow-credentials": true,
        "max-age-seconds": 600
      },
      "csrf": {
        "enabled": true,
        "cookie-name": "aloft_csrf",
        "header-name": "X-Aloft-CSRF-Token",
        "exempt-paths": ["/health", "/webhooks/*"]
      }
    }
  }
}
```

### In Compiled AOT Backends (Environment Variables)

```bash
export ALOFT_CORS_ORIGINS="https://app.example.com,https://admin.example.com"
export ALOFT_CSRF_ENABLED="true"
```

### How CORS & CSRF Behave at Runtime
- **CORS Preflight (`OPTIONS`):**
  - Allowlisted `Origin` -> immediately returns `204 No Content` with `Access-Control-Allow-Origin`, `Access-Control-Allow-Methods`, `Access-Control-Allow-Headers`, `Access-Control-Allow-Credentials`, `Access-Control-Max-Age`, and `Vary: Origin`.
  - Non-allowlisted `Origin` -> returns `403 Forbidden`.
- **Double-Submit Cookie CSRF:**
  - Safe requests (`GET`, `HEAD`, `OPTIONS`) issue a cryptographically random 32-byte URL-safe `aloft_csrf` cookie (plus `X-Aloft-CSRF-Token` response header) if absent.
  - State-changing requests (`POST`, `PUT`, `PATCH`, `DELETE`) on non-exempt routes validate that the `X-Aloft-CSRF-Token` header matches the `aloft_csrf` cookie using constant-time `MessageDigest.isEqual(...)`; mismatches return `403 Forbidden`.

---

## 3. End-to-End Post-Quantum API Encryption (`@extendedweb/encrypted-api`)

For high-assurance APIs (fintech, healthcare, defense, or zero-trust mobile clients), enable `@extendedweb/encrypted-api`:
- Uses the standard **JFlux 1.2.1** `EncryptedApiCryptoSuite` supporting **RSA-2048** and NIST FIPS 203 **ML-KEM-512 / ML-KEM-768 / ML-KEM-1024** key encapsulation + **HKDF** + **AES-256-GCM** authenticated encryption.
- Protects payloads even across TLS-terminating CDNs or untrusted edge proxies.

---

## 4. Production Builds & Docker Deployment

### Standalone AOT Backend + Web SPA

```bash
# Run migrations before rollout
aloft migrate status --config settings.json
aloft migrate --config settings.json

# Compile AOT Web SPA + Java 25 production backend
aloft build --config settings.json --targets web,backend --out ./dist

# Build & run the generated backend JAR
cd dist/backend
mvn -B package -DskipTests
ALOFT_PORT=8080 ALOFT_SQLITE_PATH=/var/lib/aloft/app.sqlite java -jar target/*-backend-*.jar
```

### Docker Rapid Deployment Export (Java 25 Server)

Docker is **not** a separate UI build type — it is a turnkey **rapid-deployment export of your compiled Java 25 server application** (`dist/backend`), generating a hardened multi-stage JDK 25 `Dockerfile`, `.dockerignore`, `docker-compose.yml` (with automatic MySQL/Redis services if configured in `settings.json`), and a one-command **`deploy.sh`** rollout script:

```bash
aloft build --config settings.json --targets web,backend,docker --out ./dist
cd dist/docker
./deploy.sh
```

### Reverse Proxy (`nginx` / Caddy) Checklist
1. Forward `X-Forwarded-For` and `X-Forwarded-Proto` from your reverse proxy.
2. Point health checks to **`GET /health`** (returns `200 OK` with `{"status":"ok"}`).
3. Proxy WebSocket upgrades on **`/ws`** (`Upgrade: websocket`, `Connection: Upgrade`).
4. Run `aloft migrate` as a pre-deploy release step before switching traffic; keep `aloft migrate rollback --steps 1` ready for instant schema rollback if needed.

---

## 5. GitHub Actions CI & Automated Releases

This repository includes two ready-to-use GitHub Actions workflows:
- **[`.github/workflows/ci.yml`](../.github/workflows/ci.yml):** Runs full Java 25 Maven tests (`mvn -B test`) plus Rust `aloft-native-rs` and `aide` tests on every push and pull request.
- **[`.github/workflows/release.yml`](../.github/workflows/release.yml):** Triggered on `v*` git tags (or manual `workflow_dispatch`), builds and publishes:
  - `aloft-<tag>-jvm.tar.gz` and `.zip` (complete `aloft` CLI + server distribution)
  - Native `aide` release binaries for **Linux x86_64**, **macOS arm64**, and **Windows x86_64**
  - `SHA256SUMS.txt` checksum manifest attached to the GitHub Release.

---

## Next Step

Explore the native Rust IDE built specifically for Aloft in **[11 — A.IDE (`aide`) Guide](11-aide-ide-guide.md)**.
