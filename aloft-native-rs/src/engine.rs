//! Interactive scene controller (`AloftScene`), headless PNG renderer, and cross-platform
//! `winit` + `softbuffer` native window runner (Windows, Linux, macOS, Android, iOS).

use crate::capabilities::AloftCapabilityRegistry;
use crate::dom::{AloftDomRegistry, AloftReactiveState};
use crate::layout::{compute_layout, TextMetricsHelper};
use crate::node::UiNode;
use crate::painter::AloftPainter;
use crate::rpc::AloftRpcClient;
use crate::security::sanitize_route;
use crate::style::AloftThemeTokens;
use cosmic_text::{FontSystem, SwashCache};
use std::collections::BTreeMap;
use std::path::Path;
use std::rc::Rc;
use tiny_skia::Pixmap;

pub type RouteBuilder = Box<dyn Fn(&AloftSceneContext) -> UiNode>;

#[derive(Clone)]
pub struct AloftSceneContext {
    pub theme: AloftThemeTokens,
    pub dom: AloftDomRegistry,
    pub state: AloftReactiveState,
    pub rpc: AloftRpcClient,
    pub capabilities: AloftCapabilityRegistry,
    pub navigate_target: Rc<std::cell::RefCell<Option<String>>>,
    pub slots: Rc<std::cell::RefCell<BTreeMap<String, String>>>,
    pub pending_mounts: Rc<std::cell::RefCell<Vec<(String, String)>>>,
    pub window_title: Rc<std::cell::RefCell<Option<String>>>,
    pub toasts: Rc<std::cell::RefCell<Vec<(String, String, String)>>>,
    next_uid: Rc<std::cell::RefCell<u64>>,
}

impl AloftSceneContext {
    pub fn new(theme: AloftThemeTokens, rpc: AloftRpcClient) -> Self {
        Self {
            theme,
            dom: AloftDomRegistry::new(),
            state: AloftReactiveState::new(),
            rpc,
            capabilities: AloftCapabilityRegistry::with_builtins(),
            navigate_target: Rc::new(std::cell::RefCell::new(None)),
            slots: Rc::new(std::cell::RefCell::new(BTreeMap::new())),
            pending_mounts: Rc::new(std::cell::RefCell::new(Vec::new())),
            window_title: Rc::new(std::cell::RefCell::new(None)),
            toasts: Rc::new(std::cell::RefCell::new(Vec::new())),
            next_uid: Rc::new(std::cell::RefCell::new(1)),
        }
    }

    pub fn mount(&self, target: &str, component: &str) {
        let tgt = if target.trim().is_empty() { "#aloft-app" } else { target.trim() };
        self.pending_mounts.borrow_mut().push((tgt.to_string(), component.trim().to_string()));
        self.dom.mark_dirty();
    }

    pub fn unmount(&self, target: &str) {
        let id = target.trim().trim_start_matches('#');
        self.dom.get(id).borrow_mut().text_content.clear();
        self.dom.get(id).borrow_mut().hidden = true;
        self.dom.mark_dirty();
    }

    pub fn set_slot(&self, slot_name: &str, content: &str) {
        let key = slot_name.trim().to_string();
        self.slots.borrow_mut().insert(key.clone(), content.to_string());
        self.dom.get(&format!("slot-{key}")).borrow_mut().text_content = content.to_string();
        self.state.set(&format!("slot:{key}"), serde_json::json!(content));
        self.dom.mark_dirty();
    }

    pub fn clear_slot(&self, slot_name: &str) {
        let key = slot_name.trim().to_string();
        self.slots.borrow_mut().remove(&key);
        self.dom.get(&format!("slot-{key}")).borrow_mut().text_content.clear();
        self.state.set(&format!("slot:{key}"), serde_json::Value::Null);
        self.dom.mark_dirty();
    }

    pub fn get_slot(&self, slot_name: &str) -> Option<String> {
        self.slots.borrow().get(slot_name.trim()).cloned()
    }

    pub fn show(&self, id: &str) {
        self.dom.get(id.trim_start_matches('#')).borrow_mut().hidden = false;
        self.dom.mark_dirty();
    }

    pub fn hide(&self, id: &str) {
        self.dom.get(id.trim_start_matches('#')).borrow_mut().hidden = true;
        self.dom.mark_dirty();
    }

    pub fn toggle(&self, id: &str) {
        let el = self.dom.get(id.trim_start_matches('#'));
        let cur = el.borrow().hidden;
        el.borrow_mut().hidden = !cur;
        self.dom.mark_dirty();
    }

    pub fn set_title(&self, title: &str) {
        *self.window_title.borrow_mut() = Some(title.to_string());
    }

    pub fn toast(&self, title: &str, message: &str, variant: &str) {
        self.toasts.borrow_mut().push((title.to_string(), message.to_string(), variant.to_string()));
        self.dom.mark_dirty();
    }

    pub fn handle_deep_link(&self, url: &str) -> Option<String> {
        if let Some(route) = self.capabilities.handle_incoming_deep_link(url) {
            self.navigate(&route);
            return Some(route);
        }
        None
    }

    pub fn next_uid(&self) -> u64 {
        let mut n = self.next_uid.borrow_mut();
        let id = *n;
        *n += 1;
        id
    }

    pub fn navigate(&self, raw_path: &str) {
        if let Some(clean) = sanitize_route(raw_path) {
            *self.navigate_target.borrow_mut() = Some(clean);
        }
    }
}

pub struct AloftScene {
    pub title: String,
    pub ctx: AloftSceneContext,
    routes: BTreeMap<String, RouteBuilder>,
    pub current_route: String,
    pub root: Option<UiNode>,
    pub scroll_y: f32,
    pub content_h: f32,
    pub viewport_w: f32,
    pub viewport_h: f32,
    pub focused_uid: Option<u64>,
    pub dragging_select_uid: Option<u64>,
    pub font_system: FontSystem,
    pub swash_cache: SwashCache,
}

impl AloftScene {
    pub fn new(title: impl Into<String>, theme: AloftThemeTokens, rpc: AloftRpcClient) -> Self {
        Self {
            title: title.into(),
            ctx: AloftSceneContext::new(theme, rpc),
            routes: BTreeMap::new(),
            current_route: "/".into(),
            root: None,
            scroll_y: 0.0,
            content_h: 800.0,
            viewport_w: 1280.0,
            viewport_h: 800.0,
            focused_uid: None,
            dragging_select_uid: None,
            font_system: FontSystem::new(),
            swash_cache: SwashCache::new(),
        }
    }

    pub fn register_route(&mut self, path: &str, builder: RouteBuilder) {
        self.routes.insert(path.to_string(), builder);
    }

    pub fn navigate(&mut self, path: &str) {
        let Some(clean) = sanitize_route(path) else { return; };
        if clean.starts_with('#') || clean.starts_with("http://") || clean.starts_with("https://") {
            return;
        }
        if let Some(builder) = self.routes.get(&clean) {
            self.current_route = clean;
            self.ctx.dom = AloftDomRegistry::new();
            self.ctx.state = AloftReactiveState::new();
            self.scroll_y = 0.0;
            self.focused_uid = None;
            self.dragging_select_uid = None;
            self.root = Some(builder(&self.ctx));
            self.relayout();
        }
    }

    pub fn check_pending_navigation(&mut self) -> bool {
        let pending = self.ctx.navigate_target.borrow_mut().take();
        if let Some(path) = pending {
            self.navigate(&path);
            return true;
        }
        false
    }

    pub fn relayout(&mut self) {
        if let Some(ref mut root) = self.root {
            root.refresh_styles(&self.ctx.theme, &self.ctx.state);
            self.content_h = compute_layout(
                root,
                self.viewport_w,
                self.viewport_h,
                &mut self.font_system,
                &self.ctx.state,
            );
            let max_scroll = (self.content_h - self.viewport_h).max(0.0);
            self.scroll_y = self.scroll_y.clamp(0.0, max_scroll);
        }
    }

    pub fn render_to_pixmap(&mut self, width: u32, height: u32, scale: f32) -> Pixmap {
        self.viewport_w = (width as f32) / scale;
        self.viewport_h = (height as f32) / scale;
        self.relayout();
        let mut pixmap = Pixmap::new(width.max(1), height.max(1)).expect("allocate pixmap");
        if let Some(ref root) = self.root {
            AloftPainter::render_scene(
                &mut pixmap,
                root,
                &self.ctx.theme,
                &self.ctx.state,
                self.scroll_y,
                self.content_h,
                self.viewport_h,
                scale,
                &mut self.font_system,
                &mut self.swash_cache,
            );
        }
        pixmap
    }

    pub fn render_to_png(&mut self, width: u32, height: u32, scale: f32, out_path: impl AsRef<Path>) -> Result<(), String> {
        let pixmap = self.render_to_pixmap(width, height, scale);
        if let Some(parent) = out_path.as_ref().parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        pixmap.save_png(out_path).map_err(|e| format!("PNG save error: {e}"))
    }

    pub fn on_scroll(&mut self, delta_y: f32) {
        let max_scroll = (self.content_h - self.viewport_h).max(0.0);
        self.scroll_y = (self.scroll_y - delta_y).clamp(0.0, max_scroll);
    }

    pub fn on_pointer_move(&mut self, x: f32, y: f32) -> &'static str {
        let scroll = self.scroll_y;
        let drag_uid = self.dragging_select_uid;
        let mut cursor = "default";
        if let Some(ref mut root) = self.root {
            update_hover(root, x, y, scroll, false, &mut cursor);
            if let Some(duid) = drag_uid {
                let state = self.ctx.state.clone();
                update_text_drag(root, duid, x, y, scroll, &mut self.font_system, &state);
            }
        }
        cursor
    }

    pub fn on_pointer_down(&mut self, x: f32, y: f32) {
        let scroll = self.scroll_y;
        let mut clicked_event: Option<crate::node::EventCallback> = None;
        let mut clicked_href: Option<String> = None;
        let mut toggle_theme = false;
        let mut next_focus: Option<u64> = None;
        let mut next_drag: Option<u64> = None;

        if let Some(ref mut root) = self.root {
            clear_focus_and_sel(root);
            let state = self.ctx.state.clone();
            dispatch_click(
                root, x, y, scroll, false,
                &mut self.font_system, &state,
                &mut clicked_event, &mut clicked_href, &mut toggle_theme, &mut next_focus, &mut next_drag,
            );
        }
        self.focused_uid = next_focus;
        self.dragging_select_uid = next_drag;

        if toggle_theme {
            self.ctx.theme.toggle_mode();
            self.relayout();
        }
        if let Some(cb) = clicked_event {
            cb();
            self.relayout();
        } else if let Some(href) = clicked_href {
            self.navigate(&href);
        }
        self.check_pending_navigation();
    }

    pub fn on_pointer_up(&mut self) {
        self.dragging_select_uid = None;
        if let Some(ref mut root) = self.root {
            clear_pressed(root);
        }
    }

    pub fn selected_text(&self) -> String {
        if let Some(ref root) = self.root {
            let mut out = String::new();
            collect_selected_text(root, &self.ctx.state, &mut out);
            return out;
        }
        String::new()
    }

    pub fn on_text_input(&mut self, text: &str) {
        let Some(fuid) = self.focused_uid else { return; };
        let mut on_input: Option<crate::node::EventCallback> = None;
        if let Some(ref mut root) = self.root {
            insert_into_focused(root, fuid, text, &mut on_input);
        }
        if let Some(cb) = on_input { cb(); }
        self.relayout();
    }

    pub fn on_backspace(&mut self) {
        let Some(fuid) = self.focused_uid else { return; };
        let mut on_input: Option<crate::node::EventCallback> = None;
        if let Some(ref mut root) = self.root {
            backspace_focused(root, fuid, &mut on_input);
        }
        if let Some(cb) = on_input { cb(); }
        self.relayout();
    }

    pub fn select_all_focused(&mut self) {
        let Some(fuid) = self.focused_uid else { return; };
        if let Some(ref mut root) = self.root {
            select_all_in(root, fuid);
        }
    }
}

fn update_hover(node: &mut UiNode, x: f32, y: f32, scroll: f32, sticky_ctx: bool, cursor: &mut &'static str) {
    if !node.style.visible { return; }
    let in_sticky = sticky_ctx || (node.element_type == "NavBar" && node.prop("sticky") == "true");
    let eff_y = if in_sticky { y } else { y + scroll };
    let hit = node.rect.contains(x, eff_y);
    node.interaction.hovered = hit;
    if hit {
        match node.element_type.as_str() {
            "Button" | "IconButton" | "Link" | "ThemeToggle" | "ThemeSelector" | "DropDown" | "Select" => *cursor = "pointer",
            "Input" | "InputBox" | "TextBox" | "TextField" | "TextArea" | "TextEditor" | "RichTextArea" | "RichEditBox" | "RichTextEditor" => *cursor = "text",
            "Header" | "Text" | "CodeLine" | "Alert" | "Badge" if node.el_ref.borrow().text_selectable => *cursor = "text",
            _ => {}
        }
    }
    for c in &mut node.children {
        update_hover(c, x, y, scroll, in_sticky, cursor);
    }
}

fn clear_focus_and_sel(node: &mut UiNode) {
    node.interaction.focused = false;
    node.interaction.sel_anchor = 0;
    node.interaction.sel_focus = 0;
    for c in &mut node.children {
        clear_focus_and_sel(c);
    }
}

fn clear_pressed(node: &mut UiNode) {
    node.interaction.pressed = false;
    for c in &mut node.children {
        clear_pressed(c);
    }
}

#[allow(clippy::too_many_arguments)]
fn dispatch_click(
    node: &mut UiNode,
    x: f32,
    y: f32,
    scroll: f32,
    sticky_ctx: bool,
    fs: &mut FontSystem,
    state: &AloftReactiveState,
    clicked_event: &mut Option<crate::node::EventCallback>,
    clicked_href: &mut Option<String>,
    toggle_theme: &mut bool,
    next_focus: &mut Option<u64>,
    next_drag: &mut Option<u64>,
) -> bool {
    if !node.style.visible { return false; }
    let in_sticky = sticky_ctx || (node.element_type == "NavBar" && node.prop("sticky") == "true");
    let eff_y = if in_sticky { y } else { y + scroll };
    if !node.rect.contains(x, eff_y) {
        return false;
    }

    // Children first (front-most hit test)
    for c in node.children.iter_mut().rev() {
        if dispatch_click(c, x, y, scroll, in_sticky, fs, state, clicked_event, clicked_href, toggle_theme, next_focus, next_drag) {
            return true;
        }
    }

    match node.element_type.as_str() {
        "ThemeToggle" | "ThemeSelector" => {
            *toggle_theme = true;
            return true;
        }
        "Button" | "IconButton" | "Link" => {
            node.interaction.pressed = true;
            if let Some(cb) = node.events.get("onClick") {
                *clicked_event = Some(cb.clone());
            } else {
                let href = node.prop("href");
                if !href.is_empty() {
                    *clicked_href = Some(href.to_string());
                }
            }
            return true;
        }
        "Input" | "InputBox" | "TextBox" | "TextField" | "TextArea" | "TextEditor" | "RichTextArea" | "RichEditBox" | "RichTextEditor" => {
            node.interaction.focused = true;
            let len = node.el_ref.borrow().value().chars().count();
            node.interaction.caret = len;
            node.interaction.sel_anchor = len;
            node.interaction.sel_focus = len;
            *next_focus = Some(node.uid);
            return true;
        }
        "Tabs" | "TabView" | "Pivot" => {
            if eff_y <= node.rect.y + 40.0 {
                let tabs: Vec<String> = node.prop("tabs").split(',').map(|s| s.trim().to_string()).filter(|s| !s.is_empty()).collect();
                let mut cx = node.rect.x;
                for lbl in tabs {
                    let (tw, _) = TextMetricsHelper::measure(fs, &lbl, 13.5, 1.25, false, true, false, None);
                    let tab_w = tw + 24.0;
                    if x >= cx && x <= cx + tab_w {
                        node.props.insert("active".to_string(), lbl);
                        return true;
                    }
                    cx += tab_w;
                }
            }
            return false;
        }
        "Header" | "Text" | "CodeLine" | "Alert" | "Badge" if node.el_ref.borrow().text_selectable => {
            let txt = node.display_text(state);
            let idx = hit_text_index(fs, &txt, x - node.rect.x, eff_y - node.rect.y, node.style.font_size, node.style.line_height, node.style.font_bold, node.style.font_semibold, node.style.font_mono, node.rect.w);
            node.interaction.sel_anchor = idx;
            node.interaction.sel_focus = idx;
            *next_drag = Some(node.uid);
            return true;
        }
        _ => false,
    }
}

fn update_text_drag(
    node: &mut UiNode,
    uid: u64,
    x: f32,
    y: f32,
    scroll: f32,
    fs: &mut FontSystem,
    state: &AloftReactiveState,
) {
    if node.uid == uid {
        let txt = node.display_text(state);
        let idx = hit_text_index(
            fs, &txt, x - node.rect.x, (y + scroll) - node.rect.y,
            node.style.font_size, node.style.line_height, node.style.font_bold, node.style.font_semibold, node.style.font_mono, node.rect.w,
        );
        node.interaction.sel_focus = idx;
        return;
    }
    for c in &mut node.children {
        update_text_drag(c, uid, x, y, scroll, fs, state);
    }
}

fn hit_text_index(
    fs: &mut FontSystem,
    text: &str,
    lx: f32,
    ly: f32,
    font_size: f32,
    line_height: f32,
    bold: bool,
    semibold: bool,
    mono: bool,
    max_w: f32,
) -> usize {
    let buf = TextMetricsHelper::make_buffer(fs, text, font_size, line_height, bold, semibold, mono, Some(max_w));
    if let Some(cursor) = buf.hit(lx.max(0.0), ly.max(0.0)) {
        return cursor.index.min(text.len());
    }
    if lx <= 0.0 { 0 } else { text.len() }
}

fn collect_selected_text(node: &UiNode, state: &AloftReactiveState, out: &mut String) {
    if let Some((a, b)) = node.interaction.selection_range() {
        let txt = if node.element_type == "Input" {
            node.el_ref.borrow().value().to_string()
        } else {
            node.display_text(state)
        };
        if a < b && b <= txt.len() && txt.is_char_boundary(a) && txt.is_char_boundary(b) {
            out.push_str(&txt[a..b]);
        }
    }
    for c in &node.children {
        collect_selected_text(c, state, out);
    }
}

fn insert_into_focused(node: &mut UiNode, fuid: u64, text: &str, on_input: &mut Option<crate::node::EventCallback>) {
    if node.uid == fuid && node.element_type == "Input" {
        let mut val = node.el_ref.borrow().value().to_string();
        val.push_str(text);
        let new_len = val.chars().count();
        node.el_ref.borrow_mut().set_value(val);
        node.interaction.caret = new_len;
        node.interaction.sel_anchor = new_len;
        node.interaction.sel_focus = new_len;
        if let Some(cb) = node.events.get("onInput") {
            *on_input = Some(cb.clone());
        }
        return;
    }
    for c in &mut node.children {
        insert_into_focused(c, fuid, text, on_input);
    }
}

fn backspace_focused(node: &mut UiNode, fuid: u64, on_input: &mut Option<crate::node::EventCallback>) {
    if node.uid == fuid && node.element_type == "Input" {
        let mut val = node.el_ref.borrow().value().to_string();
        val.pop();
        let new_len = val.chars().count();
        node.el_ref.borrow_mut().set_value(val);
        node.interaction.caret = new_len;
        node.interaction.sel_anchor = new_len;
        node.interaction.sel_focus = new_len;
        if let Some(cb) = node.events.get("onInput") {
            *on_input = Some(cb.clone());
        }
        return;
    }
    for c in &mut node.children {
        backspace_focused(c, fuid, on_input);
    }
}

fn select_all_in(node: &mut UiNode, fuid: u64) {
    if node.uid == fuid && node.element_type == "Input" {
        let len = node.el_ref.borrow().value().len();
        node.interaction.sel_anchor = 0;
        node.interaction.sel_focus = len;
        return;
    }
    for c in &mut node.children {
        select_all_in(c, fuid);
    }
}

/// Interactive cross-platform native window runner (Windows, Linux, macOS, Android, iOS).
#[cfg(any(feature = "desktop-window", feature = "mobile-android", feature = "mobile-ios"))]
pub fn run_native_window(scene: AloftScene, initial_w: u32, initial_h: u32) -> Result<(), String> {
    use std::num::NonZeroU32;
    use std::sync::Arc;
    use winit::application::ApplicationHandler;
    use winit::dpi::LogicalSize;
    use winit::event::{ElementState, MouseButton, MouseScrollDelta, WindowEvent};
    use winit::event_loop::{ActiveEventLoop, EventLoop};
    use winit::keyboard::{Key, ModifiersState, NamedKey};
    use winit::window::{CursorIcon, Window, WindowId};

    struct Handler {
        scene: AloftScene,
        initial_w: u32,
        initial_h: u32,
        window: Option<Arc<Window>>,
        surface: Option<softbuffer::Surface<Arc<Window>, Arc<Window>>>,
        cursor_pos: (f32, f32),
        modifiers: ModifiersState,
    }

    impl ApplicationHandler for Handler {
        fn resumed(&mut self, event_loop: &ActiveEventLoop) {
            if self.window.is_some() { return; }
            let attrs = Window::default_attributes()
                .with_title(self.scene.title.clone())
                .with_inner_size(LogicalSize::new(self.initial_w, self.initial_h));
            if let Ok(win) = event_loop.create_window(attrs) {
                let win = Arc::new(win);
                if let Ok(ctx) = softbuffer::Context::new(win.clone()) {
                    if let Ok(surf) = softbuffer::Surface::new(&ctx, win.clone()) {
                        self.surface = Some(surf);
                    }
                }
                win.request_redraw();
                self.window = Some(win);
            }
        }

        fn window_event(&mut self, event_loop: &ActiveEventLoop, _id: WindowId, event: WindowEvent) {
            match event {
                WindowEvent::CloseRequested => event_loop.exit(),
                WindowEvent::ModifiersChanged(m) => self.modifiers = m.state(),
                WindowEvent::CursorMoved { position, .. } => {
                    if let Some(ref w) = self.window {
                        let scale = w.scale_factor() as f32;
                        self.cursor_pos = (position.x as f32 / scale, position.y as f32 / scale);
                        let c = self.scene.on_pointer_move(self.cursor_pos.0, self.cursor_pos.1);
                        let icon = match c {
                            "pointer" => CursorIcon::Pointer,
                            "text" => CursorIcon::Text,
                            _ => CursorIcon::Default,
                        };
                        w.set_cursor(icon);
                        w.request_redraw();
                    }
                }
                WindowEvent::MouseInput { state: ElementState::Pressed, button: MouseButton::Left, .. } => {
                    self.scene.on_pointer_down(self.cursor_pos.0, self.cursor_pos.1);
                    if let Some(ref w) = self.window { w.request_redraw(); }
                }
                WindowEvent::MouseInput { state: ElementState::Released, button: MouseButton::Left, .. } => {
                    self.scene.on_pointer_up();
                    if let Some(ref w) = self.window { w.request_redraw(); }
                }
                WindowEvent::MouseWheel { delta, .. } => {
                    let dy = match delta {
                        MouseScrollDelta::LineDelta(_, y) => y * 48.0,
                        MouseScrollDelta::PixelDelta(p) => p.y as f32,
                    };
                    self.scene.on_scroll(dy);
                    if let Some(ref w) = self.window { w.request_redraw(); }
                }
                WindowEvent::KeyboardInput { event, .. } if event.state == ElementState::Pressed => {
                    let ctrl = self.modifiers.control_key() || self.modifiers.super_key();
                    if ctrl {
                        if let Key::Character(ref ch) = event.logical_key {
                            if ch.eq_ignore_ascii_case("c") {
                                let sel = self.scene.selected_text();
                                #[cfg(feature = "desktop-window")]
                                if !sel.is_empty() {
                                    if let Ok(mut cb) = arboard::Clipboard::new() { let _ = cb.set_text(sel); }
                                }
                            } else if ch.eq_ignore_ascii_case("v") {
                                #[cfg(feature = "desktop-window")]
                                if let Ok(mut cb) = arboard::Clipboard::new() {
                                    if let Ok(txt) = cb.get_text() { self.scene.on_text_input(&txt); }
                                }
                            } else if ch.eq_ignore_ascii_case("a") {
                                self.scene.select_all_focused();
                            }
                        }
                    } else if event.logical_key == Key::Named(NamedKey::Backspace) {
                        self.scene.on_backspace();
                    } else if let Some(txt) = event.text {
                        if !txt.chars().any(|c| c.is_control()) {
                            self.scene.on_text_input(&txt);
                        }
                    }
                    if let Some(ref w) = self.window { w.request_redraw(); }
                }
                WindowEvent::RedrawRequested => {
                    if let (Some(win), Some(surf)) = (self.window.as_ref(), self.surface.as_mut()) {
                        let size = win.inner_size();
                        if size.width == 0 || size.height == 0 { return; }
                        let scale = win.scale_factor() as f32;
                        let pixmap = self.scene.render_to_pixmap(size.width, size.height, scale);
                        if let (Some(nw), Some(nh)) = (NonZeroU32::new(size.width), NonZeroU32::new(size.height)) {
                            let _ = surf.resize(nw, nh);
                            if let Ok(mut buf) = surf.buffer_mut() {
                                for (dst, src) in buf.iter_mut().zip(pixmap.pixels().iter()) {
                                    *dst = ((src.red() as u32) << 16)
                                        | ((src.green() as u32) << 8)
                                        | (src.blue() as u32);
                                }
                                let _ = buf.present();
                            }
                        }
                    }
                }
                _ => {}
            }
        }
    }

    let event_loop = EventLoop::new().map_err(|e| format!("EventLoop error: {e}"))?;
    let mut handler = Handler {
        scene,
        initial_w,
        initial_h,
        window: None,
        surface: None,
        cursor_pos: (0.0, 0.0),
        modifiers: ModifiersState::empty(),
    };
    event_loop.run_app(&mut handler).map_err(|e| format!("Window loop error: {e}"))
}
