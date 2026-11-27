//! Built-in runtime security primitives for Aloft native Desktop & Mobile apps:
//! - Strict URL & route sanitization (blocks javascript:/file:/data: injection)
//! - HTTPS enforcement in release builds (localhost/127.0.0.1 permitted in dev)
//! - Host allowlisting & bounded RPC payloads / timeouts (anti-SSRF & anti-OOM DoS)
//! - Zeroizing secret buffers for password fields (wipes heap memory on drop/clear)

use zeroize::Zeroize;

/// Security policy configured from `settings.json` / `::project`.
#[derive(Debug, Clone)]
pub struct AloftSecurityConfig {
    /// Enforce HTTPS for all non-localhost URLs (enabled by default).
    pub require_https: bool,
    /// Allow `http://localhost`, `http://127.0.0.1`, and `http://10.0.2.2` (Android emulator).
    pub allow_localhost_http: bool,
    /// Optional host allowlist. Empty means only the configured API origin host is allowed for RPC.
    pub allowed_hosts: Vec<String>,
    /// Optional SHA-256 SPKI certificate pins (base64) for high-assurance TLS pinning.
    pub tls_spki_pins: Vec<String>,
    /// Maximum HTTP response payload size in bytes (default: 4 MiB).
    pub max_response_bytes: usize,
    /// Maximum JSON nesting depth / payload size for RPC requests (default: 1 MiB).
    pub max_request_bytes: usize,
    /// Network read/connect timeout in milliseconds (default: 10s).
    pub timeout_ms: u64,
    /// Optional bearer token attached to RPC requests (zeroized on drop).
    bearer_token: Option<SecretText>,
}

impl Default for AloftSecurityConfig {
    fn default() -> Self {
        Self {
            require_https: !cfg!(debug_assertions),
            allow_localhost_http: true,
            allowed_hosts: Vec::new(),
            tls_spki_pins: Vec::new(),
            max_response_bytes: 4 * 1024 * 1024,
            max_request_bytes: 1024 * 1024,
            timeout_ms: 10_000,
            bearer_token: None,
        }
    }
}

impl AloftSecurityConfig {
    pub fn set_bearer_token(&mut self, token: Option<String>) {
        self.bearer_token = token.filter(|t| !t.is_empty()).map(SecretText::new);
    }

    pub fn bearer_token(&self) -> Option<&str> {
        self.bearer_token.as_ref().map(|s| s.as_str())
    }

    /// Validates an outbound RPC/HTTP URL against scheme, HTTPS, and host allowlist rules.
    pub fn validate_outbound_url(&self, raw_url: &str, api_base: &str) -> Result<String, String> {
        let trimmed = raw_url.trim();
        if trimmed.is_empty() {
            return Err("Empty URL".into());
        }
        let lower = trimmed.to_ascii_lowercase();
        let is_https = lower.starts_with("https://");
        let is_http = lower.starts_with("http://");
        if !is_https && !is_http {
            return Err(format!("Blocked disallowed URL scheme: {trimmed}"));
        }

        let host = extract_host(trimmed).ok_or_else(|| "Malformed URL host".to_string())?;
        let is_local = is_localhost(&host);

        if is_http && self.require_https && !(self.allow_localhost_http && is_local) {
            return Err(format!("Insecure HTTP blocked by security policy for host: {host}"));
        }

        if !self.allowed_hosts.is_empty() {
            if !self.allowed_hosts.iter().any(|h| h.eq_ignore_ascii_case(&host)) {
                return Err(format!("Host '{host}' is not in allowed_hosts"));
            }
        } else if let Some(base_host) = extract_host(api_base) {
            if !host.eq_ignore_ascii_case(&base_host) && !is_local {
                return Err(format!("Cross-origin host '{host}' blocked (expected '{base_host}')"));
            }
        }

        Ok(trimmed.to_string())
    }
}

/// Validates and normalizes internal navigation routes (rejects path traversal & dangerous schemes).
pub fn sanitize_route(raw: &str) -> Option<String> {
    let s = raw.trim();
    if s.is_empty() {
        return None;
    }
    let lower = s.to_ascii_lowercase();
    if lower.starts_with("javascript:")
        || lower.starts_with("data:")
        || lower.starts_with("file:")
        || lower.starts_with("vbscript:")
    {
        return None;
    }
    if s.contains("..") || s.contains('\0') || s.contains('\r') || s.contains('\n') {
        return None;
    }
    if s.starts_with('#') || s.starts_with('/') {
        return Some(s.to_string());
    }
    if lower.starts_with("https://") || lower.starts_with("http://") {
        return Some(s.to_string());
    }
    Some(format!("/{s}"))
}

/// Heap-zeroizing string wrapper for sensitive inputs (passwords, auth tokens).
/// Automatically overwrites memory with zeroes when cleared or dropped.
#[derive(Clone, Default)]
pub struct SecretText {
    inner: String,
}

impl SecretText {
    pub fn new(s: String) -> Self {
        Self { inner: s }
    }

    pub fn as_str(&self) -> &str {
        &self.inner
    }

    pub fn set(&mut self, next: String) {
        self.inner.zeroize();
        self.inner = next;
    }

    pub fn clear(&mut self) {
        self.inner.zeroize();
    }
}

impl Drop for SecretText {
    fn drop(&mut self) {
        self.inner.zeroize();
    }
}

impl std::fmt::Debug for SecretText {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        f.write_str("SecretText(***)")
    }
}

fn extract_host(url: &str) -> Option<String> {
    let after_scheme = url.split("://").nth(1)?;
    let authority = after_scheme.split('/').next()?;
    let host_port = authority.rsplit('@').next()?;
    if host_port.starts_with('[') {
        host_port.split(']').next().map(|s| format!("{s}]"))
    } else {
        host_port.split(':').next().map(|s| s.to_string())
    }
}

fn is_localhost(host: &str) -> bool {
    host.eq_ignore_ascii_case("localhost")
        || host == "127.0.0.1"
        || host == "::1"
        || host == "[::1]"
        || host == "10.0.2.2"
}
