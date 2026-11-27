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
    pub popup: CompletionPopup,
    pub hover: Option<HoverInfo>,
    pub lsp_bridge: ExternalLspBridge,
}

impl LanguageEngine {
    pub fn new(project_root: &Path) -> Self {
        let mut engine = Self {
            symbols: BTreeMap::new(),
            element_ids: Vec::new(),
            popup: CompletionPopup::new(),
            hover: None,
            lsp_bridge: ExternalLspBridge::probe_and_connect(project_root),
        };
        engine.reindex_workspace(project_root);
        engine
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
        let word = word_at_cursor(tab)?;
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

        // 6. Workspace-defined components, models, themes, pages
        for sym in self.symbols.values() {
            out.push(CompletionItem {
                label: sym.name.clone(),
                insert_text: sym.name.clone(),
                detail: format!("Workspace {}", sym.kind),
                documentation: sym.detail.clone(),
                kind: CompletionKind::Symbol,
            });
        }

        // 7. Structural Aloft keywords
        for (kw, doc) in [
            ("component", "Declare a reusable Aloft UI component"),
            ("mount:", "Root UI element tree for a component"),
            ("model", "Declare a persistent SQLite/ORM model"),
            ("theme", "Declare a Radix/OS UI theme configuration"),
            ("query", "Declare a typed database query"),
            ("update", "Declare a frontend/backend reactive state update handler"),
            ("slot", "Declare a named component slot"),
        ] {
            out.push(CompletionItem {
                label: kw.into(),
                insert_text: kw.into(),
                detail: "Aloft Keyword".into(),
                documentation: doc.into(),
                kind: CompletionKind::Keyword,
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
