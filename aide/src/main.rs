#![forbid(unsafe_code)]
#![allow(dead_code)]
//! A.IDE (`aide`) — Cross-platform Rust IDE (Windows, macOS, Linux) with JetBrains Fleet + VS Code UI,
//! embedded Aloft & Java 25 LSP/autocomplete, full interactive PTY terminal with `aloft` CLI on PATH,
//! Problems (Warnings/Errors), Run Output, AI Assistant pane, Project Navigator, and right-side Live Simulator.

mod assistant;
mod devices;
mod diagnostics;
mod editor;
mod lsp;
mod preview;
mod project;
mod syntax;
mod terminal;
mod theme;
mod ui;

use preview::SimulatorMode;
use std::num::NonZeroU32;
use std::path::PathBuf;
use std::rc::Rc;
use std::time::{Duration, Instant};
use theme::IdeTheme;
use ui::{BottomTab, IdeApp};
use winit::application::ApplicationHandler;
use winit::dpi::LogicalSize;
use winit::event::{ElementState, MouseButton, MouseScrollDelta, WindowEvent};
use winit::event_loop::{ActiveEventLoop, ControlFlow, EventLoop};
use winit::keyboard::{Key, ModifiersState, NamedKey};
use winit::window::{Window, WindowId};

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let mut project_dir = default_project_dir();
    let mut initial_file: Option<PathBuf> = None;
    let mut screenshot_out: Option<PathBuf> = None;
    let mut start_light = false;
    let mut start_sim = SimulatorMode::WebDesktop;
    let mut start_bottom = BottomTab::Terminal;
    let mut start_tab_idx: Option<usize> = None;
    let mut start_devtools = false;
    let mut demo_autocomplete = false;
    let mut demo_term_cmd: Option<String> = None;
    let mut width: u32 = 1600;
    let mut height: u32 = 1000;

    let mut i = 1;
    while i < args.len() {
        match args[i].as_str() {
            "--project" if i + 1 < args.len() => {
                project_dir = PathBuf::from(&args[i + 1]);
                i += 2;
            }
            "--file" if i + 1 < args.len() => {
                initial_file = Some(PathBuf::from(&args[i + 1]));
                i += 2;
            }
            "--screenshot" if i + 1 < args.len() => {
                screenshot_out = Some(PathBuf::from(&args[i + 1]));
                i += 2;
            }
            "--theme" if i + 1 < args.len() => {
                start_light = args[i + 1].eq_ignore_ascii_case("light");
                i += 2;
            }
            "--sim" if i + 1 < args.len() => {
                start_sim = match args[i + 1].to_ascii_lowercase().as_str() {
                    "ios" | "mobile" => SimulatorMode::MobileIos,
                    "android" => SimulatorMode::MobileAndroid,
                    "devices" => SimulatorMode::DevicesPanel,
                    _ => SimulatorMode::WebDesktop,
                };
                i += 2;
            }
            "--bottom" if i + 1 < args.len() => {
                start_bottom = match args[i + 1].to_ascii_lowercase().as_str() {
                    "problems" | "errors" => BottomTab::Problems,
                    "run" | "output" => BottomTab::RunOutput,
                    "ai" | "assistant" => BottomTab::AiAssistant,
                    _ => BottomTab::Terminal,
                };
                i += 2;
            }
            "--tab" if i + 1 < args.len() => {
                start_tab_idx = args[i + 1].parse().ok();
                i += 2;
            }
            "--complete" => {
                demo_autocomplete = true;
                i += 1;
            }
            "--devtools" => {
                start_devtools = true;
                i += 1;
            }
            "--term-cmd" if i + 1 < args.len() => {
                demo_term_cmd = Some(args[i + 1].clone());
                i += 2;
            }
            "--width" if i + 1 < args.len() => {
                width = args[i + 1].parse().unwrap_or(1600);
                i += 2;
            }
            "--height" if i + 1 < args.len() => {
                height = args[i + 1].parse().unwrap_or(1000);
                i += 2;
            }
            "--help" | "-h" => {
                println!("A.IDE v1.0.0 — Cross-platform Rust IDE for Aloft & Java");
                println!("Usage: aide [--project <dir>] [--file <path>] [--theme dark|light] [--sim web|ios|android|devices] [--bottom terminal|problems|run|ai] [--complete] [--term-cmd <cmd>] [--screenshot <png>]");
                return;
            }
            _ => i += 1,
        }
    }

    let mut app = IdeApp::open(project_dir, initial_file);
    if start_light {
        app.theme = IdeTheme::fleet_light();
    }
    app.simulator.mode = start_sim;
    app.bottom_tab = start_bottom;
    app.show_devtools = start_devtools;
    if let Some(ti) = start_tab_idx {
        if ti < app.editor.tabs.len() {
            app.editor.active = ti;
        }
    }

    if let Some(cmd) = demo_term_cmd {
        std::thread::sleep(Duration::from_millis(250));
        app.terminal.active_tab_mut().run_command_line(&cmd);
        std::thread::sleep(Duration::from_millis(750));
    }

    if demo_autocomplete {
        if let Some(tab) = app.editor.active_tab_mut() {
            tab.cursor_line = 10.min(tab.lines.len().saturating_sub(1));
            tab.cursor_col = tab.lines[tab.cursor_line].chars().count();
        }
        app.trigger_autocomplete(true);
    }

    if let Some(out) = screenshot_out {
        if app.bottom_tab == BottomTab::Terminal {
            std::thread::sleep(Duration::from_millis(220));
        }
        match app.render_to_png(width, height, &out) {
            Ok(()) => println!("Rendered A.IDE screenshot -> {}", out.display()),
            Err(e) => {
                eprintln!("{e}");
                std::process::exit(1);
            }
        }
        return;
    }

    run_desktop_window(app, width, height);
}

fn default_project_dir() -> PathBuf {
    let cwd = std::env::current_dir().unwrap_or_else(|_| PathBuf::from("."));
    let candidate = cwd.join("aloft-server/fake-project");
    if candidate.is_dir() {
        return candidate;
    }
    let parent_candidate = cwd.join("../aloft-server/fake-project");
    if parent_candidate.is_dir() {
        return parent_candidate;
    }
    cwd
}

struct AideWindowHandler {
    app: IdeApp,
    init_w: u32,
    init_h: u32,
    window: Option<Rc<Window>>,
    surface: Option<softbuffer::Surface<Rc<Window>, Rc<Window>>>,
    cursor_x: f32,
    cursor_y: f32,
    modifiers: ModifiersState,
}

impl ApplicationHandler for AideWindowHandler {
    fn resumed(&mut self, event_loop: &ActiveEventLoop) {
        if self.window.is_some() {
            return;
        }
        let attrs = Window::default_attributes()
            .with_title(format!("A.IDE — {}", self.app.navigator.project_name))
            .with_inner_size(LogicalSize::new(self.init_w, self.init_h));
        let win = Rc::new(event_loop.create_window(attrs).expect("create A.IDE window"));
        let ctx = softbuffer::Context::new(win.clone()).expect("softbuffer context");
        let surface = softbuffer::Surface::new(&ctx, win.clone()).expect("softbuffer surface");
        self.window = Some(win);
        self.surface = Some(surface);
        self.redraw();
    }

    fn about_to_wait(&mut self, event_loop: &ActiveEventLoop) {
        if self.app.terminal.poll_dirty() {
            self.redraw();
        }
        event_loop.set_control_flow(ControlFlow::WaitUntil(Instant::now() + Duration::from_millis(33)));
    }

    fn window_event(&mut self, event_loop: &ActiveEventLoop, _id: WindowId, event: WindowEvent) {
        match event {
            WindowEvent::CloseRequested => event_loop.exit(),
            WindowEvent::ModifiersChanged(m) => self.modifiers = m.state(),
            WindowEvent::CursorMoved { position, .. } => {
                self.cursor_x = position.x as f32;
                self.cursor_y = position.y as f32;
            }
            WindowEvent::MouseInput { state: ElementState::Pressed, button: MouseButton::Left, .. } => {
                self.app.on_pointer_down(self.cursor_x, self.cursor_y);
                self.redraw();
            }
            WindowEvent::MouseWheel { delta, .. } => {
                let dy = match delta {
                    MouseScrollDelta::LineDelta(_, y) => y * 36.0,
                    MouseScrollDelta::PixelDelta(p) => p.y as f32,
                };
                self.app.on_scroll(self.cursor_x, self.cursor_y, dy);
                self.redraw();
            }
            WindowEvent::KeyboardInput { event, .. } if event.state == ElementState::Pressed => {
                let ctrl = self.modifiers.control_key() || self.modifiers.super_key();
                if ctrl {
                    if let Key::Named(NamedKey::Space) = event.logical_key {
                        self.app.trigger_autocomplete(true);
                        self.redraw();
                        return;
                    }
                    if let Key::Character(ref ch) = event.logical_key {
                        let lower = ch.to_ascii_lowercase();
                        if self.app.on_ctrl_key(&lower) {
                            self.redraw();
                            return;
                        }
                        match lower.as_str() {
                            "s" => {
                                self.app.save_active_file();
                                self.redraw();
                                return;
                            }
                            "z" => {
                                if let Some(t) = self.app.editor.active_tab_mut() {
                                    t.undo();
                                }
                                self.app.recompute_diagnostics();
                                self.redraw();
                                return;
                            }
                            "r" => {
                                self.app.reload_simulator();
                                self.redraw();
                                return;
                            }
                            "v" => {
                                if let Ok(mut cb) = arboard::Clipboard::new() {
                                    if let Ok(txt) = cb.get_text() {
                                        self.app.on_text_input(&txt);
                                        self.redraw();
                                    }
                                }
                                return;
                            }
                            _ => {}
                        }
                    }
                }

                match &event.logical_key {
                    Key::Named(NamedKey::Enter) => self.app.on_enter(),
                    Key::Named(NamedKey::Backspace) => self.app.on_backspace(),
                    Key::Named(NamedKey::Tab) => self.app.on_tab_key(),
                    Key::Named(NamedKey::Escape) => self.app.on_escape(),
                    Key::Named(NamedKey::F1) => self.app.toggle_hover_info(),
                    Key::Named(NamedKey::F12) => self.app.goto_definition(),
                    Key::Named(NamedKey::Space) => self.app.on_text_input(" "),
                    Key::Named(NamedKey::ArrowUp) => self.app.on_arrow("up"),
                    Key::Named(NamedKey::ArrowDown) => self.app.on_arrow("down"),
                    Key::Named(NamedKey::ArrowLeft) => self.app.on_arrow("left"),
                    Key::Named(NamedKey::ArrowRight) => self.app.on_arrow("right"),
                    Key::Character(s) if !ctrl => self.app.on_text_input(s.as_str()),
                    _ => return,
                }
                self.redraw();
            }
            WindowEvent::Resized(_) | WindowEvent::RedrawRequested => self.redraw(),
            _ => {}
        }
    }
}

impl AideWindowHandler {
    fn redraw(&mut self) {
        let (Some(win), Some(surface)) = (self.window.as_ref(), self.surface.as_mut()) else {
            return;
        };
        let sz = win.inner_size();
        let w = sz.width.max(1);
        let h = sz.height.max(1);
        let _ = surface.resize(NonZeroU32::new(w).unwrap(), NonZeroU32::new(h).unwrap());
        let pm = self.app.render_to_pixmap(w, h);
        if let Ok(mut buffer) = surface.buffer_mut() {
            for (dst, px) in buffer.iter_mut().zip(pm.pixels().iter()) {
                *dst = ((px.red() as u32) << 16) | ((px.green() as u32) << 8) | (px.blue() as u32);
            }
            let _ = buffer.present();
        }
    }
}

fn run_desktop_window(app: IdeApp, width: u32, height: u32) {
    let event_loop = EventLoop::new().expect("create winit event loop");
    let mut handler = AideWindowHandler {
        app,
        init_w: width,
        init_h: height,
        window: None,
        surface: None,
        cursor_x: 0.0,
        cursor_y: 0.0,
        modifiers: ModifiersState::empty(),
    };
    let _ = event_loop.run_app(&mut handler);
}

#[cfg(test)]
mod tests {
    use super::*;
    use diagnostics::{analyze_document, Severity};
    use editor::EditorTab;
    use lsp::{CompletionKind, LanguageEngine};
    use syntax::{tokenize_line, Language, TokenKind};
    use terminal::TerminalManager;

    #[test]
    fn highlights_aloft_and_java_syntax() {
        let mut bc = false;
        let aloft_tokens = tokenize_line("::page GalleryPage { mount: NavBar(brand: \"Aloft\") }", Language::Aloft, &mut bc);
        assert!(aloft_tokens.iter().any(|t| t.kind == TokenKind::AloftDirective));
        assert!(aloft_tokens.iter().any(|t| t.kind == TokenKind::Component));
        assert!(aloft_tokens.iter().any(|t| t.kind == TokenKind::Property));
        assert!(aloft_tokens.iter().any(|t| t.kind == TokenKind::String));

        let mut jbc = false;
        let java_tokens = tokenize_line("@Override public class MyStyle extends DefaultModule {", Language::Java, &mut jbc);
        assert!(java_tokens.iter().any(|t| t.kind == TokenKind::Annotation));
        assert!(java_tokens.iter().any(|t| t.kind == TokenKind::Keyword));
        assert!(java_tokens.iter().any(|t| t.kind == TokenKind::Component));
    }

    #[test]
    fn detects_aloft_and_java_warnings_and_errors() {
        let aloft_diags = analyze_document(
            &PathBuf::from("Broken.aloft"),
            "src/Broken.aloft",
            "component Broken {\n  Text(text: \"unterminated)\n",
        );
        assert!(aloft_diags.iter().any(|d| d.severity == Severity::Error));
        assert!(aloft_diags.iter().any(|d| d.code == "ALOFT002"));

        let java_diags = analyze_document(
            &PathBuf::from("Plugin.java"),
            "plugins/Plugin.java",
            "public class Plugin { String x = String.valueOf(var(\"k\")); }",
        );
        assert!(java_diags.iter().any(|d| d.code == "JAVA001" && d.severity == Severity::Error));
        assert!(java_diags.iter().any(|d| d.code == "JAVA002" && d.severity == Severity::Warning));
    }

    #[test]
    fn lsp_autocomplete_hover_and_goto_def_work_for_aloft_and_java() {
        let proj = PathBuf::from("../aloft-server/fake-project");
        let engine = LanguageEngine::new(&proj);
        assert!(engine.symbols.contains_key("GalleryComponent"));

        // Aloft component property completion inside DatePicker(...)
        let mut aloft_tab = EditorTab::from_memory(
            "Test.aloft",
            "src/Test.aloft",
            proj.join("src/Test.aloft"),
            "component Test {\n    mount: DatePicker(\n        va",
        );
        aloft_tab.cursor_line = 2;
        aloft_tab.cursor_col = 10;
        let (_, prefix, items) = engine.complete_at(&aloft_tab);
        assert_eq!(prefix, "va");
        assert!(items.iter().any(|i| i.label == "value:" && i.kind == CompletionKind::Property));

        // Java StyleModule completion after `e.`
        let mut java_tab = EditorTab::from_memory(
            "MyStyle.java",
            "plugins/MyStyle.java",
            proj.join("plugins/MyStyle.java"),
            "class MyStyle extends DefaultModule {\n    void x(ModuleElement e) { e.add",
        );
        java_tab.cursor_line = 1;
        java_tab.cursor_col = 33;
        let (_, _, j_items) = engine.complete_at(&java_tab);
        assert!(j_items.iter().any(|i| i.label == "addClasses" && i.kind == CompletionKind::Method));
    }

    #[test]
    fn real_pty_shell_runs_aloft_cli_and_ai_assistant_responds() {
        let cwd = std::fs::canonicalize("../aloft-server/fake-project").unwrap();
        let mut tm = TerminalManager::new(cwd);
        assert_eq!(tm.tabs.len(), 2);
        assert!(tm.aloft_bin_dir.is_some(), "bin/aloft directory should be discovered automatically");
        tm.add_tab();
        assert_eq!(tm.tabs.len(), 3);

        // Execute `aloft version` inside the REAL interactive PTY!
        std::thread::sleep(Duration::from_millis(250));
        tm.active_tab_mut().run_command_line("aloft version");
        let mut found = false;
        for _ in 0..30 {
            std::thread::sleep(Duration::from_millis(100));
            if let Ok(scr) = tm.active_tab().screen.lock() {
                if scr.visible_lines().iter().any(|(s, _)| s.contains("Aloft CLI 1.0.0")) {
                    found = true;
                    break;
                }
            }
        }
        assert!(found, "PTY shell should execute `aloft version` from auto-injected bin/aloft PATH");

        let mut ai = assistant::AiAssistantPane::new();
        ai.submit_prompt("generate java style module", None, &[]);
        assert!(ai.messages.last().unwrap().text.contains("DefaultModule"));
    }

    #[test]
    fn headless_aide_renders_autocomplete_popup_and_pty_terminal() {
        let proj = PathBuf::from("../aloft-server/fake-project");
        let mut app = IdeApp::open(proj, None);
        if let Some(t) = app.editor.active_tab_mut() {
            t.cursor_line = 10;
            t.cursor_col = t.lines[10].chars().count();
        }
        app.trigger_autocomplete(true);
        assert!(app.lsp.popup.visible);
        let pm = app.render_to_pixmap(1280, 800);
        assert_eq!(pm.width(), 1280);
        assert_eq!(pm.height(), 800);
    }

    #[test]
    fn quick_open_fuzzy_finder_and_dynamic_routes_work() {
        let proj = PathBuf::from("../aloft-server/fake-project");
        let mut app = IdeApp::open(proj, None);
        assert!(app.simulator.available_routes.contains(&"/gallery".to_string()));
        assert!(app.simulator.available_routes.contains(&"/login".to_string()));

        assert!(app.on_ctrl_key("p"));
        assert!(app.quick_open_visible);
        app.on_text_input("usermod");
        assert!(
            app.quick_open_matches.iter().any(|(rel, _)| rel.contains("UserModel.aloft")),
            "Quick-Open should fuzzy-match UserModel.aloft"
        );
        let pm = app.render_to_pixmap(1280, 800);
        assert_eq!(pm.width(), 1280);
        app.on_enter();
        assert!(!app.quick_open_visible);
        assert_eq!(app.editor.active_tab().unwrap().title, "UserModel.aloft");
    }

    #[test]
    fn lsp_completes_and_hovers_builtin_extendedweb_modules() {
        let proj = PathBuf::from("../aloft-server/fake-project");
        let mut engine = LanguageEngine::new(&proj);

        // Top-level @extendedweb/* module class completion
        let mut mod_tab = EditorTab::from_memory(
            "Mods.aloft",
            "src/Mods.aloft",
            proj.join("src/Mods.aloft"),
            "component Mods {\n    update run() {\n        Bitw",
        );
        mod_tab.cursor_line = 2;
        mod_tab.cursor_col = 12;
        let (_, _, top_items) = engine.complete_at(&mod_tab);
        assert!(top_items.iter().any(|i| i.label == "Bitwise" && i.kind == CompletionKind::Type));

        // Dot-member completion for Camera.cap, Crypto.ml, and Bitwise.set
        let mut cam_tab = EditorTab::from_memory(
            "Cam.aloft",
            "src/Cam.aloft",
            proj.join("src/Cam.aloft"),
            "component Cam {\n    update run() {\n        Camera.cap",
        );
        cam_tab.cursor_line = 2;
        cam_tab.cursor_col = 18;
        let (_, _, cam_items) = engine.complete_at(&cam_tab);
        assert!(cam_items.iter().any(|i| i.label == "capture" && i.kind == CompletionKind::Method));

        let mut crypto_tab = EditorTab::from_memory(
            "PQ.aloft",
            "src/PQ.aloft",
            proj.join("src/PQ.aloft"),
            "component PQ {\n    update run() {\n        Crypto.ml",
        );
        crypto_tab.cursor_line = 2;
        crypto_tab.cursor_col = 17;
        let (_, _, pq_items) = engine.complete_at(&crypto_tab);
        assert!(pq_items.iter().any(|i| i.label == "mlKemKeyPair" && i.detail.contains("@extendedweb/crypto")));

        // Hover on qualified Intl.t and top-level JFluxCrypto
        let mut hover_tab = EditorTab::from_memory(
            "I18n.aloft",
            "src/I18n.aloft",
            proj.join("src/I18n.aloft"),
            "component I18n {\n    update run() {\n        Intl.t(\"welcome\")\n        JFluxCrypto.handshake()\n    }\n}",
        );
        hover_tab.cursor_line = 2;
        hover_tab.cursor_col = 13; // cursor on `t` in `Intl.t`
        let hv = engine.hover_at(&hover_tab).expect("hover for Intl.t");
        assert_eq!(hv.title, "Intl.t");
        assert!(hv.signature.contains("@extendedweb/intl"));

        hover_tab.cursor_line = 3;
        hover_tab.cursor_col = 10; // cursor on `JFluxCrypto`
        let hv2 = engine.hover_at(&hover_tab).expect("hover for JFluxCrypto");
        assert_eq!(hv2.title, "JFluxCrypto");
        assert!(hv2.signature.contains("@extendedweb/encrypted-api"));

        // Dynamic aloft_modules/ indexing
        engine.index_source(
            &proj.join("aloft_modules/acme-charts/Chart.aloft"),
            "component AcmeChart {\n    mount: Container()\n}",
        );
        assert!(engine.symbols.contains_key("AcmeChart"));
    }

    #[test]
    fn devtools_drawer_handles_rtl_deep_links_and_mocks() {
        let proj = PathBuf::from("../aloft-server/fake-project");
        let mut app = IdeApp::open(proj, None);
        app.show_devtools = true;

        // 1. RTL / LTR toggle
        assert!(!app.simulator.rtl_mode);
        app.simulator.toggle_rtl();
        assert!(app.simulator.rtl_mode);
        assert_eq!(app.simulator.scene.ctx.state.get("dir"), serde_json::json!("rtl"));

        // 2. Deep Link routing
        let res = app.simulator.trigger_deep_link("aloft://app/login");
        assert!(res.contains("/login"), "unexpected deep link status: {res}");
        assert_eq!(app.simulator.route, "/login");

        // 3. Hardware capability mock injection + invocation + reset
        let msg = app.simulator.apply_mock_preset("gps");
        assert!(msg.contains("37.7749"));
        assert!(app.simulator.active_mocks.contains_key("geolocation"));
        let gps_val = app
            .simulator
            .scene
            .ctx
            .capabilities
            .invoke("geolocation", "getCurrentPosition", serde_json::json!({}))
            .expect("mocked geolocation invoke");
        assert_eq!(gps_val.get("mock"), Some(&serde_json::json!(true)));
        assert_eq!(gps_val.get("latitude"), Some(&serde_json::json!(37.7749)));

        // Render full IDE with DevTools drawer open
        let pm = app.render_to_pixmap(1280, 800);
        assert_eq!(pm.width(), 1280);
        assert_eq!(pm.height(), 800);

        app.simulator.clear_mocks();
        assert!(app.simulator.active_mocks.is_empty());
    }
}
