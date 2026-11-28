//! Built-in Aloft & Java 25 Language Server / Autocomplete / Hover / Go-to-Definition engine
//! + optional external JSON-RPC 2.0 stdio LSP bridge (e.g., `jdtls` when available on PATH).

use crate::editor::EditorTab;
use crate::syntax::Language;
use std::collections::BTreeMap;
use std::fs;
use std::io::{BufRead, BufReader, Write};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CompletionKind {
    Component,
    Property,
    Keyword,
    Type,
    Method,
    Snippet,
    Selector,
    Annotation,
    Symbol,
}

impl CompletionKind {
    pub fn badge(self) -> &'static str {
        match self {
            Self::Component => "C",
            Self::Property => "P",
            Self::Keyword => "K",
            Self::Type => "T",
            Self::Method => "M",
            Self::Snippet => "S",
            Self::Selector => "#",
            Self::Annotation => "@",
            Self::Symbol => "λ",
        }
    }
}

#[derive(Debug, Clone)]
pub struct CompletionItem {
    pub label: String,
    pub insert_text: String,
    pub detail: String,
    pub documentation: String,
    pub kind: CompletionKind,
}

#[derive(Debug, Clone)]
pub struct SymbolLocation {
    pub name: String,
    pub kind: String,
    pub file: PathBuf,
    pub line: usize, // 1-based
    pub detail: String,
}

#[derive(Debug, Clone)]
pub struct HoverInfo {
    pub title: String,
    pub signature: String,
    pub docs: String,
}

pub struct CompletionPopup {
    pub visible: bool,
    pub prefix: String,
    pub start_col: usize,
    pub items: Vec<CompletionItem>,
    pub selected: usize,
}

impl CompletionPopup {
    pub fn new() -> Self {
        Self {
            visible: false,
            prefix: String::new(),
            start_col: 0,
            items: Vec::new(),
            selected: 0,
        }
    }

    pub fn close(&mut self) {
        self.visible = false;
        self.items.clear();
        self.selected = 0;
    }

    pub fn move_up(&mut self) {
        if !self.items.is_empty() {
            self.selected = if self.selected == 0 { self.items.len() - 1 } else { self.selected - 1 };
        }
    }

    pub fn move_down(&mut self) {
        if !self.items.is_empty() {
            self.selected = (self.selected + 1) % self.items.len();
        }
    }

    pub fn selected_item(&self) -> Option<&CompletionItem> {
        self.items.get(self.selected)
    }
}

/// Optional external JSON-RPC 2.0 stdio LSP process (e.g. `jdtls` for full Java semantic LSP).
pub struct ExternalLspBridge {
    pub server_name: String,
    child: Option<Child>,
    next_id: u64,
}

impl ExternalLspBridge {
    pub fn probe_and_connect(project_root: &Path) -> Self {
        // Probe if `jdtls` is installed on PATH; never fail if absent (embedded engine handles everything)
        let jdtls = Command::new("jdtls")
            .stdin(Stdio::piped())
            .stdout(Stdio::piped())
            .stderr(Stdio::null())
            .spawn();
        match jdtls {
            Ok(mut child) => {
                let mut bridge = Self {
                    server_name: "jdtls + Aloft-LSP".into(),
                    child: None,
                    next_id: 1,
                };
                if let Some(stdin) = child.stdin.as_mut() {
                    let init_req = serde_json::json!({
                        "jsonrpc": "2.0",
                        "id": 1,
                        "method": "initialize",
                        "params": {
                            "processId": std::process::id(),
                            "rootUri": format!("file://{}", project_root.display()),
                            "capabilities": {}
                        }
                    });
                    let _ = send_jsonrpc(stdin, &init_req);
                }
                bridge.child = Some(child);
                bridge
            }
            Err(_) => Self {
                server_name: "Aloft-LSP + Java-LS (Built-In)".into(),
                child: None,
                next_id: 1,
            },
        }
    }

    pub fn is_external_connected(&self) -> bool {
        self.child.is_some()
    }
}

impl Drop for ExternalLspBridge {
    fn drop(&mut self) {
        if let Some(mut c) = self.child.take() {
            let _ = c.kill();
        }
    }
}

fn send_jsonrpc(w: &mut impl Write, payload: &serde_json::Value) -> std::io::Result<()> {
    let body = payload.to_string();
    write!(w, "Content-Length: {}\r\n\r\n{}", body.len(), body)?;
    w.flush()
}

#[allow(dead_code)]
fn read_jsonrpc(r: &mut BufReader<impl std::io::Read>) -> Option<serde_json::Value> {
    let mut content_len = 0usize;
    let mut header = String::new();
    loop {
        header.clear();
        if r.read_line(&mut header).ok()? == 0 {
            return None;
        }
        let t = header.trim();
        if t.is_empty() {
            break;
        }
        if let Some(v) = t.strip_prefix("Content-Length:") {
            content_len = v.trim().parse().unwrap_or(0);
        }
    }
    if content_len == 0 {
        return None;
    }
    let mut buf = vec![0u8; content_len];
    std::io::Read::read_exact(r, &mut buf).ok()?;
    serde_json::from_slice(&buf).ok()
}

pub struct LanguageEngine {
    pub symbols: BTreeMap<String, SymbolLocation>,
    pub element_ids: Vec<String>,
    pub live_capabilities: Vec<(String, String)>,
    pub popup: CompletionPopup,
    pub hover: Option<HoverInfo>,
    pub lsp_bridge: ExternalLspBridge,
}

impl LanguageEngine {
    pub fn new(project_root: &Path) -> Self {
        let mut engine = Self {
            symbols: BTreeMap::new(),
            element_ids: Vec::new(),
            live_capabilities: Vec::new(),
            popup: CompletionPopup::new(),
            hover: None,
            lsp_bridge: ExternalLspBridge::probe_and_connect(project_root),
        };
        engine.reindex_workspace(project_root);
        engine
    }

    /// Queries a running local `aloft dev` server (`GET /__aloft/capabilities`) to augment
    /// autocomplete & hover with dynamically loaded project/community module capabilities.
    pub fn refresh_live_capabilities(&mut self, port: u16) -> usize {
        use std::io::Read;
        use std::net::{SocketAddr, TcpStream};
        use std::time::Duration;

        let addr: SocketAddr = format!("127.0.0.1:{port}").parse().unwrap();
        let Ok(mut stream) = TcpStream::connect_timeout(&addr, Duration::from_millis(40)) else {
            return 0;
        };
        let _ = stream.set_read_timeout(Some(Duration::from_millis(80)));
        let _ = stream.set_write_timeout(Some(Duration::from_millis(60)));
        let req = format!("GET /__aloft/capabilities HTTP/1.1\r\nHost: 127.0.0.1:{port}\r\nConnection: close\r\n\r\n");
        if stream.write_all(req.as_bytes()).is_err() {
            return 0;
        }
        let mut resp = String::new();
        let _ = stream.read_to_string(&mut resp);
        if let Some((_, body)) = resp.split_once("\r\n\r\n") {
            if let Ok(json) = serde_json::from_str::<serde_json::Value>(body.trim()) {
                if let Some(arr) = json.get("capabilities").and_then(|v| v.as_array()) {
                    self.live_capabilities.clear();
                    for item in arr {
                        if let Some(id) = item.get("id").and_then(|v| v.as_str()) {
                            let desc = item.get("description").and_then(|v| v.as_str()).unwrap_or("Aloft Capability");
                            self.live_capabilities.push((id.to_string(), desc.to_string()));
                        }
                    }
                    return self.live_capabilities.len();
                }
            }
        }
        0
    }

    pub fn server_status(&self) -> &str {
        &self.lsp_bridge.server_name
    }

    pub fn reindex_workspace(&mut self, root: &Path) {
        self.symbols.clear();
        self.element_ids.clear();
        let mut files = Vec::new();
        collect_indexable_files(root, &mut files);
        for p in files {
            if let Ok(text) = fs::read_to_string(&p) {
                self.index_source(&p, &text);
            }
        }
    }

    pub fn index_source(&mut self, path: &Path, text: &str) {
        let is_java = path.extension().and_then(|s| s.to_str()) == Some("java");
        for (idx, line) in text.lines().enumerate() {
            let lno = idx + 1;
            let t = line.trim();
            if is_java {
                for kw in ["class ", "interface ", "record ", "enum "] {
                    if let Some(pos) = t.find(kw) {
                        let rest = &t[pos + kw.len()..];
                        let name: String = rest
                            .chars()
                            .take_while(|c| c.is_ascii_alphanumeric() || *c == '_')
                            .collect();
                        if !name.is_empty() {
                            self.symbols.insert(
                                name.clone(),
                                SymbolLocation {
                                    name,
                                    kind: kw.trim().to_string(),
                                    file: path.to_path_buf(),
                                    line: lno,
                                    detail: t.to_string(),
                                },
                            );
                        }
                    }
                }
            } else {
                for kw in [
                    "::project ", "::routes ", "::page ", "::callable ",
                    "component ", "model ", "theme ", "module ", "element ", "query ", "class ",
                ] {
                    if let Some(rest) = t.strip_prefix(kw) {
                        let name: String = rest
                            .trim()
                            .chars()
                            .take_while(|c| c.is_ascii_alphanumeric() || *c == '_')
                            .collect();
                        if !name.is_empty() {
                            self.symbols.insert(
                                name.clone(),
                                SymbolLocation {
                                    name,
                                    kind: kw.trim().to_string(),
                                    file: path.to_path_buf(),
                                    line: lno,
                                    detail: t.to_string(),
                                },
                            );
                        }
                    }
                }
                if let Some(pos) = t.find("id:") {
                    let rest = t[pos + 3..].trim();
                    if let Some(q) = rest.strip_prefix('"') {
                        if let Some(end) = q.find('"') {
                            let id = q[..end].to_string();
                            if !id.is_empty() && !self.element_ids.contains(&id) {
                                self.element_ids.push(id);
                            }
                        }
                    }
                }
            }
        }
    }

    /// Compute context-aware autocomplete candidates at the cursor of `tab`.
    pub fn complete_at(&self, tab: &EditorTab) -> (usize, String, Vec<CompletionItem>) {
        let line = tab.lines.get(tab.cursor_line).map(String::as_str).unwrap_or("");
        let before: String = line.chars().take(tab.cursor_col).collect();

        // Determine prefix token and start column
        let mut start_col = tab.cursor_col;
        let chars: Vec<char> = before.chars().collect();
        while start_col > 0 {
            let c = chars[start_col - 1];
            if c.is_ascii_alphanumeric() || c == '_' || c == ':' || c == '@' || c == '#' || c == '-' {
                start_col -= 1;
            } else {
                break;
            }
        }
        let prefix: String = chars[start_col..].iter().collect();
        let prefix_lower = prefix.to_ascii_lowercase();

        let mut candidates = Vec::new();
        match tab.language {
            Language::Aloft => self.aloft_completions(tab, &before, &prefix, &mut candidates),
            Language::Java => self.java_completions(&before, &prefix, &mut candidates),
            _ => {}
        }

        // Filter and sort by prefix match
        let mut filtered: Vec<CompletionItem> = candidates
            .into_iter()
            .filter(|c| {
                if prefix_lower.is_empty() {
                    true
                } else {
                    c.label.to_ascii_lowercase().starts_with(&prefix_lower)
                        || c.label.to_ascii_lowercase().contains(&prefix_lower)
                }
            })
            .collect();

        filtered.sort_by(|a, b| {
            let a_starts = a.label.to_ascii_lowercase().starts_with(&prefix_lower);
            let b_starts = b.label.to_ascii_lowercase().starts_with(&prefix_lower);
            b_starts.cmp(&a_starts).then_with(|| a.label.cmp(&b.label))
        });
        filtered.truncate(12);
        (start_col, prefix, filtered)
    }

    pub fn trigger_autocomplete(&mut self, tab: &EditorTab, explicit: bool) {
        let (start_col, prefix, items) = self.complete_at(tab);
        if items.is_empty() || (!explicit && prefix.is_empty() && !ends_with_trigger(tab)) {
            self.popup.close();
            return;
        }
        self.popup.visible = true;
        self.popup.start_col = start_col;
        self.popup.prefix = prefix;
        self.popup.items = items;
        self.popup.selected = 0;
    }

    pub fn hover_at(&self, tab: &EditorTab) -> Option<HoverInfo> {
        // Check qualified `Module.method` hover first (e.g. Camera.capture, Crypto.mlKemKeyPair)
        if let Some((owner, member)) = qualified_member_at_cursor(tab) {
            if let Some((pkg, sig, doc)) = builtin_module_method_spec(&owner, &member) {
                return Some(HoverInfo {
                    title: format!("{owner}.{member}"),
                    signature: format!("{sig}  ({pkg})"),
                    docs: doc.to_string(),
                });
            }
        }
        let word = word_at_cursor(tab)?;
        if let Some(m) = find_builtin_module(&word) {
            return Some(HoverInfo {
                title: word,
                signature: format!("module {} ({})", m.package, m.capability_id),
                docs: m.summary.to_string(),
            });
        }
        if let Some((sig, docs)) = aloft_component_spec(&word) {
            return Some(HoverInfo {
                title: word,
                signature: sig.to_string(),
                docs: docs.to_string(),
            });
        }
        if let Some(sym) = self.symbols.get(&word) {
            return Some(HoverInfo {
                title: sym.name.clone(),
                signature: format!("{} ({})", sym.kind, sym.file.file_name().and_then(|s| s.to_str()).unwrap_or("")),
                docs: sym.detail.clone(),
            });
        }
        if let Some((sig, docs)) = java_sdk_hover(&word) {
            return Some(HoverInfo {
                title: word,
                signature: sig.to_string(),
                docs: docs.to_string(),
            });
        }
        None
    }

    pub fn goto_definition(&self, tab: &EditorTab) -> Option<SymbolLocation> {
        let word = word_at_cursor(tab)?;
        self.symbols.get(&word).cloned()
    }

    fn aloft_completions(&self, tab: &EditorTab, before: &str, prefix: &str, out: &mut Vec<CompletionItem>) {
        // 0. Built-in @extendedweb/* module dot-member completion (e.g. `Camera.`, `Intl.t`, `Bitwise.set`)
        if let Some(owner) = dot_receiver_before_prefix(before, prefix) {
            if let Some(module_spec) = find_builtin_module(&owner) {
                for &(method, sig, snippet, doc) in module_spec.methods {
                    out.push(CompletionItem {
                        label: method.into(),
                        insert_text: snippet.into(),
                        detail: format!("{} — {}", sig, module_spec.package),
                        documentation: doc.into(),
                        kind: CompletionKind::Method,
                    });
                }
                return;
            }
        }

        // 1. #elementId selector completion
        if prefix.starts_with('#') {
            for id in &self.element_ids {
                out.push(CompletionItem {
                    label: format!("#{id}"),
                    insert_text: format!("#{id}"),
                    detail: "Element ID".into(),
                    documentation: format!("Reference element with id: \"{id}\""),
                    kind: CompletionKind::Selector,
                });
            }
            return;
        }

        // 2. ::directive completion
        if prefix.starts_with(':') {
            for (dir, snip, doc) in [
                ("::project", "::project MyApp {\n    routes: default\n}", "Singleton Aloft project manifest"),
                ("::routes", "::routes default {\n    \"/\": HomePage\n}", "HTTP & native route table"),
                ("::page", "::page MyPage {\n    title: \"Page\"\n    component: MyComponent\n}", "Routable Aloft page declaration"),
                ("::callable", "::callable apiMethod() {\n    return null\n}", "Backend RPC callable endpoint"),
            ] {
                out.push(CompletionItem {
                    label: dir.into(),
                    insert_text: snip.into(),
                    detail: "Aloft Directive".into(),
                    documentation: doc.into(),
                    kind: CompletionKind::Keyword,
                });
            }
            return;
        }

        // 3. Variant string completion inside `variant: "...`
        if before.contains("variant:") && before.ends_with('"') {
            for v in ["primary", "secondary", "soft primary", "soft secondary", "surface", "outline", "ghost", "success", "warning", "error", "muted", "page"] {
                out.push(CompletionItem {
                    label: v.into(),
                    insert_text: v.into(),
                    detail: "Aloft OS UI Variant".into(),
                    documentation: format!("Radix + OS UI variant `{v}`"),
                    kind: CompletionKind::Property,
                });
            }
            return;
        }

        // 4. Inside a component constructor call -> suggest that component's properties!
        if let Some(enclosing) = find_enclosing_component(tab) {
            for (prop, ty, doc) in component_properties(&enclosing) {
                out.push(CompletionItem {
                    label: format!("{prop}:"),
                    insert_text: if ty == "string" {
                        format!("{prop}: \"\"")
                    } else if ty == "children" {
                        format!("{prop}: [\n        \n    ]")
                    } else if ty == "bool" {
                        format!("{prop}: true")
                    } else {
                        format!("{prop}: ")
                    },
                    detail: format!("{enclosing}.{prop} ({ty})"),
                    documentation: doc.into(),
                    kind: CompletionKind::Property,
                });
            }
        }

        // 5. All Aloft OS UI built-in components (Radix + Win11 + macOS/iOS)
        for &(name, sig, doc) in ALOFT_COMPONENT_CATALOG {
            out.push(CompletionItem {
                label: name.into(),
                insert_text: format!("{name}()"),
                detail: sig.into(),
                documentation: doc.into(),
                kind: CompletionKind::Component,
            });
        }

        // 5b. Built-in @extendedweb/* module classes (23 modules / 25 exported classes)
        for m in BUILTIN_MODULES_CATALOG {
            out.push(CompletionItem {
                label: m.class_name.into(),
                insert_text: m.class_name.into(),
                detail: format!("{} (capability: {})", m.package, m.capability_id),
                documentation: m.summary.into(),
                kind: CompletionKind::Type,
            });
        }

        // 6. Workspace-defined components, models, themes, pages, and aloft_modules/ packages
        for sym in self.symbols.values() {
            out.push(CompletionItem {
                label: sym.name.clone(),
                insert_text: sym.name.clone(),
                detail: format!("Workspace {}", sym.kind),
                documentation: sym.detail.clone(),
                kind: CompletionKind::Symbol,
            });
        }

        // 7. Structural Aloft keywords & native built-in functions (UI mount/slots, state, stdlib)
        for (kw, ins, det, doc, kind) in [
            ("component", "component", "Aloft Keyword", "Declare a reusable Aloft UI component", CompletionKind::Keyword),
            ("mount:", "mount:", "Aloft Keyword", "Root UI element tree for a component", CompletionKind::Keyword),
            ("model", "model", "Aloft Keyword", "Declare a persistent SQLite/ORM model", CompletionKind::Keyword),
            ("theme", "theme", "Aloft Keyword", "Declare a Radix/OS UI theme configuration", CompletionKind::Keyword),
            ("query", "query", "Aloft Keyword", "Declare a typed database query", CompletionKind::Keyword),
            ("update", "update", "Aloft Keyword", "Declare a frontend/backend reactive state update handler", CompletionKind::Keyword),
            ("slot", "slot", "Aloft Keyword", "Declare a named component slot", CompletionKind::Keyword),
            ("mount", "mount(\"#target\", \"ComponentName\")", "Native UI Function", "Dynamically replace a mounted component inside a page or container", CompletionKind::Method),
            ("unmount", "unmount(\"#target\")", "Native UI Function", "Clear/unmount a dynamically mounted component target", CompletionKind::Method),
            ("setSlot", "setSlot(\"header\", \"Content\")", "Native Slot Function", "Dynamically update a named component/layout slot", CompletionKind::Method),
            ("clearSlot", "clearSlot(\"header\")", "Native Slot Function", "Clear a named slot's rendered content", CompletionKind::Method),
            ("show", "show(\"#elementId\")", "Native UI Function", "Make a hidden element visible", CompletionKind::Method),
            ("hide", "hide(\"#elementId\")", "Native UI Function", "Hide an element by ID", CompletionKind::Method),
            ("toggle", "toggle(\"#elementId\")", "Native UI Function", "Toggle visibility of an element by ID", CompletionKind::Method),
            ("toast", "toast(\"Saved!\", \"success\")", "Native UI Function", "Display a transient UI toast notification", CompletionKind::Method),
            ("notify", "notify(\"Title\", \"Message\", \"info\")", "Native UI Function", "Display a titled notification toast", CompletionKind::Method),
            ("setTitle", "setTitle(\"New Title\")", "Native UI Function", "Update the browser tab or native window title", CompletionKind::Method),
            ("setState", "setState(\"key\", value)", "Native State Function", "Set a reactive state key", CompletionKind::Method),
            ("getState", "getState(\"key\")", "Native State Function", "Read a reactive state key", CompletionKind::Method),
            ("redirect", "redirect(\"/path\")", "Native Router Function", "Navigate to another route path", CompletionKind::Method),
            ("len", "len(value)", "Native Stdlib", "Return length of string, array, or object", CompletionKind::Method),
            ("toFixed", "toFixed(value, 2)", "Native Stdlib", "Format a number with fixed decimal digits", CompletionKind::Method),
            ("jsonEncode", "jsonEncode(value)", "Native Stdlib", "Serialize a value to JSON string", CompletionKind::Method),
            ("jsonDecode", "jsonDecode(str)", "Native Stdlib", "Parse a JSON string into an object/array", CompletionKind::Method),
            ("now", "now()", "Native Stdlib", "Current Unix timestamp in milliseconds", CompletionKind::Method),
            ("isoNow", "isoNow()", "Native Stdlib", "Current UTC ISO-8601 timestamp string", CompletionKind::Method),
        ] {
            out.push(CompletionItem {
                label: kw.into(),
                insert_text: ins.into(),
                detail: det.into(),
                documentation: doc.into(),
                kind,
            });
        }
    }

    fn java_completions(&self, before: &str, prefix: &str, out: &mut Vec<CompletionItem>) {
        // 1. Annotations after `@`
        if prefix.starts_with('@') {
            for (ann, doc) in [
                ("@Override", "Override a superclass or StyleModule method"),
                ("@Deprecated", "Mark API as deprecated"),
                ("@SuppressWarnings", "Suppress compiler warnings"),
            ] {
                out.push(CompletionItem {
                    label: ann.into(),
                    insert_text: ann.into(),
                    detail: "Java Annotation".into(),
                    documentation: doc.into(),
                    kind: CompletionKind::Annotation,
                });
            }
            return;
        }

        // 2. ModuleElement helper methods after `e.`
        if before.trim_end().ends_with("e.") || before.contains("e.") && before.rfind("e.") >= Some(before.len().saturating_sub(prefix.len() + 2)) {
            for (lbl, ins, det, doc) in [
                ("addClasses", "addClasses(\"root\", \"\")", "void addClasses(String slot, String... classes)", "Attach flat Aloft OS UI classes to a named element slot"),
                ("addSubclasses", "addSubclasses(\"root\", \"variant\", \"class\")", "void addSubclasses(String slot, String... kvPairs)", "Map variant/size tokens to Radix/OS UI CSS classes"),
                ("addAttributes", "addAttributes(\"root\", \"role\", \"\")", "void addAttributes(String slot, String key, String val)", "Attach semantic/ARIA HTML attributes to a slot"),
            ] {
                out.push(CompletionItem {
                    label: lbl.into(),
                    insert_text: ins.into(),
                    detail: det.into(),
                    documentation: doc.into(),
                    kind: CompletionKind::Method,
                });
            }
            return;
        }

        // 3. Aloft property types after `T.`
        if before.trim_end().ends_with("T.") || before.contains("T.") && before.rfind("T.") >= Some(before.len().saturating_sub(prefix.len() + 2)) {
            for (m, det) in [
                ("string()", "Aloft String property type"),
                ("number()", "Aloft Number property type"),
                ("bool()", "Aloft Boolean property type"),
                ("dynamic()", "Aloft Dynamic/List property type"),
                ("child()", "Aloft Single-child component slot"),
                ("style()", "Aloft Inline style property"),
            ] {
                out.push(CompletionItem {
                    label: m.into(),
                    insert_text: m.into(),
                    detail: det.into(),
                    documentation: format!("Property schema declaration `T.{m}`"),
                    kind: CompletionKind::Method,
                });
            }
            return;
        }

        // 4. Java Aloft SDK types & StyleModule overrides
        for (lbl, ins, det, doc, kind) in [
            ("DefaultModule", "DefaultModule", "io.extendedweb.aloft.lib.DefaultModule", "Default Aloft OS UI StyleModule (Radix Colors v3 + Win11 + macOS/iOS)", CompletionKind::Type),
            ("StyleModule", "StyleModule", "io.extendedweb.aloft.lib.StyleModule", "Base class for custom Aloft CSS/Style modules", CompletionKind::Type),
            ("ModuleElement", "ModuleElement", "io.extendedweb.aloft.lib.ModuleElement", "Slot class/subclass/attribute mapping builder", CompletionKind::Type),
            ("AloftElement", "AloftElement", "io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement", "Base class for custom built-in Aloft UI elements", CompletionKind::Type),
            ("HtmlElement", "HtmlElement", "io.extendedweb.aloft.lib.html.elements.HtmlElement", "DOM node emitted by AloftElement.create()", CompletionKind::Type),
            ("AloftObjectProperties", "AloftObjectProperties", "io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties", "Schema of accepted props on an AloftElement", CompletionKind::Type),
            ("buttonAloftElement", "@Override protected ModuleElement buttonAloftElement(ModuleElement e) {\n        return super.buttonAloftElement(e);\n    }", "StyleModule override", "Customize Button classes & Radix variants", CompletionKind::Method),
            ("cardAloftElement", "@Override protected ModuleElement cardAloftElement(ModuleElement e) {\n        return super.cardAloftElement(e);\n    }", "StyleModule override", "Customize Card surface & shadow classes", CompletionKind::Method),
            ("datePickerAloftElement", "@Override protected ModuleElement datePickerAloftElement(ModuleElement e) {\n        return super.datePickerAloftElement(e);\n    }", "StyleModule override", "Customize Radix calendar DatePicker slots", CompletionKind::Method),
            ("richTextAreaAloftElement", "@Override protected ModuleElement richTextAreaAloftElement(ModuleElement e) {\n        return super.richTextAreaAloftElement(e);\n    }", "StyleModule override", "Customize RichTextArea toolbar & editor slots", CompletionKind::Method),
            ("registerColors", "@Override public void registerColors(Colors colors) {\n        super.registerColors(colors);\n    }", "StyleModule override", "Override theme CSS variables & Radix tokens", CompletionKind::Method),
            ("varObject", "String.valueOf((Object) var(\"\"))", "Safe generic var() cast", "Prevents Java char[] overload ClassCastException on AloftElement.var()", CompletionKind::Snippet),
        ] {
            out.push(CompletionItem {
                label: lbl.into(),
                insert_text: ins.into(),
                detail: det.into(),
                documentation: doc.into(),
                kind,
            });
        }

        // Java keywords
        for kw in ["public", "private", "protected", "class", "extends", "implements", "return", "override", "static", "final", "void", "import", "package"] {
            out.push(CompletionItem {
                label: kw.into(),
                insert_text: kw.into(),
                detail: "Java 25 Keyword".into(),
                documentation: format!("Java keyword `{kw}`"),
                kind: CompletionKind::Keyword,
            });
        }
    }
}

fn ends_with_trigger(tab: &EditorTab) -> bool {
    let line = tab.lines.get(tab.cursor_line).map(String::as_str).unwrap_or("");
    let before: String = line.chars().take(tab.cursor_col).collect();
    before.ends_with('.') || before.ends_with("::") || before.ends_with('@') || before.ends_with('#')
}

fn word_at_cursor(tab: &EditorTab) -> Option<String> {
    let line = tab.lines.get(tab.cursor_line)?;
    let chars: Vec<char> = line.chars().collect();
    if chars.is_empty() {
        return None;
    }
    let idx = tab.cursor_col.min(chars.len().saturating_sub(1));
    let mut start = idx;
    while start > 0 && (chars[start - 1].is_ascii_alphanumeric() || chars[start - 1] == '_') {
        start -= 1;
    }
    let mut end = idx;
    while end < chars.len() && (chars[end].is_ascii_alphanumeric() || chars[end] == '_') {
        end += 1;
    }
    let w: String = chars[start..end].iter().collect();
    if w.is_empty() { None } else { Some(w) }
}

fn dot_receiver_before_prefix(before: &str, prefix: &str) -> Option<String> {
    let base_len = before.len().checked_sub(prefix.len())?;
    let head = &before[..base_len];
    let head_no_dot = head.strip_suffix('.')?;
    let owner: String = head_no_dot
        .chars()
        .rev()
        .take_while(|c| c.is_ascii_alphanumeric() || *c == '_')
        .collect::<String>()
        .chars()
        .rev()
        .collect();
    if owner.is_empty() { None } else { Some(owner) }
}

fn qualified_member_at_cursor(tab: &EditorTab) -> Option<(String, String)> {
    let line = tab.lines.get(tab.cursor_line)?;
    let chars: Vec<char> = line.chars().collect();
    if chars.is_empty() {
        return None;
    }
    let idx = tab.cursor_col.min(chars.len().saturating_sub(1));
    let mut start = idx;
    while start > 0 && (chars[start - 1].is_ascii_alphanumeric() || chars[start - 1] == '_') {
        start -= 1;
    }
    let mut end = idx;
    while end < chars.len() && (chars[end].is_ascii_alphanumeric() || chars[end] == '_') {
        end += 1;
    }
    let member: String = chars[start..end].iter().collect();
    if member.is_empty() || start == 0 || chars[start - 1] != '.' {
        return None;
    }
    let mut o_start = start - 1;
    while o_start > 0 && (chars[o_start - 1].is_ascii_alphanumeric() || chars[o_start - 1] == '_') {
        o_start -= 1;
    }
    let owner: String = chars[o_start..start - 1].iter().collect();
    if owner.is_empty() { None } else { Some((owner, member)) }
}

pub struct BuiltinModuleSpec {
    pub class_name: &'static str,
    pub package: &'static str,
    pub capability_id: &'static str,
    pub summary: &'static str,
    pub methods: &'static [(&'static str, &'static str, &'static str, &'static str)],
}

pub fn find_builtin_module(class_name: &str) -> Option<&'static BuiltinModuleSpec> {
    BUILTIN_MODULES_CATALOG.iter().find(|m| m.class_name == class_name)
}

fn builtin_module_method_spec(owner: &str, method: &str) -> Option<(&'static str, &'static str, &'static str)> {
    let m = find_builtin_module(owner)?;
    m.methods
        .iter()
        .find(|(name, _, _, _)| *name == method)
        .map(|(_, sig, _, doc)| (m.package, *sig, *doc))
}

pub const BUILTIN_MODULES_CATALOG: &[BuiltinModuleSpec] = &[
    BuiltinModuleSpec {
        class_name: "Math",
        package: "aloft/native",
        capability_id: "math",
        summary: "Universal built-in Math library compiled natively to Java, JavaScript, and Rust",
        methods: &[
            ("PI", "Math.PI", "PI", "Ratio of a circle's circumference to its diameter (3.14159...)"),
            ("E", "Math.E", "E", "Euler's number (2.71828...)"),
            ("TAU", "Math.TAU", "TAU", "Full circle constant (2 * PI)"),
            ("abs", "Math.abs(x)", "abs(x)", "Absolute value"),
            ("floor", "Math.floor(x)", "floor(x)", "Largest integer <= x"),
            ("ceil", "Math.ceil(x)", "ceil(x)", "Smallest integer >= x"),
            ("round", "Math.round(x)", "round(x)", "Round to nearest integer"),
            ("trunc", "Math.trunc(x)", "trunc(x)", "Truncate fractional digits toward zero"),
            ("sign", "Math.sign(x)", "sign(x)", "Sign of x (-1, 0, or 1)"),
            ("min", "Math.min(a, b)", "min(a, b)", "Smaller of two numbers"),
            ("max", "Math.max(a, b)", "max(a, b)", "Larger of two numbers"),
            ("clamp", "Math.clamp(x, min, max)", "clamp(x, 0, 100)", "Clamp x inclusively between min and max"),
            ("pow", "Math.pow(base, exp)", "pow(2, 8)", "Raise base to exponent power"),
            ("sqrt", "Math.sqrt(x)", "sqrt(x)", "Square root"),
            ("cbrt", "Math.cbrt(x)", "cbrt(x)", "Cube root"),
            ("hypot", "Math.hypot(a, b)", "hypot(a, b)", "Euclidean hypotenuse sqrt(a^2 + b^2)"),
            ("sin", "Math.sin(x)", "sin(x)", "Sine (radians)"),
            ("cos", "Math.cos(x)", "cos(x)", "Cosine (radians)"),
            ("tan", "Math.tan(x)", "tan(x)", "Tangent (radians)"),
            ("atan2", "Math.atan2(y, x)", "atan2(y, x)", "Two-argument arctangent (radians)"),
            ("log", "Math.log(x)", "log(x)", "Natural logarithm (base e)"),
            ("log10", "Math.log10(x)", "log10(x)", "Base-10 logarithm"),
            ("log2", "Math.log2(x)", "log2(x)", "Base-2 logarithm"),
            ("exp", "Math.exp(x)", "exp(x)", "Exponential e^x"),
            ("random", "Math.random()", "random()", "Pseudo-random float in [0, 1)"),
            ("randomInt", "Math.randomInt(min, max)", "randomInt(1, 100)", "Pseudo-random integer in [min, max]"),
            ("lerp", "Math.lerp(a, b, t)", "lerp(0, 100, 0.5)", "Linear interpolation a + (b - a) * t"),
            ("toRadians", "Math.toRadians(deg)", "toRadians(180)", "Convert degrees to radians"),
            ("toDegrees", "Math.toDegrees(rad)", "toDegrees(Math.PI)", "Convert radians to degrees"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "WebSockets",
        package: "@extendedweb/websockets",
        capability_id: "websockets",
        summary: "Native RFC 6455 full-duplex WebSockets with topic pub/sub & auto-reconnect",
        methods: &[
            ("connect", "WebSockets.connect(url)", "connect(\"/ws\")", "Open a WebSocket connection with automatic reconnect"),
            ("send", "WebSockets.send(event, payload)", "send(\"chat\", {})", "Send a JSON event frame over the active socket"),
            ("subscribe", "WebSockets.subscribe(topic, handler)", "subscribe(\"room:1\", fn)", "Subscribe to a server push topic"),
            ("unsubscribe", "WebSockets.unsubscribe(topic)", "unsubscribe(\"room:1\")", "Unsubscribe from a topic"),
            ("broadcast", "WebSockets.broadcast(topic, payload)", "broadcast(\"room:1\", {})", "Broadcast an event to all subscribers"),
            ("close", "WebSockets.close()", "close()", "Close the WebSocket connection cleanly"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Camera",
        package: "@extendedweb/camera",
        capability_id: "camera",
        summary: "Cross-platform camera capture, live stream preview, and QR/barcode scanning",
        methods: &[
            ("capture", "Camera.capture(options)", "capture({ quality: 0.9 })", "Capture a still photo from the active camera"),
            ("listDevices", "Camera.listDevices()", "listDevices()", "List available front/back/USB camera devices"),
            ("startStream", "Camera.startStream(options)", "startStream({ facing: \"environment\" })", "Start live camera frame streaming"),
            ("stopStream", "Camera.stopStream()", "stopStream()", "Stop active camera stream"),
            ("scanQr", "Camera.scanQr()", "scanQr()", "Scan a QR or barcode from the camera feed"),
            ("isAvailable", "Camera.isAvailable()", "isAvailable()", "Check if camera hardware is available"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Bluetooth",
        package: "@extendedweb/bluetooth",
        capability_id: "bluetooth",
        summary: "Bluetooth Low Energy (BLE) device discovery, GATT connect, read, write & notify",
        methods: &[
            ("scan", "Bluetooth.scan(options)", "scan({ timeoutMs: 5000 })", "Scan nearby BLE peripherals"),
            ("connect", "Bluetooth.connect(deviceId)", "connect(\"\")", "Connect to a discovered BLE GATT server"),
            ("disconnect", "Bluetooth.disconnect(deviceId)", "disconnect(\"\")", "Disconnect from a BLE peripheral"),
            ("readCharacteristic", "Bluetooth.readCharacteristic(deviceId, service, charUuid)", "readCharacteristic(\"\", \"\", \"\")", "Read a GATT characteristic value"),
            ("writeCharacteristic", "Bluetooth.writeCharacteristic(deviceId, service, charUuid, data)", "writeCharacteristic(\"\", \"\", \"\", \"\")", "Write bytes to a GATT characteristic"),
            ("isAvailable", "Bluetooth.isAvailable()", "isAvailable()", "Check BLE adapter availability"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "AppLinks",
        package: "@extendedweb/applinks",
        capability_id: "applinks",
        summary: "Universal Links (iOS), Android App Links, custom URL schemes, and deep link routing",
        methods: &[
            ("openUrl", "AppLinks.openUrl(url)", "openUrl(\"https://\")", "Launch an external URL or deep link in the OS handler"),
            ("parseUrl", "AppLinks.parseUrl(url)", "parseUrl(\"aloft://app/home\")", "Parse scheme, host, path, and query parameters from a URL"),
            ("getInitialUrl", "AppLinks.getInitialUrl()", "getInitialUrl()", "Get the deep link URL that launched the app"),
            ("buildLink", "AppLinks.buildLink(domain, path)", "buildLink(\"extendedweb.io\", \"/app\")", "Build a canonical Universal/App Link URL"),
            ("onUrl", "AppLinks.onUrl(handler)", "onUrl(fn)", "Subscribe to incoming deep links while the app is open"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Geolocation",
        package: "@extendedweb/geolocation",
        capability_id: "geolocation",
        summary: "GPS & network geolocation, continuous watchPosition, and Haversine distance",
        methods: &[
            ("getCurrentPosition", "Geolocation.getCurrentPosition(options)", "getCurrentPosition({ highAccuracy: true })", "Fetch current latitude/longitude coordinates"),
            ("watchPosition", "Geolocation.watchPosition(options)", "watchPosition({})", "Start continuous location tracking"),
            ("clearWatch", "Geolocation.clearWatch(watchId)", "clearWatch(\"\")", "Stop an active location watch"),
            ("distanceMeters", "Geolocation.distanceMeters(lat1, lon1, lat2, lon2)", "distanceMeters(0, 0, 0, 0)", "Compute Haversine distance in meters between two coordinates"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Biometrics",
        package: "@extendedweb/biometrics",
        capability_id: "biometrics",
        summary: "TouchID / FaceID / Android BiometricPrompt / WebAuthn local authentication",
        methods: &[
            ("isAvailable", "Biometrics.isAvailable()", "isAvailable()", "Check if platform biometric authentication is enrolled"),
            ("authenticate", "Biometrics.authenticate(reason)", "authenticate(\"Verify your identity\")", "Prompt user for FaceID, TouchID, or fingerprint verification"),
            ("biometryType", "Biometrics.biometryType()", "biometryType()", "Return enrolled biometry modality (face, fingerprint, none)"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Notifications",
        package: "@extendedweb/notifications",
        capability_id: "notifications",
        summary: "Local & push OS notifications across Web, Desktop, Android, and iOS",
        methods: &[
            ("requestPermission", "Notifications.requestPermission()", "requestPermission()", "Request notification permission from the OS/browser"),
            ("show", "Notifications.show(title, body)", "show(\"Aloft\", \"Build succeeded\")", "Display an immediate OS notification"),
            ("list", "Notifications.list()", "list()", "List active delivered notifications"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Clipboard",
        package: "@extendedweb/notifications",
        capability_id: "clipboard",
        summary: "Cross-platform clipboard read and write",
        methods: &[
            ("writeText", "Clipboard.writeText(text)", "writeText(\"\")", "Copy text to the system clipboard"),
            ("readText", "Clipboard.readText()", "readText()", "Read text from the system clipboard"),
            ("clear", "Clipboard.clear()", "clear()", "Clear the system clipboard"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Share",
        package: "@extendedweb/notifications",
        capability_id: "share",
        summary: "Native OS share sheet integration",
        methods: &[
            ("share", "Share.share(options)", "share({ title: \"\", text: \"\", url: \"\" })", "Invoke the native platform share sheet"),
            ("canShare", "Share.canShare()", "canShare()", "Check if native sharing is supported on this platform"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "DevTools",
        package: "@extendedweb/devtools",
        capability_id: "devtools",
        summary: "Runtime capability mock injector & state inspector for local development",
        methods: &[
            ("mock", "DevTools.mock(capability, action, response)", "mock(\"geolocation\", \"getCurrentPosition\", {})", "Inject a deterministic mock response for a hardware capability"),
            ("clearMocks", "DevTools.clearMocks()", "clearMocks()", "Remove all active capability mocks"),
            ("inspect", "DevTools.inspect()", "inspect()", "Inspect current runtime capabilities and mock overrides"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Offline",
        package: "@extendedweb/offline",
        capability_id: "offline",
        summary: "Network connectivity detection and durable offline mutation replay queue",
        methods: &[
            ("isOnline", "Offline.isOnline()", "isOnline()", "Check current network reachability"),
            ("enqueue", "Offline.enqueue(action, payload)", "enqueue(\"sync\", {})", "Queue a mutation for automatic replay when back online"),
            ("flush", "Offline.flush()", "flush()", "Replay all queued offline mutations"),
            ("pendingCount", "Offline.pendingCount()", "pendingCount()", "Return count of pending queued offline operations"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Device",
        package: "@extendedweb/lifecycle",
        capability_id: "lifecycle",
        summary: "App foreground/background lifecycle events, device metadata, and haptic feedback",
        methods: &[
            ("info", "Device.info()", "info()", "Return OS, architecture, model, and app version metadata"),
            ("haptic", "Device.haptic(style)", "haptic(\"medium\")", "Trigger tactile haptic feedback (light, medium, heavy, success)"),
            ("state", "Device.state()", "state()", "Return current app lifecycle state (active, background)"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "FileSystem",
        package: "@extendedweb/filesystem",
        capability_id: "filesystem",
        summary: "Path-traversal-safe sandboxed app filesystem and native file picker",
        methods: &[
            ("readText", "FileSystem.readText(path)", "readText(\"notes.txt\")", "Read a UTF-8 text file from the app sandbox"),
            ("writeText", "FileSystem.writeText(path, content)", "writeText(\"notes.txt\", \"\")", "Write UTF-8 text to a file in the app sandbox"),
            ("exists", "FileSystem.exists(path)", "exists(\"notes.txt\")", "Check if a sandboxed file or directory exists"),
            ("delete", "FileSystem.delete(path)", "delete(\"notes.txt\")", "Delete a file in the app sandbox"),
            ("listDir", "FileSystem.listDir(path)", "listDir(\".\")", "List entries inside a sandboxed directory"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "SecureStorage",
        package: "@extendedweb/secure-storage",
        capability_id: "secure-storage",
        summary: "Zeroizing SecretText / Keychain / EncryptedSharedPreferences secret vault",
        methods: &[
            ("set", "SecureStorage.set(key, value)", "set(\"token\", \"\")", "Store a secret value securely (Keychain/Keystore/SecretText)"),
            ("get", "SecureStorage.get(key)", "get(\"token\")", "Retrieve a stored secret value"),
            ("remove", "SecureStorage.remove(key)", "remove(\"token\")", "Delete a stored secret"),
            ("has", "SecureStorage.has(key)", "has(\"token\")", "Check whether a key exists in secure storage"),
            ("clear", "SecureStorage.clear()", "clear()", "Wipe all entries from secure storage"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "OAuth",
        package: "@extendedweb/oauth",
        capability_id: "oauth",
        summary: "OAuth 2.0 + PKCE (S256) authorization flows for web and native mobile",
        methods: &[
            ("createPkce", "OAuth.createPkce()", "createPkce()", "Generate a cryptographically random PKCE verifier and S256 challenge"),
            ("buildAuthorizeUrl", "OAuth.buildAuthorizeUrl(options)", "buildAuthorizeUrl({})", "Build an OAuth 2.0 authorization URL with PKCE & state"),
            ("authorize", "OAuth.authorize(options)", "authorize({})", "Launch an OAuth 2.0 PKCE login session"),
            ("exchangeCode", "OAuth.exchangeCode(options)", "exchangeCode({})", "Exchange an authorization code + verifier for tokens"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "JFluxCrypto",
        package: "@extendedweb/encrypted-api",
        capability_id: "encrypted-api",
        summary: "Standard JFlux 1.2.1 Encrypted API (RSA-2048 & Post-Quantum ML-KEM-512/768/1024 + HKDF + AES-GCM)",
        methods: &[
            ("handshake", "JFluxCrypto.handshake(options)", "handshake({ suite: \"ML-KEM-768\" })", "Establish an encrypted JFlux API session key"),
            ("seal", "JFluxCrypto.seal(plaintext, aad)", "seal(\"\", \"\")", "Encrypt a payload with AES-256-GCM and AAD"),
            ("open", "JFluxCrypto.open(envelope, aad)", "open({}, \"\")", "Decrypt and authenticate a JFlux encrypted envelope"),
            ("request", "JFluxCrypto.request(path, payload)", "request(\"/api/secure\", {})", "Send an end-to-end encrypted JFlux API request"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Intl",
        package: "@extendedweb/intl",
        capability_id: "intl",
        summary: "Translations, interpolation, pluralization, RTL/LTR bidi isolation, and locale formatting",
        methods: &[
            ("t", "Intl.t(key, params)", "t(\"welcome\", { name: \"Aloft\" })", "Translate a catalog key with interpolation and pluralization"),
            ("setLocale", "Intl.setLocale(locale)", "setLocale(\"ar\")", "Switch active BCP-47 locale and RTL/LTR direction"),
            ("getLocale", "Intl.getLocale()", "getLocale()", "Get the currently active locale tag"),
            ("isRtl", "Intl.isRtl(locale)", "isRtl(\"ar\")", "Return true if the locale uses right-to-left script"),
            ("direction", "Intl.direction(locale)", "direction(\"ar\")", "Return \"rtl\" or \"ltr\" for a locale"),
            ("wrapBidi", "Intl.wrapBidi(text, dir)", "wrapBidi(\"\", \"rtl\")", "Wrap text with Unicode FSI/RLI/LRI..PDI bidirectional isolates"),
            ("formatNumber", "Intl.formatNumber(value, locale)", "formatNumber(1234.5, \"en-US\")", "Format a number according to locale conventions"),
            ("formatCurrency", "Intl.formatCurrency(value, currency, locale)", "formatCurrency(49.99, \"USD\", \"en-US\")", "Format a currency amount for a locale"),
            ("formatDate", "Intl.formatDate(epochMs, locale)", "formatDate(0, \"en-US\")", "Format a date/timestamp for a locale"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Encoding",
        package: "@extendedweb/encoding",
        capability_id: "encoding",
        summary: "Base64, Base64URL, Base58, Base32, Hex, URL, and HTML codecs",
        methods: &[
            ("base64Encode", "Encoding.base64Encode(value)", "base64Encode(\"\")", "Encode UTF-8 text or bytes to standard Base64"),
            ("base64Decode", "Encoding.base64Decode(value)", "base64Decode(\"\")", "Decode Base64 back to UTF-8 text"),
            ("base64UrlEncode", "Encoding.base64UrlEncode(value)", "base64UrlEncode(\"\")", "Encode to URL-safe unpadded Base64URL"),
            ("base64UrlDecode", "Encoding.base64UrlDecode(value)", "base64UrlDecode(\"\")", "Decode URL-safe Base64URL"),
            ("base58Encode", "Encoding.base58Encode(value)", "base58Encode(\"\")", "Encode using Bitcoin alphabet Base58"),
            ("base58Decode", "Encoding.base58Decode(value)", "base58Decode(\"\")", "Decode Base58 string"),
            ("base32Encode", "Encoding.base32Encode(value)", "base32Encode(\"\")", "Encode to RFC 4648 Base32"),
            ("base32Decode", "Encoding.base32Decode(value)", "base32Decode(\"\")", "Decode RFC 4648 Base32"),
            ("hexEncode", "Encoding.hexEncode(value)", "hexEncode(\"\")", "Encode UTF-8 text to lowercase hexadecimal"),
            ("hexDecode", "Encoding.hexDecode(value)", "hexDecode(\"\")", "Decode hexadecimal to UTF-8 text"),
            ("urlEncode", "Encoding.urlEncode(value)", "urlEncode(\"\")", "Percent-encode a URL component"),
            ("urlDecode", "Encoding.urlDecode(value)", "urlDecode(\"\")", "Decode a percent-encoded URL component"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Crypto",
        package: "@extendedweb/crypto",
        capability_id: "crypto",
        summary: "JFlux 1.2.1 cryptography: SHA-2/SHA-3, HMAC, AES-GCM, RSA, Post-Quantum ML-KEM, PBKDF2/Argon2",
        methods: &[
            ("sha256", "Crypto.sha256(input)", "sha256(\"\")", "Compute SHA-256 hex digest"),
            ("sha512", "Crypto.sha512(input)", "sha512(\"\")", "Compute SHA-512 hex digest"),
            ("sha3_256", "Crypto.sha3_256(input)", "sha3_256(\"\")", "Compute SHA3-256 hex digest via JFlux"),
            ("hmacSha256", "Crypto.hmacSha256(key, message)", "hmacSha256(\"\", \"\")", "Compute HMAC-SHA256 authentication tag"),
            ("aesGcmEncrypt", "Crypto.aesGcmEncrypt(plaintext, keyBase64)", "aesGcmEncrypt(\"\", \"\")", "Encrypt using AES-256-GCM AEAD"),
            ("aesGcmDecrypt", "Crypto.aesGcmDecrypt(ciphertext, keyBase64)", "aesGcmDecrypt(\"\", \"\")", "Decrypt and authenticate AES-256-GCM payload"),
            ("mlKemKeyPair", "Crypto.mlKemKeyPair(level)", "mlKemKeyPair(\"ML-KEM-768\")", "Generate a Post-Quantum ML-KEM keypair via JFlux"),
            ("randomBytes", "Crypto.randomBytes(length)", "randomBytes(32)", "Generate cryptographically secure random bytes"),
            ("constantTimeEquals", "Crypto.constantTimeEquals(a, b)", "constantTimeEquals(\"\", \"\")", "Constant-time string/digest comparison"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Uuid",
        package: "@extendedweb/uuid",
        capability_id: "uuid",
        summary: "RFC 9562 UUID v4, v5 (SHA-1 namespace), time-ordered v7, and NanoID generators",
        methods: &[
            ("v4", "Uuid.v4()", "v4()", "Generate a cryptographically random UUID v4"),
            ("v5", "Uuid.v5(namespaceUuid, name)", "v5(\"6ba7b810-9dad-11d1-80b4-00c04fd430c8\", \"aloft\")", "Generate a deterministic SHA-1 namespace UUID v5"),
            ("v7", "Uuid.v7()", "v7()", "Generate a monotonically sortable Unix-ms UUID v7"),
            ("isValid", "Uuid.isValid(value)", "isValid(\"\")", "Validate canonical UUID string syntax"),
            ("nanoid", "Uuid.nanoid(size)", "nanoid(21)", "Generate a compact URL-safe NanoID"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Pdf",
        package: "@extendedweb/pdf",
        capability_id: "pdf",
        summary: "Zero-dependency PDF 1.4 document generation, metadata, and inspection",
        methods: &[
            ("fromText", "Pdf.fromText(title, body)", "fromText(\"Report\", \"Hello Aloft\")", "Generate a valid PDF document from plain text"),
            ("create", "Pdf.create(options)", "create({ title: \"Doc\", pages: [] })", "Create a multi-page PDF document"),
            ("inspect", "Pdf.inspect(pdfBase64)", "inspect(\"\")", "Inspect PDF version, page count, and metadata"),
            ("extractText", "Pdf.extractText(pdfBase64)", "extractText(\"\")", "Extract readable text strings from a PDF"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Xml",
        package: "@extendedweb/xml",
        capability_id: "xml",
        summary: "XXE-hardened XML parser, serializer, and XPath query evaluator",
        methods: &[
            ("parse", "Xml.parse(xmlString)", "parse(\"<root/>\")", "Parse XML safely with DOCTYPE/XXE disabled"),
            ("stringify", "Xml.stringify(node)", "stringify({})", "Serialize a structured XML node tree back to XML"),
            ("xpath", "Xml.xpath(xmlString, expression)", "xpath(\"<root/>\", \"//item\")", "Evaluate an XPath expression against XML"),
            ("escape", "Xml.escape(text)", "escape(\"\")", "Escape XML special characters (&, <, >, \", ')"),
            ("isValid", "Xml.isValid(xmlString)", "isValid(\"\")", "Check whether an XML string is well-formed"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Bitwise",
        package: "@extendedweb/bitwise",
        capability_id: "bitwise",
        summary: "Functional 64-bit / 32-bit bitwise operators, bitmask flags, and bit-counting helpers",
        methods: &[
            ("and", "Bitwise.and(a, b)", "and(a, b)", "Bitwise AND (a & b)"),
            ("or", "Bitwise.or(a, b)", "or(a, b)", "Bitwise OR (a | b)"),
            ("xor", "Bitwise.xor(a, b)", "xor(a, b)", "Bitwise XOR (a ^ b)"),
            ("not", "Bitwise.not(value)", "not(value)", "Bitwise NOT (~value)"),
            ("shl", "Bitwise.shl(a, bits)", "shl(1, 4)", "Left shift (a << bits)"),
            ("shr", "Bitwise.shr(a, bits)", "shr(value, 1)", "Arithmetic right shift (a >> bits)"),
            ("ushr", "Bitwise.ushr(a, bits)", "ushr(value, 1)", "Unsigned logical right shift (a >>> bits)"),
            ("setBit", "Bitwise.setBit(value, bit)", "setBit(flags, 0)", "Set bit at zero-based index"),
            ("clearBit", "Bitwise.clearBit(value, bit)", "clearBit(flags, 0)", "Clear bit at zero-based index"),
            ("toggleBit", "Bitwise.toggleBit(value, bit)", "toggleBit(flags, 0)", "Toggle bit at zero-based index"),
            ("testBit", "Bitwise.testBit(value, bit)", "testBit(flags, 0)", "Test if bit at index is 1"),
            ("hasFlag", "Bitwise.hasFlag(mask, flag)", "hasFlag(perms, 4)", "Test if all bits of flag are set in mask"),
            ("popcount", "Bitwise.popcount(value)", "popcount(value)", "Count number of set 1-bits"),
            ("toBinary", "Bitwise.toBinary(value)", "toBinary(value)", "Format integer as binary string"),
            ("toHex", "Bitwise.toHex(value)", "toHex(value)", "Format integer as hexadecimal string"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Csv",
        package: "@extendedweb/csv",
        capability_id: "csv",
        summary: "RFC 4180 CSV parser & serializer backed by JFlux FastCSV",
        methods: &[
            ("parse", "Csv.parse(text)", "parse(\"a,b\\n1,2\")", "Parse CSV text into rows of columns"),
            ("parseObjects", "Csv.parseObjects(text)", "parseObjects(\"name,age\\nAda,36\")", "Parse CSV with header row into array of objects"),
            ("stringify", "Csv.stringify(rows)", "stringify([[\"a\", \"b\"]])", "Serialize 2D array into RFC 4180 CSV"),
            ("stringifyObjects", "Csv.stringifyObjects(records)", "stringifyObjects([])", "Serialize array of objects with headers into CSV"),
        ],
    },
    BuiltinModuleSpec {
        class_name: "Shell",
        package: "@extendedweb/shell",
        capability_id: "shell",
        summary: "Safe subprocess execution, PATH resolution, and environment access (no shell injection)",
        methods: &[
            ("exec", "Shell.exec(command, args)", "exec(\"git\", [\"status\"])", "Execute a binary directly with argument array"),
            ("run", "Shell.run(commandLine)", "run(\"echo hello\")", "Run a command string and capture stdout/stderr/exitCode"),
            ("which", "Shell.which(binary)", "which(\"rustc\")", "Locate an executable on the system PATH"),
            ("env", "Shell.env(name)", "env(\"HOME\")", "Read an environment variable"),
            ("cwd", "Shell.cwd()", "cwd()", "Return current working directory"),
        ],
    },
];

fn find_enclosing_component(tab: &EditorTab) -> Option<String> {
    let mut depth: i32 = 0;
    for lidx in (0..=tab.cursor_line).rev() {
        let line = &tab.lines[lidx];
        let slice = if lidx == tab.cursor_line {
            let b: String = line.chars().take(tab.cursor_col).collect();
            b
        } else {
            line.clone()
        };
        let chars: Vec<char> = slice.chars().collect();
        let mut i = chars.len();
        while i > 0 {
            i -= 1;
            match chars[i] {
                ')' => depth += 1,
                '(' => {
                    if depth == 0 {
                        let mut end = i;
                        while end > 0 && chars[end - 1].is_ascii_whitespace() {
                            end -= 1;
                        }
                        let mut start = end;
                        while start > 0 && (chars[start - 1].is_ascii_alphanumeric() || chars[start - 1] == '_') {
                            start -= 1;
                        }
                        let name: String = chars[start..end].iter().collect();
                        if name.chars().next().map(|c| c.is_ascii_uppercase()).unwrap_or(false) {
                            return Some(name);
                        }
                        return None;
                    }
                    depth -= 1;
                }
                _ => {}
            }
        }
    }
    None
}

fn collect_indexable_files(dir: &Path, out: &mut Vec<PathBuf>) {
    let Ok(rd) = fs::read_dir(dir) else { return; };
    for entry in rd.flatten() {
        let p = entry.path();
        let name = p.file_name().and_then(|s| s.to_str()).unwrap_or("");
        if name.starts_with('.') || name == "target" || name == "node_modules" {
            continue;
        }
        if p.is_dir() {
            collect_indexable_files(&p, out);
        } else if name.ends_with(".aloft") || name.ends_with(".java") {
            out.push(p);
        }
    }
}

fn aloft_component_spec(name: &str) -> Option<(&'static str, &'static str)> {
    ALOFT_COMPONENT_CATALOG
        .iter()
        .find(|(n, _, _)| *n == name)
        .map(|(_, sig, doc)| (*sig, *doc))
}

fn java_sdk_hover(name: &str) -> Option<(&'static str, &'static str)> {
    match name {
        "DefaultModule" => Some(("public class DefaultModule extends StyleModule", "Built-in Aloft OS UI v1.0.0 StyleModule (Radix Colors v3 + Win11 UX + macOS/iOS).")),
        "StyleModule" => Some(("public abstract class StyleModule", "Base class for Aloft CSS/Style modules mapping 84 built-in elements to classes.")),
        "ModuleElement" => Some(("public class ModuleElement", "Registers base classes, variant subclasses, and attributes per HTML slot.")),
        "AloftElement" => Some(("public abstract class AloftElement", "Base class for all built-in and custom Aloft UI components.")),
        _ => None,
    }
}

fn component_properties(name: &str) -> Vec<(&'static str, &'static str, &'static str)> {
    match name {
        "Button" => vec![
            ("text", "string", "Button display label"),
            ("variant", "string", "Radix variant: primary, secondary, soft primary, outline, ghost, surface"),
            ("size", "string", "Size scale: xs, sm, md, lg"),
            ("href", "string", "Optional navigation route or URL"),
            ("onClick", "string", "Click handler or callable action"),
            ("fullWidth", "bool", "Stretch button to 100% container width"),
            ("disabled", "bool", "Disable pointer interaction"),
        ],
        "NavBar" => vec![
            ("brand", "string", "Navbar brand text"),
            ("brandHref", "string", "Brand link destination"),
            ("sticky", "bool", "Stick to top of viewport with Acrylic blur"),
            ("badge", "child", "Optional Badge next to brand"),
            ("center", "child", "Centered navigation Row"),
            ("end", "child", "Trailing actions Row (ThemeToggle, Avatar)"),
        ],
        "NavigationView" => vec![
            ("title", "string", "Sidebar rail brand title"),
            ("items", "string", "Comma-separated navigation rail items"),
            ("active", "string", "Initially selected rail item"),
            ("children", "children", "Main content sections (use id: \"nav-<slug>\" for section switching)"),
        ],
        "DatePicker" => vec![
            ("label", "string", "Field label above trigger"),
            ("value", "string", "ISO date (YYYY-MM-DD)"),
            ("mode", "string", "date | time | datetime"),
            ("min", "string", "Minimum selectable ISO date"),
            ("max", "string", "Maximum selectable ISO date"),
        ],
        "TextBox" | "InputBox" | "Input" => vec![
            ("label", "string", "Field label"),
            ("placeholder", "string", "Hint placeholder text"),
            ("value", "string", "Initial input value"),
            ("type", "string", "text | email | password | search"),
            ("helpText", "string", "Helper caption under input"),
            ("required", "bool", "Mark field required"),
        ],
        "TextArea" => vec![
            ("label", "string", "Field label"),
            ("placeholder", "string", "Placeholder text"),
            ("value", "string", "Initial text"),
            ("rows", "number", "Visible line height"),
        ],
        "RichTextArea" => vec![
            ("label", "string", "Field label"),
            ("placeholder", "string", "Editor placeholder"),
            ("value", "string", "Initial formatted text"),
            ("helpText", "string", "Helper caption"),
        ],
        "Tabs" => vec![
            ("tabs", "string", "Comma-separated tab headers"),
            ("active", "string", "Initially active tab name"),
            ("children", "children", "One child element per tab panel"),
        ],
        "Card" => vec![
            ("badge", "string", "Optional eyebrow badge text"),
            ("badgeVariant", "string", "Badge variant (primary, secondary, success)"),
            ("title", "string", "Card heading"),
            ("text", "string", "Card description paragraph"),
            ("children", "children", "Card body controls"),
        ],
        "Grid" => vec![
            ("columns", "string", "Column count: \"1\", \"2\", \"3\", or \"4\""),
            ("gap", "string", "Gap scale: xs, sm, md, lg, xl"),
            ("children", "children", "Grid items"),
        ],
        "Row" | "Column" => vec![
            ("gap", "string", "Gap scale: xs, sm, md, lg, xl"),
            ("wrap", "bool", "Allow items to wrap onto new lines"),
            ("align", "string", "start | center | end"),
            ("justify", "string", "start | center | between | end"),
            ("id", "string", "DOM/navigation section identifier"),
            ("children", "children", "Child components"),
        ],
        _ => vec![
            ("id", "string", "Unique element identifier"),
            ("variant", "string", "Aloft OS UI style variant"),
            ("children", "children", "Child elements"),
        ],
    }
}

const ALOFT_COMPONENT_CATALOG: &[(&str, &str, &str)] = &[
    ("NavBar", "NavBar(brand, sticky, center, end)", "Sticky macOS/Win11 Acrylic navigation bar"),
    ("NavigationView", "NavigationView(title, items, active, children)", "Win11 Mica sidebar rail + content shell"),
    ("TitleBar", "TitleBar(title, subtitle)", "Desktop OS window titlebar"),
    ("CommandBar", "CommandBar(children)", "Win11 Acrylic command toolbar"),
    ("AutoSuggestBox", "AutoSuggestBox(placeholder, suggestions, shortcut)", "Live search box with Ctrl+K & floating suggestions"),
    ("SplitButton", "SplitButton(text, variant, items)", "Primary action fused with floating dropdown menu"),
    ("DropDownButton", "DropDownButton(text, items)", "Button opening a floating Radix Acrylic menu"),
    ("DatePicker", "DatePicker(label, value, mode)", "Radix UI popover calendar date picker"),
    ("ColorPicker", "ColorPicker(label, value, swatches)", "Radix swatch & native color picker"),
    ("TextBox", "TextBox(label, placeholder, value, helpText)", "Single-line Radix-styled text input"),
    ("InputBox", "InputBox(label, placeholder, value, helpText)", "Alias for TextBox single-line input"),
    ("TextArea", "TextArea(label, placeholder, value, rows)", "Multi-line text input"),
    ("RichTextArea", "RichTextArea(label, placeholder, value, helpText)", "Formatted rich-text editor with live toolbar"),
    ("SegmentedControl", "SegmentedControl(options, value)", "Apple-style pill segmented switcher"),
    ("Switch", "Switch(label, checked)", "iOS/Win11 spring toggle switch"),
    ("Checkbox", "Checkbox(label, checked)", "Radix-accented checkbox"),
    ("Slider", "Slider(label, min, max, value)", "Continuous range slider"),
    ("NumberBox", "NumberBox(label, value, min, max, step)", "Win11 numeric stepper input"),
    ("Rating", "Rating(value, max)", "Interactive star rating control"),
    ("Tabs", "Tabs(tabs, active, children)", "Switchable tabbed panel container"),
    ("TabBar", "TabBar(items, active)", "iOS-style bottom navigation bar"),
    ("BreadcrumbBar", "BreadcrumbBar(items)", "Win11/macOS breadcrumb trail"),
    ("TeachingTip", "TeachingTip(title, text, actionText, open)", "WinUI 3 contextual coaching callout"),
    ("Toast", "Toast(title, text, variant, actionText, open)", "Radix semantic toast notification"),
    ("Popover", "Popover(label, text, children)", "Floating Acrylic popover panel"),
    ("HoverCard", "HoverCard(triggerText, title, text)", "Radix hover preview card"),
    ("Menu", "Menu(label, items)", "Floating contextual action menu"),
    ("Table", "Table(headers, rows)", "Structured Radix Slate data table"),
    ("TreeView", "TreeView(items)", "Hierarchical collapsible tree"),
    ("Accordion", "Accordion(title, text, open)", "Win11 Expander / disclosure panel"),
    ("DataList", "DataList(items)", "Radix key-value metadata grid"),
    ("Gauge", "Gauge(value, label)", "Metric radial/value readout card"),
    ("Card", "Card(badge, title, text, children)", "Elevated Radix surface card"),
    ("Grid", "Grid(columns, gap, children)", "Responsive CSS/Taffy grid"),
    ("Row", "Row(gap, wrap, children)", "Horizontal flex row"),
    ("Column", "Column(gap, id, children)", "Vertical flex column"),
    ("Container", "Container(variant, children)", "Page or max-width container"),
    ("Button", "Button(text, variant, size, href, onClick)", "Radix solid/soft/surface/outline/ghost button"),
    ("ToggleButton", "ToggleButton(text, pressed, size)", "Stateful pressable toggle button"),
    ("Badge", "Badge(text, variant)", "Radix status/category pill"),
    ("Header", "Header(text, level)", "Display heading (h1–h4)"),
    ("Text", "Text(text, variant)", "Selectable body or muted text"),
    ("Form", "Form(title, description, inset, children)", "Inset-grouped settings form"),
    ("PipsPager", "PipsPager(count, active)", "Win11 dot page indicator"),
    ("ThemeToggle", "ThemeToggle(variant, cookie)", "Light/Dark OS theme switcher"),
    ("Avatar", "Avatar(name, src)", "Circular profile monogram/avatar"),
    ("Kbd", "Kbd(text)", "Keyboard shortcut keycap"),
    ("Separator", "Separator()", "Subtle hairline divider"),
    ("Spacer", "Spacer()", "Flexible layout spacer"),
];
