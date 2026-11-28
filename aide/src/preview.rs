//! Live `.aloft` parser -> `aloft_runtime::AloftScene` bridge powering A.IDE's right-side
//! In-App Web Browser & Mobile Device Simulator (zero WebView/GTK dependencies!).

use aloft_runtime::engine::{AloftScene, AloftSceneContext};
use aloft_runtime::node::UiNode;
use aloft_runtime::rpc::AloftRpcClient;
use aloft_runtime::security::AloftSecurityConfig;
use aloft_runtime::style::AloftThemeTokens;
use std::collections::BTreeMap;
use std::fs;
use std::path::Path;
use tiny_skia::Pixmap;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SimulatorMode {
    WebDesktop,
    MobileIos,
    MobileAndroid,
    DevicesPanel,
}

pub struct LiveSimulator {
    pub mode: SimulatorMode,
    pub route: String,
    pub available_routes: Vec<String>,
    pub scene: AloftScene,
    pub dark_preview: bool,
    pub rtl_mode: bool,
    pub landscape: bool,
    pub deep_link_input: String,
    pub last_deep_link_status: String,
    pub active_mocks: BTreeMap<String, String>,
    pub last_pixmap: Option<Pixmap>,
    pub last_vp_w: u32,
    pub last_vp_h: u32,
    pub dev_hmr_version: u64,
    pub dev_server_online: bool,
}

impl LiveSimulator {
    pub fn new(project_root: &Path) -> Self {
        let theme = load_project_theme(project_root);
        let rpc = AloftRpcClient::new("http://127.0.0.1:8080", AloftSecurityConfig::default());
        let mut sim = Self {
            mode: SimulatorMode::WebDesktop,
            route: "/gallery".into(),
            available_routes: vec!["/".into(), "/gallery".into(), "/login".into()],
            scene: AloftScene::new("A.IDE Live Simulator", theme, rpc),
            dark_preview: false,
            rtl_mode: false,
            landscape: false,
            deep_link_input: "aloft://app/gallery".into(),
            last_deep_link_status: "Ready (enter aloft:// or https:// URL)".into(),
            active_mocks: BTreeMap::new(),
            last_pixmap: None,
            last_vp_w: 0,
            last_vp_h: 0,
            dev_hmr_version: 0,
            dev_server_online: false,
        };
        sim.reload_from_project(project_root, None);
        sim
    }

    /// Checks a running local `aloft dev` server (`/__aloft/hmr`) with a short non-blocking timeout.
    /// Returns `true` when the dev server reports a newer HMR build version.
    pub fn poll_dev_hmr(&mut self) -> bool {
        use std::io::{Read, Write};
        use std::net::{SocketAddr, TcpStream};
        use std::time::Duration;

        let addr: SocketAddr = "127.0.0.1:8181".parse().unwrap();
        let Ok(mut stream) = TcpStream::connect_timeout(&addr, Duration::from_millis(35)) else {
            self.dev_server_online = false;
            return false;
        };
        let _ = stream.set_read_timeout(Some(Duration::from_millis(60)));
        let _ = stream.set_write_timeout(Some(Duration::from_millis(60)));
        if stream
            .write_all(b"GET /__aloft/hmr HTTP/1.1\r\nHost: 127.0.0.1:8181\r\nConnection: close\r\n\r\n")
            .is_err()
        {
            self.dev_server_online = false;
            return false;
        }
        let mut resp = String::new();
        let _ = stream.read_to_string(&mut resp);
        if let Some((_, body)) = resp.split_once("\r\n\r\n") {
            if let Ok(json) = serde_json::from_str::<serde_json::Value>(body.trim()) {
                self.dev_server_online = true;
                if let Some(v) = json.get("version").and_then(|n| n.as_u64()) {
                    if v > self.dev_hmr_version {
                        self.dev_hmr_version = v;
                        return true;
                    }
                }
            }
        }
        false
    }

    pub fn reload_from_project(&mut self, project_root: &Path, active_override: Option<(&str, &str)>) {
        let src_dir = if project_root.join("src").is_dir() {
            project_root.join("src")
        } else {
            project_root.to_path_buf()
        };

        let mut components: BTreeMap<String, String> = BTreeMap::new();
        let mut discovered_routes: Vec<(String, String)> = Vec::new();
        if let Ok(rd) = fs::read_dir(&src_dir) {
            for entry in rd.flatten() {
                let p = entry.path();
                if p.extension().and_then(|s| s.to_str()) == Some("aloft") {
                    if let Ok(content) = fs::read_to_string(&p) {
                        if let Some(name) = extract_component_name(&content) {
                            components.insert(name, content.clone());
                        }
                        if content.contains("::routes") {
                            for line in content.lines() {
                                let t = line.trim();
                                if let Some((lhs, rhs)) = t.split_once(':') {
                                    let path = rhs.trim().trim_end_matches(';').trim_matches('"');
                                    let page = lhs.trim();
                                    if path.starts_with('/') && !page.is_empty() && page.chars().next().map(|c| c.is_ascii_uppercase()).unwrap_or(false) {
                                        let guess_comp = page.replace("Page", "Component");
                                        discovered_routes.push((path.to_string(), guess_comp));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Apply unsaved active editor buffer override for instant live preview!
        if let Some((file_name, content)) = active_override {
            if file_name.ends_with(".aloft") {
                if let Some(name) = extract_component_name(content) {
                    components.insert(name.clone(), content.to_string());
                    if name.contains("Gallery") {
                        self.route = "/gallery".into();
                    } else if name.contains("Login") {
                        self.route = "/login".into();
                    } else if name.contains("Home") {
                        self.route = "/".into();
                    }
                }
            }
        }

        let theme = load_project_theme(project_root);
        if self.dark_preview != theme.is_dark() {
            theme.toggle_mode();
        }
        let rpc = AloftRpcClient::new("http://127.0.0.1:8080", AloftSecurityConfig::default());
        let mut scene = AloftScene::new("A.IDE Live Simulator", theme, rpc);

        let route_map: Vec<(String, String)> = if !discovered_routes.is_empty() {
            discovered_routes
        } else {
            vec![
                ("/".into(), "MyHomeComponent".into()),
                ("/gallery".into(), "GalleryComponent".into()),
                ("/login".into(), "LoginComponent".into()),
            ]
        };

        let mut routes_found = Vec::new();
        for (route_path, comp_name) in route_map {
            let src_opt = components
                .get(&comp_name)
                .cloned()
                .or_else(|| components.get(&comp_name.replace("Component", "View")).cloned())
                .or_else(|| components.values().next().cloned());
            if let Some(src) = src_opt {
                if !routes_found.contains(&route_path) {
                    routes_found.push(route_path.clone());
                }
                scene.register_route(
                    &route_path,
                    Box::new(move |ctx| parse_component_to_node(&src, ctx)),
                );
            }
        }

        if routes_found.is_empty() {
            routes_found.push("/".into());
            scene.register_route(
                "/",
                Box::new(|ctx| {
                    let mut p = BTreeMap::new();
                    p.insert("text".into(), "Open a .aloft component to preview live".into());
                    UiNode::new(ctx.next_uid(), "Header", "", p, BTreeMap::new(), vec![], &ctx.dom, &ctx.theme)
                }),
            );
        }

        if !routes_found.contains(&self.route) {
            self.route = routes_found[0].clone();
        }
        self.available_routes = routes_found;
        scene.navigate(&self.route);
        self.scene = scene;
        self.last_pixmap = None;
    }

    pub fn navigate(&mut self, route: &str) {
        self.route = route.to_string();
        self.scene.navigate(route);
        self.last_pixmap = None;
    }

    pub fn toggle_theme(&mut self) {
        self.dark_preview = !self.dark_preview;
        self.scene.ctx.theme.toggle_mode();
        self.scene.relayout();
        self.last_pixmap = None;
    }

    /// Toggles RTL / LTR direction (`@extendedweb/intl`) inside the live preview runtime.
    pub fn toggle_rtl(&mut self) {
        self.rtl_mode = !self.rtl_mode;
        let dir = if self.rtl_mode { "rtl" } else { "ltr" };
        let locale = if self.rtl_mode { "ar" } else { "en" };
        self.scene.ctx.state.set("dir", serde_json::json!(dir));
        self.scene.ctx.state.set("locale", serde_json::json!(locale));
        let _ = self.scene.ctx.capabilities.invoke(
            "intl",
            "setLocale",
            serde_json::json!({ "locale": locale, "direction": dir }),
        );
        self.scene.relayout();
        self.last_pixmap = None;
    }

    /// Simulates an incoming Universal Link / Android App Link / custom `aloft://` deep link.
    pub fn trigger_deep_link(&mut self, url: &str) -> String {
        let trimmed = url.trim();
        if trimmed.is_empty() {
            self.last_deep_link_status = "Enter a valid URL (e.g. aloft://app/login)".into();
            return self.last_deep_link_status.clone();
        }
        if let Some(resolved_route) = self.scene.ctx.handle_deep_link(trimmed) {
            self.route = resolved_route.clone();
            self.scene.navigate(&resolved_route);
            self.last_pixmap = None;
            self.last_deep_link_status = format!("Routed -> {resolved_route}");
        } else {
            self.last_deep_link_status = format!("Blocked or invalid URL: {trimmed}");
        }
        self.last_deep_link_status.clone()
    }

    /// Injects a hardware capability mock into the local preview runtime AND forwards it to
    /// `POST /__aloft/devtools/mock` if a local `aloft dev` server is running.
    pub fn apply_mock_preset(&mut self, preset: &str) -> String {
        let (cap, action, summary, payload) = match preset {
            "gps" => (
                "geolocation",
                "getCurrentPosition",
                "GPS 37.7749, -122.4194",
                serde_json::json!({ "latitude": 37.7749, "longitude": -122.4194, "accuracy": 5.0, "mock": true }),
            ),
            "camera" => (
                "camera",
                "capture",
                "Camera mock-frame.jpg",
                serde_json::json!({ "ok": true, "mimeType": "image/jpeg", "width": 1280, "height": 720, "mock": true }),
            ),
            "ble" => (
                "bluetooth",
                "scan",
                "BLE Aloft-Sensor (-42dBm)",
                serde_json::json!({ "devices": [{ "id": "AA:BB:CC:11:22:33", "name": "Aloft-Sensor-01", "rssi": -42 }], "mock": true }),
            ),
            "bio_pass" => (
                "biometrics",
                "authenticate",
                "Biometrics PASS",
                serde_json::json!({ "authenticated": true, "method": "faceid", "mock": true }),
            ),
            "bio_fail" => (
                "biometrics",
                "authenticate",
                "Biometrics FAIL",
                serde_json::json!({ "authenticated": false, "error": "User cancelled", "mock": true }),
            ),
            _ => return "Unknown mock preset".into(),
        };

        let payload_clone = payload.clone();
        let cap_str = cap.to_string();
        self.scene.ctx.capabilities.register(
            cap,
            format!("Mocked {cap} ({summary})"),
            true,
            std::rc::Rc::new(move |act, _params| {
                if act == "isAvailable" {
                    Ok(serde_json::json!({ "available": true, "capability": cap_str, "mock": true }))
                } else {
                    Ok(payload_clone.clone())
                }
            }),
        );
        self.active_mocks.insert(cap.to_string(), summary.to_string());
        self.post_dev_mock(cap, action, &payload);
        format!("Injected mock: {summary}")
    }

    pub fn clear_mocks(&mut self) {
        self.active_mocks.clear();
        self.scene.ctx.capabilities = aloft_runtime::AloftCapabilityRegistry::with_builtins();
        self.post_dev_mock("*", "clear", &serde_json::json!({ "clear": true }));
    }

    pub fn capability_count(&self) -> usize {
        self.scene.ctx.capabilities.list().len()
    }

    fn post_dev_mock(&self, capability: &str, action: &str, response: &serde_json::Value) {
        use std::io::Write;
        use std::net::{SocketAddr, TcpStream};
        use std::time::Duration;

        let addr: SocketAddr = "127.0.0.1:8181".parse().unwrap();
        let Ok(mut stream) = TcpStream::connect_timeout(&addr, Duration::from_millis(25)) else {
            return;
        };
        let _ = stream.set_write_timeout(Some(Duration::from_millis(50)));
        let body = serde_json::json!({
            "capability": capability,
            "action": action,
            "response": response,
        })
        .to_string();
        let req = format!(
            "POST /__aloft/devtools/mock HTTP/1.1\r\nHost: 127.0.0.1:8181\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
            body.len(),
            body
        );
        let _ = stream.write_all(req.as_bytes());
    }

    pub fn ensure_rendered(&mut self, width: u32, height: u32) -> &Pixmap {
        let w = width.max(120);
        let h = height.max(120);
        if self.last_pixmap.is_none() || self.last_vp_w != w || self.last_vp_h != h {
            let pm = self.scene.render_to_pixmap(w, h, 1.0);
            self.last_pixmap = Some(pm);
            self.last_vp_w = w;
            self.last_vp_h = h;
        }
        self.last_pixmap.as_ref().unwrap()
    }

    pub fn invalidate(&mut self) {
        self.last_pixmap = None;
    }

    pub fn on_click(&mut self, local_x: f32, local_y: f32) {
        self.scene.on_pointer_down(local_x, local_y);
        self.route = self.scene.current_route.clone();
        self.dark_preview = self.scene.ctx.theme.is_dark();
        self.last_pixmap = None;
    }

    pub fn on_scroll(&mut self, delta_y: f32) {
        self.scene.on_scroll(delta_y);
        self.last_pixmap = None;
    }
}

fn load_project_theme(project_root: &Path) -> AloftThemeTokens {
    let tokens = AloftThemeTokens::default();
    let candidate = project_root.join("src").join("MyTheme.aloft");
    if let Ok(text) = fs::read_to_string(candidate) {
        for line in text.lines() {
            let t = line.trim();
            for key in ["primary", "secondary", "red", "green", "blue"] {
                if let Some(rest) = t.strip_prefix(&format!("{key}:")) {
                    let val = rest.trim().trim_end_matches(',').trim_matches('"').trim_matches('\'');
                    if val.starts_with('#') {
                        let mapped = match key {
                            "red" => "error",
                            "green" => "success",
                            "blue" => "info",
                            other => other,
                        };
                        tokens.put_light(mapped, val);
                    }
                }
            }
        }
    }
    tokens
}

fn extract_component_name(src: &str) -> Option<String> {
    for line in src.lines() {
        let t = line.trim();
        if let Some(rest) = t.strip_prefix("component ") {
            let name = rest
                .split(|c: char| !c.is_ascii_alphanumeric() && c != '_')
                .next()
                .unwrap_or("")
                .trim();
            if !name.is_empty() {
                return Some(name.to_string());
            }
        }
    }
    None
}

/// Lightweight recursive-descent `.aloft` component tree parser for instant live preview.
fn parse_component_to_node(src: &str, ctx: &AloftSceneContext) -> UiNode {
    if let Some(mount_idx) = src.find("mount:") {
        let rest = &src[mount_idx + "mount:".len()..];
        let mut p = AloftTreeParser::new(rest);
        if let Some(node) = p.parse_element(ctx) {
            return node;
        }
    }
    let mut props = BTreeMap::new();
    props.insert("text".into(), "Live Preview".into());
    UiNode::new(ctx.next_uid(), "Header", "", props, BTreeMap::new(), vec![], &ctx.dom, &ctx.theme)
}

struct AloftTreeParser<'a> {
    bytes: &'a [u8],
    src: &'a str,
    pos: usize,
}

impl<'a> AloftTreeParser<'a> {
    fn new(src: &'a str) -> Self {
        Self { bytes: src.as_bytes(), src, pos: 0 }
    }

    fn skip_ws(&mut self) {
        let n = self.bytes.len();
        while self.pos < n {
            let b = self.bytes[self.pos];
            if b.is_ascii_whitespace() {
                self.pos += 1;
            } else if b == b'/' && self.pos + 1 < n && self.bytes[self.pos + 1] == b'/' {
                while self.pos < n && self.bytes[self.pos] != b'\n' {
                    self.pos += 1;
                }
            } else if b == b'/' && self.pos + 1 < n && self.bytes[self.pos + 1] == b'*' {
                self.pos += 2;
                while self.pos + 1 < n && !(self.bytes[self.pos] == b'*' && self.bytes[self.pos + 1] == b'/') {
                    self.pos += 1;
                }
                self.pos = (self.pos + 2).min(n);
            } else {
                break;
            }
        }
    }

    fn peek(&mut self) -> Option<u8> {
        self.skip_ws();
        self.bytes.get(self.pos).copied()
    }

    fn parse_ident(&mut self) -> String {
        self.skip_ws();
        let start = self.pos;
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            if b.is_ascii_alphanumeric() || b == b'_' || b == b'-' {
                self.pos += 1;
            } else {
                break;
            }
        }
        self.src[start..self.pos].to_string()
    }

    fn parse_string(&mut self) -> String {
        self.skip_ws();
        if self.pos >= self.bytes.len() {
            return String::new();
        }
        let quote = self.bytes[self.pos];
        if quote != b'"' && quote != b'\'' {
            return String::new();
        }
        self.pos += 1;
        let mut out = String::new();
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            if b == b'\\' && self.pos + 1 < self.bytes.len() {
                self.pos += 1;
                let esc = self.bytes[self.pos] as char;
                out.push(match esc {
                    'n' => '\n',
                    't' => '\t',
                    other => other,
                });
                self.pos += 1;
                continue;
            }
            if b == quote {
                self.pos += 1;
                break;
            }
            let ch = self.src[self.pos..].chars().next().unwrap_or(' ');
            out.push(ch);
            self.pos += ch.len_utf8();
        }
        out
    }

    fn parse_element(&mut self, ctx: &AloftSceneContext) -> Option<UiNode> {
        let name = self.parse_ident();
        if name.is_empty() {
            return None;
        }
        if self.peek() != Some(b'(') {
            return None;
        }
        self.pos += 1; // '('

        let mut props: BTreeMap<String, String> = BTreeMap::new();
        let mut children: Vec<UiNode> = Vec::new();
        let mut table_rows: Vec<Vec<String>> = Vec::new();
        let mut id = String::new();

        while let Some(b) = self.peek() {
            if b == b')' {
                self.pos += 1;
                break;
            }
            if b == b',' {
                self.pos += 1;
                continue;
            }

            let saved = self.pos;
            let key = self.parse_ident();
            if !key.is_empty() && self.peek() == Some(b':') {
                self.pos += 1; // ':'
                let next = self.peek();
                match next {
                    Some(b'"') | Some(b'\'') => {
                        let v = self.parse_string();
                        if key == "id" {
                            id = v.clone();
                        }
                        props.insert(key, v);
                    }
                    Some(b'[') => {
                        self.pos += 1; // '['
                        if key == "rows" {
                            while let Some(lb) = self.peek() {
                                if lb == b']' {
                                    self.pos += 1;
                                    break;
                                }
                                if lb == b',' {
                                    self.pos += 1;
                                    continue;
                                }
                                if lb == b'"' || lb == b'\'' {
                                    let row_s = self.parse_string();
                                    let cells: Vec<String> = row_s
                                        .split('|')
                                        .map(|c| c.trim().to_string())
                                        .collect();
                                    table_rows.push(cells);
                                } else {
                                    self.pos += 1;
                                }
                            }
                        } else {
                            while let Some(lb) = self.peek() {
                                if lb == b']' {
                                    self.pos += 1;
                                    break;
                                }
                                if lb == b',' {
                                    self.pos += 1;
                                    continue;
                                }
                                let before = self.pos;
                                if let Some(child) = self.parse_element(ctx) {
                                    children.push(child);
                                } else if self.pos == before {
                                    self.skip_value();
                                }
                            }
                        }
                    }
                    Some(c) if c.is_ascii_uppercase() => {
                        let before = self.pos;
                        if let Some(child) = self.parse_element(ctx) {
                            children.push(child.with_slot(&key));
                        } else {
                            self.pos = before;
                            let v = self.parse_atom();
                            props.insert(key, v);
                        }
                    }
                    _ => {
                        let v = self.parse_atom();
                        props.insert(key, v);
                    }
                }
            } else {
                self.pos = saved;
                if let Some(child) = self.parse_element(ctx) {
                    children.push(child);
                } else {
                    self.skip_value();
                }
            }
        }

        let mut node = UiNode::new(ctx.next_uid(), &name, &id, props, BTreeMap::new(), children, &ctx.dom, &ctx.theme);
        if !table_rows.is_empty() {
            node.table_rows = table_rows;
        }
        Some(node)
    }

    fn parse_atom(&mut self) -> String {
        self.skip_ws();
        let start = self.pos;
        let mut depth = 0usize;
        while self.pos < self.bytes.len() {
            let b = self.bytes[self.pos];
            match b {
                b'(' | b'[' | b'{' => depth += 1,
                b')' | b']' | b'}' => {
                    if depth == 0 {
                        break;
                    }
                    depth -= 1;
                }
                b',' if depth == 0 => break,
                _ => {}
            }
            self.pos += 1;
        }
        self.src[start..self.pos].trim().to_string()
    }

    fn skip_value(&mut self) {
        let start = self.pos;
        let _ = self.parse_atom();
        if self.pos == start && self.pos < self.bytes.len() {
            self.pos += 1;
        }
    }
}
