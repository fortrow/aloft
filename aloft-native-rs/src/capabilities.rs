//! Dynamic cross-platform capability registry for `aloft-runtime` (Desktop, Android, iOS).
//!
//! Allows built-in and user-authored Java/Rust Aloft modules to register dynamic native
//! capabilities (Camera, Bluetooth, App Links, Geolocation, Biometrics, Notifications,
//! Clipboard, Share, etc.), invoke actions with JSON payloads, and emit/subscribe to
//! hardware & OS events — 100% memory-safe (`#![forbid(unsafe_code)]`).

use crate::security::sanitize_route;
use serde_json::{json, Value};
use std::cell::RefCell;
use std::collections::BTreeMap;
use std::rc::Rc;

pub type CapabilityHandler = Rc<dyn Fn(&str, Value) -> Result<Value, String>>;
pub type CapabilityEventListener = Rc<dyn Fn(&str, Value)>;

struct CapabilityEntry {
    id: String,
    description: String,
    available: bool,
    handler: CapabilityHandler,
}

#[derive(Default)]
struct InnerRegistry {
    entries: BTreeMap<String, CapabilityEntry>,
    listeners: BTreeMap<String, Vec<CapabilityEventListener>>,
    clipboard_buf: String,
    initial_url: Option<String>,
    notifications: Vec<Value>,
}

#[derive(Clone)]
pub struct AloftCapabilityRegistry {
    inner: Rc<RefCell<InnerRegistry>>,
}

impl Default for AloftCapabilityRegistry {
    fn default() -> Self {
        Self::with_builtins()
    }
}

impl AloftCapabilityRegistry {
    pub fn new() -> Self {
        Self {
            inner: Rc::new(RefCell::new(InnerRegistry::default())),
        }
    }

    /// Creates a registry pre-populated with Aloft's built-in dynamic capability hooks
    /// (can be overridden at runtime by generated module Rust/Android/iOS bridges).
    pub fn with_builtins() -> Self {
        let reg = Self::new();

        // 1. App Links / Deep Links
        let reg_links = reg.clone();
        reg.register(
            "applinks",
            "Universal Links, Android App Links, custom URL schemes, and external URL launcher",
            true,
            Rc::new(move |action, params| match action {
                "openUrl" => {
                    let url = params.get("url").and_then(|v| v.as_str()).unwrap_or("");
                    if !(url.starts_with("https://") || url.starts_with("http://") || url.contains("://")) {
                        return Err("Invalid URL scheme".into());
                    }
                    if url.to_ascii_lowercase().starts_with("javascript:") {
                        return Err("Blocked unsafe javascript: scheme".into());
                    }
                    let dry_run = params.get("dryRun").and_then(|v| v.as_bool()).unwrap_or(false);
                    if !dry_run {
                        let _ = launch_os_url(url);
                    }
                    reg_links.emit("applinks", "opened", json!({ "url": url }));
                    Ok(json!({ "ok": true, "opened": url }))
                }
                "parseUrl" => {
                    let url = params.get("url").and_then(|v| v.as_str()).unwrap_or("");
                    Ok(parse_deep_link(url))
                }
                "getInitialUrl" => {
                    let init = reg_links.inner.borrow().initial_url.clone();
                    Ok(json!({ "url": init }))
                }
                "buildLink" => {
                    let domain = params.get("domain").and_then(|v| v.as_str()).unwrap_or("localhost");
                    let path = params.get("path").and_then(|v| v.as_str()).unwrap_or("/");
                    let clean_path = if path.starts_with('/') { path.to_string() } else { format!("/{}", path) };
                    Ok(json!({ "url": format!("https://{}{}", domain, clean_path) }))
                }
                "isAvailable" => Ok(json!({ "available": true, "platform": current_platform() })),
                _ => Err(format!("Unknown applinks action: {}", action)),
            }),
        );

        // 2. Clipboard
        let reg_clip = reg.clone();
        reg.register(
            "clipboard",
            "Cross-platform clipboard read/write",
            true,
            Rc::new(move |action, params| match action {
                "writeText" => {
                    let text = params.get("text").and_then(|v| v.as_str()).unwrap_or("").to_string();
                    reg_clip.inner.borrow_mut().clipboard_buf = text.clone();
                    reg_clip.emit("clipboard", "change", json!({ "text": text }));
                    Ok(json!({ "ok": true }))
                }
                "readText" => {
                    let text = reg_clip.inner.borrow().clipboard_buf.clone();
                    Ok(json!({ "text": text }))
                }
                "clear" => {
                    reg_clip.inner.borrow_mut().clipboard_buf.clear();
                    Ok(json!({ "ok": true }))
                }
                "isAvailable" => Ok(json!({ "available": true, "platform": current_platform() })),
                _ => Err(format!("Unknown clipboard action: {}", action)),
            }),
        );

        // 3. Notifications
        let reg_notif = reg.clone();
        reg.register(
            "notifications",
            "Local and push OS notifications",
            true,
            Rc::new(move |action, params| match action {
                "requestPermission" => Ok(json!({ "granted": true, "status": "granted" })),
                "show" => {
                    let id = params
                        .get("id")
                        .and_then(|v| v.as_str())
                        .map(|s| s.to_string())
                        .unwrap_or_else(|| format!("notif-{}", reg_notif.inner.borrow().notifications.len() + 1));
                    let title = params.get("title").and_then(|v| v.as_str()).unwrap_or("Aloft");
                    let body = params.get("body").and_then(|v| v.as_str()).unwrap_or("");
                    let entry = json!({ "id": id, "title": title, "body": body });
                    reg_notif.inner.borrow_mut().notifications.push(entry.clone());
                    reg_notif.emit("notifications", "shown", entry.clone());
                    Ok(json!({ "ok": true, "notification": entry }))
                }
                "list" => {
                    let all = reg_notif.inner.borrow().notifications.clone();
                    Ok(json!({ "notifications": all }))
                }
                "isAvailable" => Ok(json!({ "available": true, "platform": current_platform() })),
                _ => Err(format!("Unknown notifications action: {}", action)),
            }),
        );

        // 4. Hardware capability slots (Camera, Bluetooth, Geolocation, Biometrics, Share)
        // Generated module bridges in src/capabilities/<id>.rs override these with native hardware/JNI/Swift implementations.
        for (id, desc) in [
            ("camera", "Camera photo/video capture and QR scanning"),
            ("bluetooth", "Bluetooth Low Energy (BLE) scanning, GATT connect, read/write/notify"),
            ("geolocation", "GPS / network geolocation and position watch"),
            ("biometrics", "Platform biometric authentication (TouchID/FaceID/Android Biometric/WebAuthn)"),
            ("share", "Native OS share sheet"),
            ("devtools", "DevTools capability simulator & runtime inspector"),
            ("offline", "Connectivity monitor & offline mutation replay queue"),
            ("lifecycle", "App foreground/background lifecycle, device info, and haptics"),
            ("filesystem", "Sandboxed app filesystem & file picker"),
            ("secure-storage", "Zeroizing SecretText-backed OS secret vault"),
            ("oauth", "OAuth 2.0 + PKCE native authentication sessions"),
            ("encrypted-api", "JFlux 1.2.1 Encrypted API client transport"),
            ("intl", "Translations, RTL/LTR bidi isolation, and locale formatting"),
            ("encoding", "Base64, Base58, Base32, Hex, URL, and HTML codecs"),
            ("crypto", "Hashing, AEAD, signatures, and key derivation"),
            ("uuid", "UUID v4, v5, v7 and compact IDs"),
            ("pdf", "PDF generation and document inspection"),
            ("xml", "XML parsing, serialization, and XPath"),
            ("bitwise", "Functional bitwise operators and bitmask helpers"),
            ("csv", "RFC 4180 CSV parsing and serialization"),
            ("shell", "Desktop subprocess and shell execution"),
        ] {
            let cap_id = id.to_string();
            reg.register(
                id,
                desc,
                true,
                Rc::new(move |action, params| match action {
                    "isAvailable" => Ok(json!({
                        "available": true,
                        "capability": cap_id,
                        "platform": current_platform(),
                        "mode": "runtime-hook"
                    })),
                    _ => Ok(json!({
                        "ok": true,
                        "capability": cap_id,
                        "action": action,
                        "platform": current_platform(),
                        "params": params
                    })),
                }),
            );
        }

        reg
    }

    pub fn register(
        &self,
        id: impl Into<String>,
        description: impl Into<String>,
        available: bool,
        handler: CapabilityHandler,
    ) {
        let key = id.into();
        self.inner.borrow_mut().entries.insert(
            key.clone(),
            CapabilityEntry {
                id: key,
                description: description.into(),
                available,
                handler,
            },
        );
    }

    pub fn has(&self, id: &str) -> bool {
        self.inner.borrow().entries.contains_key(id)
    }

    pub fn list(&self) -> Vec<Value> {
        self.inner
            .borrow()
            .entries
            .values()
            .map(|e| {
                json!({
                    "id": e.id,
                    "description": e.description,
                    "available": e.available,
                    "platform": current_platform()
                })
            })
            .collect()
    }

    pub fn invoke(&self, capability_id: &str, action: &str, params: Value) -> Result<Value, String> {
        let handler = {
            let guard = self.inner.borrow();
            guard
                .entries
                .get(capability_id)
                .map(|e| e.handler.clone())
                .ok_or_else(|| format!("Capability '{}' is not registered", capability_id))?
        };
        handler(action, params)
    }

    pub fn on(&self, capability_id: &str, event: &str, listener: CapabilityEventListener) {
        let key = format!("{}::{}", capability_id, event);
        self.inner
            .borrow_mut()
            .listeners
            .entry(key)
            .or_default()
            .push(listener);
    }

    pub fn emit(&self, capability_id: &str, event: &str, payload: Value) {
        let key = format!("{}::{}", capability_id, event);
        let wild = format!("{}::*", capability_id);
        let listeners: Vec<CapabilityEventListener> = {
            let guard = self.inner.borrow();
            let mut out = Vec::new();
            if let Some(ls) = guard.listeners.get(&key) {
                out.extend(ls.iter().cloned());
            }
            if let Some(ls) = guard.listeners.get(&wild) {
                out.extend(ls.iter().cloned());
            }
            out
        };
        for l in listeners {
            l(event, payload.clone());
        }
    }

    /// Processes an incoming OS deep link / Universal Link / Android App Link URL,
    /// stores it as initial URL, emits `applinks::deepLink`, and returns the sanitized
    /// in-app route path (if valid) so `AloftScene` can navigate directly.
    pub fn handle_incoming_deep_link(&self, url: &str) -> Option<String> {
        let parsed = parse_deep_link(url);
        self.inner.borrow_mut().initial_url = Some(url.to_string());
        self.emit("applinks", "deepLink", parsed.clone());
        parsed
            .get("route")
            .and_then(|v| v.as_str())
            .and_then(sanitize_route)
    }
}

pub fn parse_deep_link(url: &str) -> Value {
    let trimmed = url.trim();
    let (scheme, rest) = match trimmed.split_once("://") {
        Some((s, r)) => (s.to_ascii_lowercase(), r),
        None => ("https".to_string(), trimmed),
    };
    let (authority_and_path, query) = match rest.split_once('?') {
        Some((ap, q)) => (ap, q),
        None => (rest, ""),
    };
    let (host, path) = match authority_and_path.split_once('/') {
        Some((h, p)) => (h, format!("/{}", p)),
        None => (authority_and_path, "/".to_string()),
    };
    let mut query_map = serde_json::Map::new();
    if !query.is_empty() {
        for pair in query.split('&') {
            if let Some((k, v)) = pair.split_once('=') {
                if !k.is_empty() {
                    query_map.insert(k.to_string(), Value::String(v.to_string()));
                }
            }
        }
    }
    let route = sanitize_route(&path).unwrap_or_else(|| "/".to_string());
    json!({
        "url": trimmed,
        "scheme": scheme,
        "host": host,
        "path": path,
        "route": route,
        "query": Value::Object(query_map)
    })
}

pub fn current_platform() -> &'static str {
    #[cfg(target_os = "android")]
    {
        return "android";
    }
    #[cfg(target_os = "ios")]
    {
        return "ios";
    }
    #[cfg(target_os = "macos")]
    {
        return "macos";
    }
    #[cfg(target_os = "windows")]
    {
        return "windows";
    }
    #[cfg(target_os = "linux")]
    {
        return "linux";
    }
    #[allow(unreachable_code)]
    "desktop"
}

fn launch_os_url(url: &str) -> Result<(), String> {
    #[cfg(target_os = "linux")]
    let cmd = ("xdg-open", vec![url]);
    #[cfg(target_os = "macos")]
    let cmd = ("open", vec![url]);
    #[cfg(target_os = "windows")]
    let cmd = ("cmd", vec!["/C", "start", "", url]);
    #[cfg(not(any(target_os = "linux", target_os = "macos", target_os = "windows")))]
    let cmd = ("", vec![url]);

    if cmd.0.is_empty() {
        return Ok(());
    }
    std::process::Command::new(cmd.0)
        .args(&cmd.1)
        .spawn()
        .map(|_| ())
        .map_err(|e| e.to_string())
}
