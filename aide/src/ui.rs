//! JetBrains Fleet + VS Code Island Workbench Renderer & Interactive Controller for A.IDE.

use crate::assistant::{AiAssistantPane, ChatRole};
use crate::devices::{DeviceManager, RunLogKind, TargetKind};
use crate::diagnostics::{analyze_document, count_severities, Diagnostic, Severity};
use crate::editor::{EditorTab, EditorWorkspace};
use crate::lsp::{CompletionKind, LanguageEngine};
use crate::preview::{LiveSimulator, SimulatorMode};
use crate::project::ProjectNavigator;
use crate::syntax::{tokenize_line, Language};
use crate::terminal::TerminalManager;
use crate::theme::IdeTheme;
use aloft_runtime::node::Rect;
use aloft_runtime::style::Rgba;
use cosmic_text::{Attrs, Buffer, Family, FontSystem, Metrics, Shaping, SwashCache, Weight};
use std::path::{Path, PathBuf};
use tiny_skia::{FillRule, Paint, PathBuilder, Pixmap, PixmapPaint, Stroke, Transform};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BottomTab {
    Terminal,
    Problems,
    RunOutput,
    AiAssistant,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum FocusPane {
    Editor,
    Terminal,
    AiInput,
    Navigator,
    Simulator,
    QuickOpen,
    DevToolsDeepLink,
}

#[derive(Debug, Clone)]
enum HitAction {
    ToggleTheme,
    ToggleLeftPane,
    ToggleRightPane,
    ToggleBottomPane,
    RunActiveTarget,
    StartDevServer,
    StopActiveTarget,
    ReloadSimulator,
    OpenQuickOpen,
    QuickOpenSelect(usize),
    CycleTarget,
    OpenFile(PathBuf),
    ToggleDir(PathBuf),
    SelectEditorTab(usize),
    CloseEditorTab(usize),
    SelectBottomTab(BottomTab),
    SelectTerminalTab(usize),
    AddTerminalTab,
    CloseTerminalTab(usize),
    JumpDiagnostic(usize),
    ClearRunLogs,
    AiQuickPrompt(&'static str),
    SetSimMode(SimulatorMode),
    SimNavigate(String),
    ToggleSimTheme,
    ToggleDevTools,
    ToggleRtl,
    TriggerDeepLink,
    ApplyMockPreset(&'static str),
    ClearMocks,
    RefreshDevices,
    SelectDevice(usize),
    Focus(FocusPane),
    ClickEditorLine(usize, usize),
    AcceptCompletion(usize),
    SimCanvasClick(Rect),
}

struct HitZone {
    rect: Rect,
    action: HitAction,
}

pub struct IdeApp {
    pub theme: IdeTheme,
    pub navigator: ProjectNavigator,
    pub editor: EditorWorkspace,
    pub lsp: LanguageEngine,
    pub terminal: TerminalManager,
    pub devices: DeviceManager,
    pub assistant: AiAssistantPane,
    pub simulator: LiveSimulator,
    pub diagnostics: Vec<Diagnostic>,

    pub bottom_tab: BottomTab,
    pub focus: FocusPane,
    pub show_left: bool,
    pub show_right: bool,
    pub show_bottom: bool,
    pub show_devtools: bool,

    pub quick_open_visible: bool,
    pub quick_open_query: String,
    pub quick_open_selected: usize,
    pub quick_open_matches: Vec<(String, PathBuf)>,

    pub viewport_w: f32,
    pub viewport_h: f32,
    pub font_system: FontSystem,
    pub swash_cache: SwashCache,

    hit_zones: Vec<HitZone>,
    sim_canvas_rect: Rect,
    editor_body_rect: Rect,
    left_body_rect: Rect,
    bottom_body_rect: Rect,
}

impl IdeApp {
    pub fn open(project_root: PathBuf, initial_file: Option<PathBuf>) -> Self {
        let navigator = ProjectNavigator::open(project_root.clone());
        let mut editor = EditorWorkspace::new();
        let lsp = LanguageEngine::new(&navigator.root);
        let terminal = TerminalManager::new(navigator.root.clone());
        let devices = DeviceManager::new();
        let assistant = AiAssistantPane::new();
        let simulator = LiveSimulator::new(&navigator.root);

        // Open initial file or default project files (Aloft + Java sample if available)
        if let Some(f) = initial_file {
            let _ = editor.open_file(&f, &navigator.root);
        } else {
            let gallery = navigator.root.join("src").join("GalleryComponent.aloft");
            if gallery.is_file() {
                let _ = editor.open_file(&gallery, &navigator.root);
            }
            let theme_file = navigator.root.join("src").join("MyTheme.aloft");
            if theme_file.is_file() {
                let _ = editor.open_file(&theme_file, &navigator.root);
            }
            // Open a real Java StyleModule tab if present in workspace so both Aloft & Java are showcased
            let java_candidates = [
                navigator.root.join("plugins").join("CustomStyleModule.java"),
                navigator.root.join("../../aloft-lib/src/main/java/io/extendedweb/aloft/lib/DefaultModule.java"),
            ];
            let mut opened_java = false;
            for jc in &java_candidates {
                if jc.is_file() {
                    if editor.open_file(jc, &navigator.root).is_ok() {
                        opened_java = true;
                        break;
                    }
                }
            }
            if !opened_java {
                editor.tabs.push(EditorTab::from_memory(
                    "CustomStyleModule.java",
                    "plugins/CustomStyleModule.java",
                    navigator.root.join("plugins/CustomStyleModule.java"),
                    SAMPLE_JAVA_STYLE_MODULE,
                ));
            }
            if !editor.tabs.is_empty() {
                editor.active = 0;
            }
        }

        let mut app = Self {
            theme: IdeTheme::fleet_dark(),
            navigator,
            editor,
            lsp,
            terminal,
            devices,
            assistant,
            simulator,
            diagnostics: Vec::new(),
            bottom_tab: BottomTab::Terminal,
            focus: FocusPane::Editor,
            show_left: true,
            show_right: true,
            show_bottom: true,
            show_devtools: false,
            quick_open_visible: false,
            quick_open_query: String::new(),
            quick_open_selected: 0,
            quick_open_matches: Vec::new(),
            viewport_w: 1600.0,
            viewport_h: 1000.0,
            font_system: FontSystem::new(),
            swash_cache: SwashCache::new(),
            hit_zones: Vec::new(),
            sim_canvas_rect: Rect::default(),
            editor_body_rect: Rect::default(),
            left_body_rect: Rect::default(),
            bottom_body_rect: Rect::default(),
        };
        app.recompute_diagnostics();
        app
    }

    pub fn recompute_diagnostics(&mut self) {
        let mut all = Vec::new();
        for tab in &self.editor.tabs {
            let txt = tab.full_text();
            all.extend(analyze_document(&tab.path, &tab.rel_path, &txt));
        }
        // Also scan unopened project files
        for (p, rel) in self.navigator.all_source_files() {
            if self.editor.tabs.iter().any(|t| t.path == p) {
                continue;
            }
            if let Ok(txt) = std::fs::read_to_string(&p) {
                all.extend(analyze_document(&p, &rel, &txt));
            }
        }
        self.diagnostics = all;
    }

    pub fn reload_simulator(&mut self) {
        let active_override = self
            .editor
            .active_tab()
            .map(|t| (t.title.clone(), t.full_text()));
        if let Some((ref name, ref txt)) = active_override {
            self.simulator
                .reload_from_project(&self.navigator.root, Some((name.as_str(), txt.as_str())));
        } else {
            self.simulator.reload_from_project(&self.navigator.root, None);
        }
    }

    pub fn save_active_file(&mut self) {
        if let Some(tab) = self.editor.active_tab_mut() {
            match tab.save() {
                Ok(()) => {
                    let msg = format!("[Save] Saved {}", tab.rel_path);
                    self.devices.log(RunLogKind::Success, msg);
                }
                Err(e) => {
                    self.devices.log(RunLogKind::Error, e);
                }
            }
        }
        self.recompute_diagnostics();
        self.reload_simulator();
        let _ = self.simulator.poll_dev_hmr();
    }

    pub fn render_to_pixmap(&mut self, width: u32, height: u32) -> Pixmap {
        self.viewport_w = width as f32;
        self.viewport_h = height as f32;
        self.hit_zones.clear();

        let mut pixmap = Pixmap::new(width.max(1), height.max(1)).expect("allocate IDE pixmap");
        pixmap.fill(self.theme.canvas_bg.to_skia());

        let w = self.viewport_w;
        let h = self.viewport_h;
        let gap = 7.0_f32;
        let header_h = 44.0_f32;
        let status_h = 26.0_f32;

        // 1. Top Fleet Header Bar
        let header_rect = Rect { x: 0.0, y: 0.0, w, h: header_h };
        self.paint_header(&mut pixmap, header_rect);

        // 2. Main Workbench Area (Fleet floating islands!)
        let work_y = header_h + gap;
        let work_h = (h - header_h - status_h - gap * 2.0).max(200.0);

        let left_w = if self.show_left { (w * 0.165).clamp(215.0, 275.0) } else { 0.0 };
        let right_w = if self.show_right { (w * 0.305).clamp(390.0, 500.0) } else { 0.0 };
        let center_x = if self.show_left { gap + left_w + gap } else { gap };
        let center_w = (w - center_x - if self.show_right { right_w + gap * 2.0 } else { gap }).max(260.0);

        if self.show_left {
            let left_rect = Rect { x: gap, y: work_y, w: left_w, h: work_h };
            self.paint_left_navigator(&mut pixmap, left_rect);
        }

        let bottom_h = if self.show_bottom { (work_h * 0.30).clamp(210.0, 300.0) } else { 0.0 };
        let editor_h = if self.show_bottom { (work_h - bottom_h - gap).max(160.0) } else { work_h };

        let editor_rect = Rect { x: center_x, y: work_y, w: center_w, h: editor_h };
        self.paint_editor(&mut pixmap, editor_rect);

        if self.show_bottom {
            let bottom_rect = Rect { x: center_x, y: work_y + editor_h + gap, w: center_w, h: bottom_h };
            self.paint_bottom_dock(&mut pixmap, bottom_rect);
        }

        if self.show_right {
            let right_rect = Rect { x: w - gap - right_w, y: work_y, w: right_w, h: work_h };
            self.paint_right_simulator(&mut pixmap, right_rect);
        }

        // 3. Bottom Status Bar
        let status_rect = Rect { x: 0.0, y: h - status_h, w, h: status_h };
        self.paint_status_bar(&mut pixmap, status_rect);

        // 4. Quick-Open Fuzzy File Finder Modal (Ctrl+P)
        if self.quick_open_visible {
            self.paint_quick_open_modal(&mut pixmap, w, h);
        }

        pixmap
    }

    pub fn open_quick_open(&mut self) {
        self.quick_open_visible = true;
        self.quick_open_query.clear();
        self.quick_open_selected = 0;
        self.focus = FocusPane::QuickOpen;
        self.refresh_quick_open_matches();
    }

    pub fn close_quick_open(&mut self) {
        self.quick_open_visible = false;
        self.quick_open_query.clear();
        self.focus = FocusPane::Editor;
    }

    pub fn refresh_quick_open_matches(&mut self) {
        let mut all_files: Vec<(String, PathBuf)> = Vec::new();
        collect_project_files(&self.navigator.root, &self.navigator.root, &mut all_files, 0);
        let q = self.quick_open_query.trim().to_ascii_lowercase();
        let mut scored: Vec<(i32, String, PathBuf)> = all_files
            .into_iter()
            .filter_map(|(rel, p)| {
                let score = fuzzy_match_score(&q, &rel)?;
                Some((score, rel, p))
            })
            .collect();
        scored.sort_by(|a, b| b.0.cmp(&a.0).then_with(|| a.1.cmp(&b.1)));
        self.quick_open_matches = scored.into_iter().take(12).map(|(_, r, p)| (r, p)).collect();
        if self.quick_open_selected >= self.quick_open_matches.len() {
            self.quick_open_selected = 0;
        }
    }

    fn paint_quick_open_modal(&mut self, pm: &mut Pixmap, w: f32, h: f32) {
        fill_rect(pm, Rect { x: 0.0, y: 0.0, w, h }, Rgba { r: 0, g: 0, b: 0, a: 110 });
        let mw = 540.0_f32.min(w - 40.0);
        let row_h = 28.0_f32;
        let vis = self.quick_open_matches.len().clamp(1, 9);
        let mh = 54.0 + (vis as f32) * row_h + 28.0;
        let mx = (w - mw) * 0.5;
        let my = (h * 0.14).max(56.0);
        let mr = Rect { x: mx, y: my, w: mw, h: mh };

        fill_round_rect(pm, Rect { x: mr.x + 2.0, y: mr.y + 6.0, w: mr.w, h: mr.h }, 12.0, Rgba { r: 0, g: 0, b: 0, a: 120 });
        fill_round_rect(pm, mr, 12.0, self.theme.surface_elevated);
        stroke_round_rect(pm, mr, 12.0, 1.5, self.theme.accent);

        let inp_r = Rect { x: mr.x + 12.0, y: mr.y + 12.0, w: mr.w - 24.0, h: 32.0 };
        fill_round_rect(pm, inp_r, 7.0, self.theme.editor_bg);
        stroke_round_rect(pm, inp_r, 7.0, 1.0, self.theme.border);
        let display_q = if self.quick_open_query.is_empty() {
            "Quick Open — type a .aloft, .java, or .json filename...▏".to_string()
        } else {
            format!("{}▏", self.quick_open_query)
        };
        let q_col = if self.quick_open_query.is_empty() { self.theme.text_muted } else { self.theme.text_primary };
        self.draw_text(pm, &display_q, inp_r.x + 10.0, inp_r.y + 7.0, 13.0, Weight::NORMAL, false, q_col, Some(inp_r.w - 20.0));

        let matches = self.quick_open_matches.clone();
        let mut cy = mr.y + 52.0;
        if matches.is_empty() {
            self.draw_text(pm, "No matching files in project.", mr.x + 18.0, cy + 5.0, 12.0, Weight::NORMAL, false, self.theme.text_muted, None);
        } else {
            for (idx, (rel, _)) in matches.iter().take(9).enumerate() {
                let rr = Rect { x: mr.x + 10.0, y: cy, w: mr.w - 20.0, h: row_h - 2.0 };
                let sel = idx == self.quick_open_selected;
                if sel {
                    fill_round_rect(pm, rr, 6.0, self.theme.selection_bg);
                }
                let col = if sel { self.theme.text_primary } else { self.theme.text_secondary };
                self.draw_text(pm, rel, rr.x + 10.0, rr.y + 5.0, 12.2, if sel { Weight::SEMIBOLD } else { Weight::NORMAL }, true, col, Some(rr.w - 20.0));
                self.hit_zones.push(HitZone { rect: rr, action: HitAction::QuickOpenSelect(idx) });
                cy += row_h;
            }
        }
        self.draw_text(pm, "↑↓ Navigate  ·  Enter Open  ·  Esc Close", mr.x + 14.0, mr.y + mr.h - 22.0, 10.5, Weight::NORMAL, false, self.theme.text_muted, None);
    }

    pub fn render_to_png(&mut self, width: u32, height: u32, out_path: impl AsRef<Path>) -> Result<(), String> {
        let pm = self.render_to_pixmap(width, height);
        if let Some(parent) = out_path.as_ref().parent() {
            let _ = std::fs::create_dir_all(parent);
        }
        pm.save_png(out_path).map_err(|e| format!("PNG save error: {e}"))
    }

    fn paint_header(&mut self, pm: &mut Pixmap, r: Rect) {
        fill_rect(pm, r, self.theme.header_bg);
        fill_rect(pm, Rect { x: r.x, y: r.y + r.h - 1.0, w: r.w, h: 1.0 }, self.theme.border);

        // Brand emblem: Fleet-style glowing blue rounded tile "A"
        let logo_r = Rect { x: 14.0, y: 9.0, w: 26.0, h: 26.0 };
        fill_round_rect(pm, logo_r, 7.0, self.theme.accent);
        self.draw_text(pm, "A", logo_r.x + 8.0, logo_r.y + 4.0, 14.5, Weight::BOLD, false, self.theme.accent_fg, None);
        self.draw_text(pm, "A.IDE", 48.0, 13.0, 14.0, Weight::BOLD, false, self.theme.text_primary, None);

        // Project pill
        let proj_w = (self.navigator.project_name.len() as f32 * 7.6 + 24.0).clamp(96.0, 180.0);
        let proj_r = Rect { x: 102.0, y: 9.0, w: proj_w, h: 26.0 };
        fill_round_rect(pm, proj_r, 6.0, self.theme.surface_elevated);
        stroke_round_rect(pm, proj_r, 6.0, 1.0, self.theme.border);
        self.draw_text(pm, &self.navigator.project_name.clone(), proj_r.x + 10.0, proj_r.y + 5.0, 12.5, Weight::SEMIBOLD, false, self.theme.text_primary, Some(proj_w - 16.0));

        // Branch pill + Quick Open (Ctrl+P) + Live Dev Server button
        let br_r = Rect { x: proj_r.x + proj_r.w + 8.0, y: 9.0, w: 72.0, h: 26.0 };
        fill_round_rect(pm, br_r, 6.0, self.theme.surface_elevated);
        stroke_round_rect(pm, br_r, 6.0, 1.0, self.theme.border_subtle);
        let qo_r = Rect { x: br_r.x + br_r.w + 8.0, y: 9.0, w: 148.0, h: 26.0 };
        fill_round_rect(pm, qo_r, 6.0, self.theme.editor_bg);
        stroke_round_rect(pm, qo_r, 6.0, 1.0, self.theme.border_subtle);
        self.draw_text(pm, "Ctrl+P  Find file...", qo_r.x + 10.0, qo_r.y + 5.5, 11.2, Weight::NORMAL, false, self.theme.text_muted, Some(qo_r.w - 16.0));
        self.hit_zones.push(HitZone { rect: qo_r, action: HitAction::OpenQuickOpen });
        let dev_r = Rect { x: qo_r.x + qo_r.w + 8.0, y: 9.0, w: 86.0, h: 26.0 };
        fill_round_rect(pm, dev_r, 6.0, self.theme.surface_elevated);
        stroke_round_rect(pm, dev_r, 6.0, 1.0, if self.simulator.dev_server_online { self.theme.run_green } else { self.theme.border_subtle });
        self.draw_text(pm, if self.simulator.dev_server_online { "● Dev HMR" } else { "▷ Dev" }, dev_r.x + 10.0, dev_r.y + 5.5, 11.2, Weight::SEMIBOLD, false, if self.simulator.dev_server_online { self.theme.run_green } else { self.theme.text_secondary }, None);
        self.hit_zones.push(HitZone { rect: dev_r, action: HitAction::StartDevServer });
        self.draw_text(pm, "⎇ main", br_r.x + 10.0, br_r.y + 5.0, 12.0, Weight::MEDIUM, false, self.theme.text_secondary, None);

        // Center: Device / Simulator selector + Run + Stop + Hot Reload
        let target = self.devices.active_target().clone();
        let target_w = 248.0_f32;
        let center_group_w = target_w + 8.0 + 76.0 + 6.0 + 30.0 + 6.0 + 30.0;
        let gx = ((r.w - center_group_w) * 0.5).max(br_r.x + br_r.w + 16.0);

        let tgt_r = Rect { x: gx, y: 8.0, w: target_w, h: 28.0 };
        fill_round_rect(pm, tgt_r, 7.0, self.theme.surface_elevated);
        stroke_round_rect(pm, tgt_r, 7.0, 1.0, self.theme.border);
        let dot_color = if target.connected { self.theme.run_green } else { self.theme.warning };
        fill_round_rect(pm, Rect { x: tgt_r.x + 10.0, y: tgt_r.y + 10.0, w: 8.0, h: 8.0 }, 4.0, dot_color);
        self.draw_text(pm, &target.name, tgt_r.x + 24.0, tgt_r.y + 6.0, 12.2, Weight::MEDIUM, false, self.theme.text_primary, Some(target_w - 44.0));
        self.draw_text(pm, "▾", tgt_r.x + target_w - 18.0, tgt_r.y + 6.0, 12.0, Weight::NORMAL, false, self.theme.text_muted, None);
        self.hit_zones.push(HitZone { rect: tgt_r, action: HitAction::CycleTarget });

        // Run button
        let run_r = Rect { x: tgt_r.x + tgt_r.w + 8.0, y: 8.0, w: 76.0, h: 28.0 };
        fill_round_rect(pm, run_r, 7.0, self.theme.run_green);
        self.draw_text(pm, "▶ Run", run_r.x + 15.0, run_r.y + 6.0, 12.5, Weight::SEMIBOLD, false, Rgba::WHITE, None);
        self.hit_zones.push(HitZone { rect: run_r, action: HitAction::RunActiveTarget });

        // Stop button
        let stop_r = Rect { x: run_r.x + run_r.w + 6.0, y: 8.0, w: 30.0, h: 28.0 };
        fill_round_rect(pm, stop_r, 7.0, self.theme.surface_elevated);
        stroke_round_rect(pm, stop_r, 7.0, 1.0, self.theme.border);
        let stop_col = if self.devices.is_running { self.theme.stop_red } else { self.theme.text_muted };
        fill_round_rect(pm, Rect { x: stop_r.x + 10.0, y: stop_r.y + 9.0, w: 10.0, h: 10.0 }, 2.0, stop_col);
        self.hit_zones.push(HitZone { rect: stop_r, action: HitAction::StopActiveTarget });

        // Hot Reload button
        let rel_r = Rect { x: stop_r.x + stop_r.w + 6.0, y: 8.0, w: 30.0, h: 28.0 };
        fill_round_rect(pm, rel_r, 7.0, self.theme.surface_elevated);
        stroke_round_rect(pm, rel_r, 7.0, 1.0, self.theme.border);
        self.draw_text(pm, "↻", rel_r.x + 9.0, rel_r.y + 5.0, 14.0, Weight::BOLD, false, self.theme.info, None);
        self.hit_zones.push(HitZone { rect: rel_r, action: HitAction::ReloadSimulator });

        // Right controls: Panel toggles + Fleet Theme toggle
        let mut rx = r.w - 14.0;
        let theme_lbl = if self.theme.is_dark() { "☀ Light" } else { "☾ Dark" };
        let theme_r = Rect { x: rx - 76.0, y: 9.0, w: 76.0, h: 26.0 };
        fill_round_rect(pm, theme_r, 6.0, self.theme.surface_elevated);
        stroke_round_rect(pm, theme_r, 6.0, 1.0, self.theme.border);
        self.draw_text(pm, theme_lbl, theme_r.x + 12.0, theme_r.y + 5.0, 12.0, Weight::MEDIUM, false, self.theme.text_primary, None);
        self.hit_zones.push(HitZone { rect: theme_r, action: HitAction::ToggleTheme });
        rx = theme_r.x - 8.0;

        for (lbl, active, act) in [
            ("Sim", self.show_right, HitAction::ToggleRightPane),
            ("Dock", self.show_bottom, HitAction::ToggleBottomPane),
            ("Nav", self.show_left, HitAction::ToggleLeftPane),
        ] {
            let br = Rect { x: rx - 46.0, y: 9.0, w: 46.0, h: 26.0 };
            fill_round_rect(pm, br, 6.0, if active { self.theme.accent_soft } else { self.theme.surface_elevated });
            stroke_round_rect(pm, br, 6.0, 1.0, if active { self.theme.accent } else { self.theme.border_subtle });
            self.draw_text(pm, lbl, br.x + 9.0, br.y + 5.0, 11.5, Weight::SEMIBOLD, false, if active { self.theme.accent } else { self.theme.text_secondary }, None);
            self.hit_zones.push(HitZone { rect: br, action: act });
            rx = br.x - 6.0;
        }
    }

    fn paint_left_navigator(&mut self, pm: &mut Pixmap, r: Rect) {
        fill_round_rect(pm, r, 10.0, self.theme.island_bg);
        stroke_round_rect(pm, r, 10.0, 1.0, self.theme.border);

        // Header
        self.draw_text(pm, "PROJECT", r.x + 14.0, r.y + 11.0, 11.0, Weight::BOLD, false, self.theme.text_muted, None);
        self.draw_text(pm, &self.navigator.project_name.clone(), r.x + 76.0, r.y + 10.0, 12.0, Weight::SEMIBOLD, false, self.theme.text_secondary, Some(r.w - 90.0));
        fill_rect(pm, Rect { x: r.x + 1.0, y: r.y + 34.0, w: r.w - 2.0, h: 1.0 }, self.theme.border_subtle);

        let body = Rect { x: r.x + 6.0, y: r.y + 40.0, w: r.w - 12.0, h: r.h - 46.0 };
        self.left_body_rect = body;
        self.hit_zones.push(HitZone { rect: body, action: HitAction::Focus(FocusPane::Navigator) });

        let active_path = self.editor.active_tab().map(|t| t.path.clone());
        let rows = self.navigator.rows.clone();
        let row_h = 26.0_f32;
        let mut cy = body.y - self.navigator.scroll_y;

        for row in rows {
            if cy + row_h < body.y {
                cy += row_h;
                continue;
            }
            if cy > body.y + body.h - 6.0 {
                break;
            }
            let rr = Rect { x: body.x, y: cy, w: body.w, h: row_h - 2.0 };
            let is_active = active_path.as_ref().map(|p| p == &row.path).unwrap_or(false);
            if is_active {
                fill_round_rect(pm, rr, 6.0, self.theme.accent_soft);
                fill_round_rect(pm, Rect { x: rr.x + 2.0, y: rr.y + 5.0, w: 3.0, h: rr.h - 10.0 }, 2.0, self.theme.accent);
            }

            let indent = (row.depth as f32) * 14.0 + 10.0;
            if row.is_dir {
                let chev = if row.expanded { "▾" } else { "▸" };
                self.draw_text(pm, chev, rr.x + indent, rr.y + 4.0, 12.0, Weight::NORMAL, false, self.theme.text_muted, None);
                self.draw_text(pm, &row.name, rr.x + indent + 14.0, rr.y + 4.0, 12.5, Weight::SEMIBOLD, false, self.theme.text_primary, Some(rr.w - indent - 20.0));
                self.hit_zones.push(HitZone { rect: rr, action: HitAction::ToggleDir(row.path.clone()) });
            } else {
                let lang = Language::from_path(&row.name);
                let (tag, col) = match lang {
                    Language::Aloft => ("A", self.theme.syn_component),
                    Language::Java => ("J", self.theme.syn_keyword),
                    Language::Json => ("{}", self.theme.syn_annotation),
                    Language::Css => ("#", self.theme.syn_type),
                    Language::Rust => ("R", self.theme.error),
                    Language::Plain => ("•", self.theme.text_muted),
                };
                self.draw_text(pm, tag, rr.x + indent, rr.y + 4.5, 11.0, Weight::BOLD, true, col, None);
                let fg = if is_active { self.theme.text_primary } else { self.theme.text_secondary };
                self.draw_text(pm, &row.name, rr.x + indent + 16.0, rr.y + 4.0, 12.5, if is_active { Weight::SEMIBOLD } else { Weight::NORMAL }, false, fg, Some(rr.w - indent - 22.0));
                self.hit_zones.push(HitZone { rect: rr, action: HitAction::OpenFile(row.path.clone()) });
            }
            cy += row_h;
        }
    }

    fn paint_editor(&mut self, pm: &mut Pixmap, r: Rect) {
        fill_round_rect(pm, r, 10.0, self.theme.editor_bg);
        stroke_round_rect(pm, r, 10.0, 1.0, self.theme.border);

        // 1. Fleet Editor Tab Bar
        let tab_h = 36.0_f32;
        fill_round_rect(pm, Rect { x: r.x + 1.0, y: r.y + 1.0, w: r.w - 2.0, h: tab_h }, 9.0, self.theme.tab_bar_bg);
        fill_rect(pm, Rect { x: r.x + 1.0, y: r.y + tab_h, w: r.w - 2.0, h: 1.0 }, self.theme.border_subtle);

        let mut tx = r.x + 8.0;
        let tabs_snapshot: Vec<(String, Language, bool)> = self
            .editor
            .tabs
            .iter()
            .map(|t| (t.title.clone(), t.language, t.dirty))
            .collect();
        let active_idx = self.editor.active;

        for (i, (title, lang, dirty)) in tabs_snapshot.iter().enumerate() {
            let label = if *dirty { format!("{title} ●") } else { title.clone() };
            let tw = (label.len() as f32 * 7.2 + 56.0).clamp(110.0, 220.0);
            if tx + tw > r.x + r.w - 8.0 {
                break;
            }
            let tr = Rect { x: tx, y: r.y + 4.0, w: tw, h: tab_h - 6.0 };
            let is_act = i == active_idx;
            if is_act {
                fill_round_rect(pm, tr, 7.0, self.theme.tab_active_bg);
                fill_round_rect(pm, Rect { x: tr.x + 10.0, y: tr.y + tr.h - 2.0, w: tr.w - 20.0, h: 2.0 }, 1.0, self.theme.accent);
            }
            let badge_col = match lang {
                Language::Aloft => self.theme.syn_component,
                Language::Java => self.theme.syn_keyword,
                _ => self.theme.text_muted,
            };
            self.draw_text(pm, lang.badge(), tr.x + 8.0, tr.y + 7.5, 9.5, Weight::BOLD, true, badge_col, None);
            let fg = if is_act { self.theme.text_primary } else { self.theme.text_secondary };
            self.draw_text(pm, &label, tr.x + 44.0, tr.y + 6.0, 12.0, if is_act { Weight::SEMIBOLD } else { Weight::NORMAL }, false, fg, Some(tw - 64.0));
            let close_r = Rect { x: tr.x + tr.w - 20.0, y: tr.y + 5.0, w: 16.0, h: 18.0 };
            self.draw_text(pm, "×", close_r.x + 3.0, close_r.y + 1.0, 12.0, Weight::NORMAL, false, self.theme.text_muted, None);

            self.hit_zones.push(HitZone { rect: Rect { x: tr.x, y: tr.y, w: tr.w - 22.0, h: tr.h }, action: HitAction::SelectEditorTab(i) });
            self.hit_zones.push(HitZone { rect: close_r, action: HitAction::CloseEditorTab(i) });
            tx += tw + 4.0;
        }

        // 2. Breadcrumb Strip
        let bc_y = r.y + tab_h + 1.0;
        let bc_h = 24.0_f32;
        fill_rect(pm, Rect { x: r.x + 1.0, y: bc_y + bc_h - 1.0, w: r.w - 2.0, h: 1.0 }, self.theme.border_subtle);

        let Some(tab) = self.editor.active_tab().cloned() else {
            self.draw_text(pm, "Select a .aloft or .java file from Project Navigator.", r.x + 28.0, bc_y + 44.0, 13.5, Weight::NORMAL, false, self.theme.text_muted, None);
            return;
        };

        let crumb = tab.rel_path.replace('/', "  ›  ");
        self.draw_text(pm, &crumb, r.x + 14.0, bc_y + 4.0, 11.5, Weight::NORMAL, false, self.theme.text_muted, Some(r.w - 280.0));
        self.draw_text(pm, &format!("{}  ·  Ctrl+Space Complete  ·  F12 Def", tab.language.display_name()), r.x + r.w - 275.0, bc_y + 4.0, 10.8, Weight::MEDIUM, false, self.theme.text_muted, None);

        // 3. Code Viewport (Gutter + Syntax-Highlighted Lines + Inline Diagnostics)
        let code_r = Rect { x: r.x + 1.0, y: bc_y + bc_h, w: r.w - 2.0, h: r.h - tab_h - bc_h - 4.0 };
        self.editor_body_rect = code_r;
        self.hit_zones.push(HitZone { rect: code_r, action: HitAction::Focus(FocusPane::Editor) });

        let gutter_w = 52.0_f32;
        fill_rect(pm, Rect { x: code_r.x + gutter_w, y: code_r.y, w: 1.0, h: code_r.h }, self.theme.border_subtle);

        let line_h = 21.0_f32;
        let font_size = 13.2_f32;
        let char_w = 7.95_f32;
        let first_line = (tab.scroll_y / line_h).floor().max(0.0) as usize;
        let visible_lines = ((code_r.h / line_h).ceil() as usize) + 1;

        let mut in_block_comment = false;
        for idx in 0..first_line.min(tab.lines.len()) {
            let _ = tokenize_line(&tab.lines[idx], tab.language, &mut in_block_comment);
        }

        for i in 0..visible_lines {
            let lidx = first_line + i;
            if lidx >= tab.lines.len() {
                break;
            }
            let ly = code_r.y + 6.0 + (i as f32) * line_h;
            if ly + line_h > code_r.y + code_r.h {
                break;
            }
            let lno = lidx + 1;
            let line_str = &tab.lines[lidx];

            // Active line highlight
            if lidx == tab.cursor_line {
                fill_rect(pm, Rect { x: code_r.x + gutter_w + 1.0, y: ly - 1.0, w: code_r.w - gutter_w - 2.0, h: line_h }, self.theme.active_line_bg);
            }

            // Diagnostics on this line
            let line_diag = self
                .diagnostics
                .iter()
                .find(|d| d.file == tab.path && d.line == lno);
            if let Some(diag) = line_diag {
                let dcol = if diag.severity == Severity::Error { self.theme.error } else { self.theme.warning };
                let dbg = if diag.severity == Severity::Error { self.theme.error_bg } else { self.theme.warning_bg };
                fill_rect(pm, Rect { x: code_r.x + gutter_w + 1.0, y: ly - 1.0, w: code_r.w - gutter_w - 2.0, h: line_h }, dbg);
                fill_round_rect(pm, Rect { x: code_r.x + 6.0, y: ly + 6.0, w: 6.0, h: 6.0 }, 3.0, dcol);
                let uw = ((line_str.trim().len().max(6) as f32) * char_w).min(code_r.w - gutter_w - 24.0);
                let leading = line_str.chars().take_while(|c| *c == ' ').count() as f32 * char_w;
                fill_rect(pm, Rect { x: code_r.x + gutter_w + 12.0 + leading, y: ly + line_h - 3.0, w: uw, h: 1.5 }, dcol);
            }

            // Line number
            let num_str = format!("{lno:>3}");
            let num_col = if lidx == tab.cursor_line { self.theme.gutter_active_fg } else { self.theme.gutter_fg };
            self.draw_text(pm, &num_str, code_r.x + 18.0, ly + 2.0, 12.0, Weight::NORMAL, true, num_col, None);

            // Syntax-highlighted tokens
            let tokens = tokenize_line(line_str, tab.language, &mut in_block_comment);
            let mut cx = code_r.x + gutter_w + 12.0;
            let max_x = code_r.x + code_r.w - 10.0;
            for tok in tokens {
                if cx >= max_x {
                    break;
                }
                let slice = &line_str[tok.start..tok.end];
                if !slice.trim().is_empty() {
                    let col = tok.kind.color(&self.theme);
                    self.draw_text(pm, slice, cx, ly + 1.5, font_size, Weight::NORMAL, true, col, Some((max_x - cx).max(12.0)));
                }
                cx += (slice.chars().count() as f32) * char_w;
            }

            // Caret on active line
            if lidx == tab.cursor_line && self.focus == FocusPane::Editor {
                let caret_x = code_r.x + gutter_w + 12.0 + (tab.cursor_col as f32) * char_w;
                if caret_x < max_x {
                    fill_rect(pm, Rect { x: caret_x, y: ly + 1.0, w: 2.0, h: line_h - 3.0 }, self.theme.accent);
                }
            }

            self.hit_zones.push(HitZone {
                rect: Rect { x: code_r.x + gutter_w, y: ly, w: code_r.w - gutter_w, h: line_h },
                action: HitAction::ClickEditorLine(lidx, 0),
            });
        }

        // 4. Floating Fleet LSP Autocomplete Popup & Hover Tooltip anchored to caret
        let caret_row_vis = tab.cursor_line.saturating_sub(first_line);
        let caret_x = (code_r.x + gutter_w + 12.0 + (tab.cursor_col as f32) * char_w).clamp(code_r.x + gutter_w + 12.0, code_r.x + code_r.w - 40.0);
        let caret_y = code_r.y + 6.0 + (caret_row_vis as f32) * line_h;

        if self.lsp.popup.visible && !self.lsp.popup.items.is_empty() {
            self.paint_autocomplete_popup(pm, code_r, caret_x, caret_y + line_h);
        } else if let Some(ref hover) = self.lsp.hover.clone() {
            let hw = 390.0_f32.min(code_r.w - 24.0);
            let hh = 78.0_f32;
            let hx = caret_x.min(code_r.x + code_r.w - hw - 10.0);
            let hy = if caret_y - hh - 6.0 > code_r.y { caret_y - hh - 6.0 } else { caret_y + line_h + 4.0 };
            let hr = Rect { x: hx, y: hy, w: hw, h: hh };
            fill_round_rect(pm, hr, 8.0, self.theme.surface_elevated);
            stroke_round_rect(pm, hr, 8.0, 1.0, self.theme.accent);
            self.draw_text(pm, &hover.title, hr.x + 12.0, hr.y + 8.0, 12.5, Weight::BOLD, true, self.theme.syn_component, Some(hw - 24.0));
            self.draw_text(pm, &hover.signature, hr.x + 12.0, hr.y + 26.0, 11.2, Weight::MEDIUM, true, self.theme.syn_type, Some(hw - 24.0));
            let _ = self.draw_text_wrapped(pm, &hover.docs, hr.x + 12.0, hr.y + 44.0, 11.5, Weight::NORMAL, false, self.theme.text_secondary, hw - 24.0, 30.0);
        }
    }

    fn paint_autocomplete_popup(&mut self, pm: &mut Pixmap, bounds: Rect, anchor_x: f32, anchor_y: f32) {
        let items = self.lsp.popup.items.clone();
        let selected = self.lsp.popup.selected.min(items.len().saturating_sub(1));
        let max_vis = items.len().min(7);
        let row_h = 25.0_f32;
        let doc_h = 40.0_f32;
        let pw = 430.0_f32.min(bounds.w - 24.0);
        let ph = (max_vis as f32) * row_h + doc_h + 12.0;

        let px = anchor_x.min(bounds.x + bounds.w - pw - 10.0).max(bounds.x + 10.0);
        let py = if anchor_y + ph <= bounds.y + bounds.h {
            anchor_y + 2.0
        } else {
            (anchor_y - 21.0 - ph - 4.0).max(bounds.y + 6.0)
        };
        let pr = Rect { x: px, y: py, w: pw, h: ph };

        // Subtle Fleet drop shadow + elevated island popup
        fill_round_rect(pm, Rect { x: pr.x + 2.0, y: pr.y + 4.0, w: pr.w, h: pr.h }, 9.0, Rgba { r: 0, g: 0, b: 0, a: 90 });
        fill_round_rect(pm, pr, 9.0, self.theme.surface_elevated);
        stroke_round_rect(pm, pr, 9.0, 1.0, self.theme.accent);

        let window_start = if selected >= max_vis { selected - max_vis + 1 } else { 0 };
        let mut cy = pr.y + 6.0;
        for (vis_i, item) in items.iter().enumerate().skip(window_start).take(max_vis) {
            let rr = Rect { x: pr.x + 5.0, y: cy, w: pr.w - 10.0, h: row_h - 1.0 };
            let is_sel = vis_i == selected;
            if is_sel {
                fill_round_rect(pm, rr, 6.0, self.theme.accent_soft);
            }
            let kcol = match item.kind {
                CompletionKind::Component => self.theme.syn_component,
                CompletionKind::Property => self.theme.syn_property,
                CompletionKind::Keyword => self.theme.syn_keyword,
                CompletionKind::Type | CompletionKind::Method => self.theme.syn_type,
                CompletionKind::Annotation => self.theme.syn_annotation,
                CompletionKind::Selector => self.theme.syn_selector,
                CompletionKind::Symbol | CompletionKind::Snippet => self.theme.run_green,
            };
            let badge_r = Rect { x: rr.x + 5.0, y: rr.y + 4.0, w: 17.0, h: 16.0 };
            fill_round_rect(pm, badge_r, 4.0, kcol.with_alpha(0.22));
            self.draw_text(pm, item.kind.badge(), badge_r.x + 4.5, badge_r.y + 1.0, 10.5, Weight::BOLD, true, kcol, None);

            self.draw_text(
                pm,
                &item.label,
                rr.x + 28.0,
                rr.y + 4.0,
                12.2,
                if is_sel { Weight::BOLD } else { Weight::MEDIUM },
                true,
                self.theme.text_primary,
                Some(165.0),
            );
            self.draw_text(
                pm,
                &item.detail,
                rr.x + 196.0,
                rr.y + 5.0,
                11.0,
                Weight::NORMAL,
                false,
                self.theme.text_muted,
                Some((rr.w - 204.0).max(60.0)),
            );
            self.hit_zones.push(HitZone { rect: rr, action: HitAction::AcceptCompletion(vis_i) });
            cy += row_h;
        }

        // Bottom documentation strip
        let doc_y = pr.y + pr.h - doc_h;
        fill_rect(pm, Rect { x: pr.x + 1.0, y: doc_y, w: pr.w - 2.0, h: 1.0 }, self.theme.border_subtle);
        if let Some(sel_item) = items.get(selected) {
            let _ = self.draw_text_wrapped(
                pm,
                &sel_item.documentation,
                pr.x + 10.0,
                doc_y + 5.0,
                11.0,
                Weight::NORMAL,
                false,
                self.theme.text_secondary,
                pr.w - 20.0,
                20.0,
            );
            self.draw_text(pm, "Tab / Enter to accept · Esc to dismiss", pr.x + 10.0, doc_y + 22.0, 10.0, Weight::MEDIUM, false, self.theme.text_muted, None);
        }
    }

    fn paint_bottom_dock(&mut self, pm: &mut Pixmap, r: Rect) {
        fill_round_rect(pm, r, 10.0, self.theme.island_bg);
        stroke_round_rect(pm, r, 10.0, 1.0, self.theme.border);

        let bar_h = 34.0_f32;
        fill_rect(pm, Rect { x: r.x + 1.0, y: r.y + bar_h, w: r.w - 2.0, h: 1.0 }, self.theme.border_subtle);

        let (errs, warns) = count_severities(&self.diagnostics);
        let prob_lbl = if errs + warns == 0 {
            "Problems".to_string()
        } else {
            format!("Problems ({errs}E/{warns}W)")
        };

        let nav_tabs = [
            (BottomTab::Terminal, "Terminal".to_string()),
            (BottomTab::Problems, prob_lbl),
            (BottomTab::RunOutput, "Run Output".to_string()),
            (BottomTab::AiAssistant, "✦ AI Assistant".to_string()),
        ];

        let mut tx = r.x + 10.0;
        for (tab_kind, lbl) in nav_tabs {
            let tw = (lbl.len() as f32 * 7.2 + 24.0).max(86.0);
            let tr = Rect { x: tx, y: r.y + 4.0, w: tw, h: bar_h - 6.0 };
            let active = self.bottom_tab == tab_kind;
            if active {
                fill_round_rect(pm, tr, 6.0, self.theme.tab_active_bg);
                fill_round_rect(pm, Rect { x: tr.x + 8.0, y: tr.y + tr.h - 2.0, w: tr.w - 16.0, h: 2.0 }, 1.0, self.theme.accent);
            }
            let col = if active {
                self.theme.text_primary
            } else if tab_kind == BottomTab::AiAssistant {
                self.theme.syn_aloft_directive
            } else {
                self.theme.text_secondary
            };
            self.draw_text(pm, &lbl, tr.x + 12.0, tr.y + 6.0, 12.0, if active { Weight::SEMIBOLD } else { Weight::NORMAL }, false, col, None);
            self.hit_zones.push(HitZone { rect: tr, action: HitAction::SelectBottomTab(tab_kind) });
            tx += tw + 4.0;
        }

        // Sub-controls on the right of the bottom tab bar (e.g., Terminal tabs or Clear)
        if self.bottom_tab == BottomTab::Terminal {
            let mut stx = tx + 10.0;
            fill_rect(pm, Rect { x: tx + 3.0, y: r.y + 8.0, w: 1.0, h: 18.0 }, self.theme.border);
            let term_titles: Vec<String> = self.terminal.tabs.iter().map(|t| t.title.clone()).collect();
            let act_t = self.terminal.active;
            for (i, title) in term_titles.iter().enumerate() {
                let sw = 98.0_f32;
                if stx + sw > r.x + r.w - 38.0 {
                    break;
                }
                let sr = Rect { x: stx, y: r.y + 5.0, w: sw, h: 24.0 };
                fill_round_rect(pm, sr, 5.0, if i == act_t { self.theme.accent_soft } else { self.theme.surface_elevated });
                self.draw_text(pm, title, sr.x + 8.0, sr.y + 4.5, 11.2, Weight::MEDIUM, false, if i == act_t { self.theme.text_primary } else { self.theme.text_secondary }, Some(72.0));
                let cr = Rect { x: sr.x + sr.w - 18.0, y: sr.y + 3.0, w: 15.0, h: 18.0 };
                self.draw_text(pm, "×", cr.x + 2.0, cr.y + 1.0, 11.0, Weight::NORMAL, false, self.theme.text_muted, None);
                self.hit_zones.push(HitZone { rect: Rect { x: sr.x, y: sr.y, w: sr.w - 19.0, h: sr.h }, action: HitAction::SelectTerminalTab(i) });
                self.hit_zones.push(HitZone { rect: cr, action: HitAction::CloseTerminalTab(i) });
                stx += sw + 4.0;
            }
            let plus_r = Rect { x: stx, y: r.y + 5.0, w: 24.0, h: 24.0 };
            fill_round_rect(pm, plus_r, 5.0, self.theme.surface_elevated);
            self.draw_text(pm, "+", plus_r.x + 7.5, plus_r.y + 3.5, 13.5, Weight::BOLD, false, self.theme.text_primary, None);
            self.hit_zones.push(HitZone { rect: plus_r, action: HitAction::AddTerminalTab });
        } else if self.bottom_tab == BottomTab::RunOutput {
            let clr_r = Rect { x: r.x + r.w - 64.0, y: r.y + 5.0, w: 54.0, h: 24.0 };
            fill_round_rect(pm, clr_r, 5.0, self.theme.surface_elevated);
            self.draw_text(pm, "Clear", clr_r.x + 11.0, clr_r.y + 4.5, 11.5, Weight::MEDIUM, false, self.theme.text_secondary, None);
            self.hit_zones.push(HitZone { rect: clr_r, action: HitAction::ClearRunLogs });
        } else if self.bottom_tab == BottomTab::AiAssistant {
            let model_lbl = self.assistant.model_label.clone();
            self.draw_text(pm, &model_lbl, r.x + r.w - 190.0, r.y + 9.0, 11.0, Weight::MEDIUM, false, self.theme.text_muted, Some(180.0));
        }

        let body = Rect { x: r.x + 10.0, y: r.y + bar_h + 6.0, w: r.w - 20.0, h: r.h - bar_h - 12.0 };
        self.bottom_body_rect = body;

        match self.bottom_tab {
            BottomTab::Terminal => self.paint_terminal_body(pm, body),
            BottomTab::Problems => self.paint_problems_body(pm, body),
            BottomTab::RunOutput => self.paint_run_output_body(pm, body),
            BottomTab::AiAssistant => self.paint_ai_assistant_body(pm, body),
        }
    }

    fn paint_terminal_body(&mut self, pm: &mut Pixmap, body: Rect) {
        self.hit_zones.push(HitZone { rect: body, action: HitAction::Focus(FocusPane::Terminal) });
        fill_round_rect(pm, body, 6.0, self.theme.editor_bg);
        stroke_round_rect(
            pm,
            body,
            6.0,
            1.0,
            if self.focus == FocusPane::Terminal { self.theme.accent } else { self.theme.border_subtle },
        );

        let (lines, cur_row, cur_col, scrollback_len) = {
            let tab = self.terminal.active_tab();
            if let Ok(scr) = tab.screen.lock() {
                (scr.visible_lines(), scr.cursor_row, scr.cursor_col, scr.scrollback.len())
            } else {
                (Vec::new(), 0, 0, 0)
            }
        };

        let line_h = 18.0_f32;
        let char_w = 7.35_f32;
        let pad_x = body.x + 10.0;
        let pad_y = body.y + 6.0;
        let max_lines = ((body.h - 12.0) / line_h).floor().max(1.0) as usize;
        let start = lines.len().saturating_sub(max_lines);
        let max_x = body.x + body.w - 10.0;

        let mut cy = pad_y;
        for (abs_idx, (_plain, cells)) in lines.iter().enumerate().skip(start) {
            let mut cx = pad_x;
            let mut i = 0usize;
            let trimmed_len = cells
                .iter()
                .rposition(|c| c.ch != ' ')
                .map(|p| p + 1)
                .unwrap_or(0);
            while i < trimmed_len && cx < max_x {
                let fg = cells[i].fg.unwrap_or(self.theme.text_primary);
                let bold = cells[i].bold;
                let mut run = String::new();
                while i < trimmed_len && cells[i].fg.unwrap_or(self.theme.text_primary) == fg && cells[i].bold == bold {
                    run.push(cells[i].ch);
                    i += 1;
                }
                if !run.trim().is_empty() {
                    self.draw_text(
                        pm,
                        &run,
                        cx,
                        cy,
                        12.2,
                        if bold { Weight::BOLD } else { Weight::NORMAL },
                        true,
                        fg,
                        Some((max_x - cx).max(12.0)),
                    );
                }
                cx += (run.chars().count() as f32) * char_w;
            }

            // Live PTY cursor block on the active cursor row
            if abs_idx == scrollback_len + cur_row {
                let cursor_x = (pad_x + (cur_col as f32) * char_w).min(max_x - 8.0);
                let cursor_col = if self.focus == FocusPane::Terminal {
                    self.theme.accent
                } else {
                    self.theme.text_muted.with_alpha(0.55)
                };
                fill_round_rect(pm, Rect { x: cursor_x, y: cy + 1.0, w: 7.5, h: line_h - 3.0 }, 1.5, cursor_col);
            }
            cy += line_h;
        }
    }

    fn paint_problems_body(&mut self, pm: &mut Pixmap, body: Rect) {
        if self.diagnostics.is_empty() {
            self.draw_text(pm, "✓  No warnings or errors in workspace (.aloft & .java analyzed).", body.x + 8.0, body.y + 12.0, 12.5, Weight::MEDIUM, false, self.theme.run_green, None);
            return;
        }
        let diags = self.diagnostics.clone();
        let row_h = 26.0_f32;
        let mut cy = body.y + 2.0;
        for (i, d) in diags.iter().enumerate() {
            if cy + row_h > body.y + body.h {
                break;
            }
            let rr = Rect { x: body.x, y: cy, w: body.w, h: row_h - 2.0 };
            fill_round_rect(pm, rr, 5.0, if d.severity == Severity::Error { self.theme.error_bg } else { self.theme.warning_bg });
            let (tag, col) = match d.severity {
                Severity::Error => ("ERR", self.theme.error),
                Severity::Warning => ("WARN", self.theme.warning),
                Severity::Info => ("INFO", self.theme.info),
            };
            self.draw_text(pm, tag, rr.x + 8.0, rr.y + 4.5, 10.5, Weight::BOLD, true, col, None);
            self.draw_text(pm, &format!("[{}] {}", d.code, d.message), rr.x + 54.0, rr.y + 4.0, 12.0, Weight::NORMAL, false, self.theme.text_primary, Some((rr.w - 270.0).max(120.0)));
            let file_short = Path::new(&d.display_file)
                .file_name()
                .and_then(|s| s.to_str())
                .unwrap_or(&d.display_file);
            let loc = format!("{file_short}:{}:{}", d.line, d.col);
            self.draw_text(pm, &loc, rr.x + rr.w - 205.0, rr.y + 4.5, 11.2, Weight::NORMAL, true, self.theme.text_muted, None);
            self.hit_zones.push(HitZone { rect: rr, action: HitAction::JumpDiagnostic(i) });
            cy += row_h;
        }
    }

    fn paint_run_output_body(&mut self, pm: &mut Pixmap, body: Rect) {
        let line_h = 19.0_f32;
        let max_lines = (body.h / line_h).floor() as usize;
        let start = self.devices.run_logs.len().saturating_sub(max_lines);
        let logs = self.devices.run_logs[start..].to_vec();
        let mut cy = body.y + 2.0;
        for l in logs {
            let col = match l.kind {
                RunLogKind::Info => self.theme.text_secondary,
                RunLogKind::Success => self.theme.run_green,
                RunLogKind::Warning => self.theme.warning,
                RunLogKind::Error => self.theme.error,
            };
            self.draw_text(pm, &l.text, body.x + 4.0, cy, 12.2, Weight::NORMAL, true, col, Some(body.w - 8.0));
            cy += line_h;
        }
    }

    fn paint_ai_assistant_body(&mut self, pm: &mut Pixmap, body: Rect) {
        self.hit_zones.push(HitZone { rect: body, action: HitAction::Focus(FocusPane::AiInput) });

        // Quick-action chips row
        let chips = [
            ("Explain File", "explain active file"),
            ("Fix Problems", "fix errors and warnings"),
            ("New Component", "generate new component"),
            ("Java StyleModule", "generate java style module"),
        ];
        let mut cx = body.x;
        for (lbl, prompt) in chips {
            let cw = lbl.len() as f32 * 6.8 + 18.0;
            if cx + cw > body.x + body.w {
                break;
            }
            let cr = Rect { x: cx, y: body.y, w: cw, h: 22.0 };
            fill_round_rect(pm, cr, 11.0, self.theme.surface_elevated);
            stroke_round_rect(pm, cr, 11.0, 1.0, self.theme.border);
            self.draw_text(pm, lbl, cr.x + 9.0, cr.y + 3.5, 11.0, Weight::MEDIUM, false, self.theme.syn_aloft_directive, None);
            self.hit_zones.push(HitZone { rect: cr, action: HitAction::AiQuickPrompt(prompt) });
            cx += cw + 6.0;
        }

        // Chat transcript (multi-line wrapped cleanly!)
        let inp_h = 28.0_f32;
        let msg_area_y = body.y + 30.0;
        let msg_area_h = (body.h - 30.0 - inp_h - 8.0).max(20.0);
        let msgs = self.assistant.messages.clone();
        let mut cy = msg_area_y;
        let start = msgs.len().saturating_sub(4);
        for m in &msgs[start..] {
            if cy > msg_area_y + msg_area_h - 18.0 {
                break;
            }
            let prefix = if m.role == ChatRole::User { "You:" } else { "✦ AI:" };
            let col = if m.role == ChatRole::User { self.theme.accent } else { self.theme.syn_aloft_directive };
            self.draw_text(pm, prefix, body.x + 4.0, cy, 12.0, Weight::BOLD, false, col, None);
            let used_h = self.draw_text_wrapped(
                pm,
                &m.text,
                body.x + 48.0,
                cy,
                12.0,
                Weight::NORMAL,
                false,
                self.theme.text_primary,
                (body.w - 56.0).max(120.0),
                (msg_area_y + msg_area_h - cy).max(18.0),
            );
            cy += used_h + 6.0;
        }

        // AI prompt box
        let inp_r = Rect { x: body.x, y: body.y + body.h - inp_h, w: body.w, h: inp_h };
        fill_round_rect(pm, inp_r, 6.0, self.theme.editor_bg);
        stroke_round_rect(pm, inp_r, 6.0, 1.0, if self.focus == FocusPane::AiInput { self.theme.syn_aloft_directive } else { self.theme.border_subtle });
        let prompt_display = if self.assistant.input.is_empty() {
            if self.focus == FocusPane::AiInput {
                "Ask Aloft AI about .aloft, Java plugins, or diagnostics...▏".to_string()
            } else {
                "Ask Aloft AI about .aloft, Java plugins, or diagnostics... (Press Enter)".to_string()
            }
        } else if self.focus == FocusPane::AiInput {
            format!("{}▏", self.assistant.input)
        } else {
            self.assistant.input.clone()
        };
        let pcol = if self.assistant.input.is_empty() { self.theme.text_muted } else { self.theme.text_primary };
        self.draw_text(pm, &prompt_display, inp_r.x + 10.0, inp_r.y + 6.0, 12.2, Weight::NORMAL, false, pcol, Some(inp_r.w - 20.0));
    }

    fn paint_right_simulator(&mut self, pm: &mut Pixmap, r: Rect) {
        fill_round_rect(pm, r, 10.0, self.theme.island_bg);
        stroke_round_rect(pm, r, 10.0, 1.0, self.theme.border);

        // Top mode bar: Web | iOS | Android | Devices + Theme toggle + Reload
        let bar_h = 36.0_f32;
        fill_rect(pm, Rect { x: r.x + 1.0, y: r.y + bar_h, w: r.w - 2.0, h: 1.0 }, self.theme.border_subtle);

        let modes = [
            (SimulatorMode::WebDesktop, "Web"),
            (SimulatorMode::MobileIos, "iOS"),
            (SimulatorMode::MobileAndroid, "Android"),
            (SimulatorMode::DevicesPanel, "Devices"),
        ];
        let mut mx = r.x + 10.0;
        for (m, lbl) in modes {
            let mw = lbl.len() as f32 * 7.6 + 20.0;
            let mr = Rect { x: mx, y: r.y + 6.0, w: mw, h: 24.0 };
            let act = self.simulator.mode == m;
            fill_round_rect(pm, mr, 6.0, if act { self.theme.accent_soft } else { self.theme.surface_elevated });
            stroke_round_rect(pm, mr, 6.0, 1.0, if act { self.theme.accent } else { self.theme.border_subtle });
            self.draw_text(pm, lbl, mr.x + 10.0, mr.y + 4.5, 11.8, Weight::SEMIBOLD, false, if act { self.theme.accent } else { self.theme.text_secondary }, None);
            self.hit_zones.push(HitZone { rect: mr, action: HitAction::SetSimMode(m) });
            mx += mw + 5.0;
        }

        // DevTools drawer toggle pill
        let dt_w = 56.0_f32;
        let dt_r = Rect { x: r.x + r.w - 64.0 - dt_w - 5.0, y: r.y + 6.0, w: dt_w, h: 24.0 };
        fill_round_rect(pm, dt_r, 6.0, if self.show_devtools { self.theme.accent_soft } else { self.theme.surface_elevated });
        stroke_round_rect(pm, dt_r, 6.0, 1.0, if self.show_devtools { self.theme.accent } else { self.theme.border_subtle });
        self.draw_text(pm, "Tools", dt_r.x + 11.0, dt_r.y + 4.5, 11.2, Weight::SEMIBOLD, false, if self.show_devtools { self.theme.accent } else { self.theme.text_secondary }, None);
        self.hit_zones.push(HitZone { rect: dt_r, action: HitAction::ToggleDevTools });

        // Preview Light/Dark toggle
        let st_r = Rect { x: r.x + r.w - 64.0, y: r.y + 6.0, w: 26.0, h: 24.0 };
        fill_round_rect(pm, st_r, 6.0, self.theme.surface_elevated);
        self.draw_text(pm, if self.simulator.dark_preview { "☾" } else { "☀" }, st_r.x + 7.0, st_r.y + 4.0, 12.5, Weight::NORMAL, false, self.theme.text_primary, None);
        self.hit_zones.push(HitZone { rect: st_r, action: HitAction::ToggleSimTheme });

        let rl_r = Rect { x: r.x + r.w - 34.0, y: r.y + 6.0, w: 24.0, h: 24.0 };
        fill_round_rect(pm, rl_r, 6.0, self.theme.surface_elevated);
        self.draw_text(pm, "↻", rl_r.x + 6.5, rl_r.y + 3.5, 13.0, Weight::BOLD, false, self.theme.info, None);
        self.hit_zones.push(HitZone { rect: rl_r, action: HitAction::ReloadSimulator });

        let area = Rect { x: r.x + 10.0, y: r.y + bar_h + 10.0, w: r.w - 20.0, h: r.h - bar_h - 20.0 };

        if self.simulator.mode == SimulatorMode::DevicesPanel {
            self.paint_devices_panel(pm, area);
            return;
        }

        // Route strip + URL bar
        let url_h = 30.0_f32;
        let url_r = Rect { x: area.x, y: area.y, w: area.w, h: url_h };
        fill_round_rect(pm, url_r, 7.0, self.theme.editor_bg);
        stroke_round_rect(pm, url_r, 7.0, 1.0, self.theme.border_subtle);

        let mut rx = url_r.x + 6.0;
        let routes = self.simulator.available_routes.clone();
        for rt in routes {
            let rw = (rt.len() as f32 * 7.2 + 16.0).max(34.0);
            let rr = Rect { x: rx, y: url_r.y + 4.0, w: rw, h: 22.0 };
            let act = self.simulator.route == rt;
            fill_round_rect(pm, rr, 5.0, if act { self.theme.accent } else { self.theme.surface_elevated });
            self.draw_text(pm, &rt, rr.x + 8.0, rr.y + 3.5, 11.2, Weight::SEMIBOLD, true, if act { Rgba::WHITE } else { self.theme.text_secondary }, None);
            self.hit_zones.push(HitZone { rect: rr, action: HitAction::SimNavigate(rt) });
            rx += rw + 4.0;
        }
        let dir_badge = if self.simulator.rtl_mode { " [RTL]" } else { "" };
        let full_url = format!("localhost:8080{}{}", self.simulator.route, dir_badge);
        self.draw_text(pm, &full_url, rx + 8.0, url_r.y + 7.5, 11.2, Weight::NORMAL, true, self.theme.text_muted, Some((url_r.x + url_r.w - rx - 14.0).max(40.0)));

        let devtools_h = if self.show_devtools { 176.0_f32 } else { 0.0 };
        let devtools_gap = if self.show_devtools { 8.0_f32 } else { 0.0 };
        let frame_area = Rect {
            x: area.x,
            y: area.y + url_h + 10.0,
            w: area.w,
            h: (area.h - url_h - 10.0 - devtools_h - devtools_gap).max(150.0),
        };

        match self.simulator.mode {
            SimulatorMode::WebDesktop => {
                // Sleek browser frame
                fill_round_rect(pm, frame_area, 9.0, self.theme.editor_bg);
                stroke_round_rect(pm, frame_area, 9.0, 1.0, self.theme.border);
                let chrome_h = 24.0_f32;
                fill_round_rect(pm, Rect { x: frame_area.x + 1.0, y: frame_area.y + 1.0, w: frame_area.w - 2.0, h: chrome_h }, 8.0, self.theme.surface_elevated);
                for (i, hex) in ["#ff5f57", "#febc2e", "#28c840"].iter().enumerate() {
                    fill_round_rect(pm, Rect { x: frame_area.x + 10.0 + (i as f32) * 14.0, y: frame_area.y + 8.0, w: 9.0, h: 9.0 }, 4.5, Rgba::parse(hex, Rgba::WHITE));
                }
                self.draw_text(pm, "In-App Web Preview (Aloft OS UI)", frame_area.x + 62.0, frame_area.y + 5.0, 11.0, Weight::MEDIUM, false, self.theme.text_muted, Some(frame_area.w - 72.0));

                let canvas = Rect {
                    x: frame_area.x + 1.0,
                    y: frame_area.y + chrome_h,
                    w: (frame_area.w - 2.0).max(120.0),
                    h: (frame_area.h - chrome_h - 1.0).max(120.0),
                };
                self.sim_canvas_rect = canvas;
                self.hit_zones.push(HitZone { rect: canvas, action: HitAction::SimCanvasClick(canvas) });
                let sim_pm = self.simulator.ensure_rendered(canvas.w as u32, canvas.h as u32);
                pm.draw_pixmap(canvas.x as i32, canvas.y as i32, sim_pm.as_ref(), &PixmapPaint::default(), Transform::identity(), None);
            }
            SimulatorMode::MobileIos | SimulatorMode::MobileAndroid => {
                let is_ios = self.simulator.mode == SimulatorMode::MobileIos;
                let bezel_w = (frame_area.w - 18.0).min(340.0).max(240.0);
                let bezel_h = (frame_area.h - 12.0).min(710.0).max(320.0);
                let bx = frame_area.x + (frame_area.w - bezel_w) * 0.5;
                let by = frame_area.y + (frame_area.h - bezel_h) * 0.5;
                let bezel = Rect { x: bx, y: by, w: bezel_w, h: bezel_h };

                // Titanium phone outer chassis
                fill_round_rect(pm, bezel, 32.0, Rgba::parse("#0d0e11", Rgba::BLACK));
                stroke_round_rect(pm, bezel, 32.0, 2.5, Rgba::parse("#434852", Rgba::WHITE));

                // Status bar inside bezel
                let screen_x = bx + 10.0;
                let screen_y = by + 34.0;
                let screen_w = (bezel_w - 20.0).max(160.0);
                let screen_h = (bezel_h - 56.0).max(200.0);
                self.draw_text(pm, "9:41", bx + 24.0, by + 11.0, 11.0, Weight::BOLD, false, Rgba::WHITE, None);
                if is_ios {
                    fill_round_rect(pm, Rect { x: bx + bezel_w * 0.5 - 36.0, y: by + 10.0, w: 72.0, h: 16.0 }, 8.0, Rgba::BLACK);
                    self.draw_text(pm, "5G 100%", bx + bezel_w - 64.0, by + 11.0, 10.5, Weight::MEDIUM, false, Rgba::WHITE, None);
                } else {
                    fill_round_rect(pm, Rect { x: bx + bezel_w * 0.5 - 5.0, y: by + 12.0, w: 10.0, h: 10.0 }, 5.0, Rgba::parse("#1c1d21", Rgba::BLACK));
                    self.draw_text(pm, "Android · 5G", bx + bezel_w - 86.0, by + 11.0, 10.5, Weight::MEDIUM, false, Rgba::WHITE, None);
                }

                let canvas = Rect { x: screen_x, y: screen_y, w: screen_w, h: screen_h };
                self.sim_canvas_rect = canvas;
                self.hit_zones.push(HitZone { rect: canvas, action: HitAction::SimCanvasClick(canvas) });
                let sim_pm = self.simulator.ensure_rendered(screen_w as u32, screen_h as u32);
                pm.draw_pixmap(screen_x as i32, screen_y as i32, sim_pm.as_ref(), &PixmapPaint::default(), Transform::identity(), None);

                // Home gesture indicator pill
                fill_round_rect(pm, Rect { x: bx + bezel_w * 0.5 - 48.0, y: by + bezel_h - 13.0, w: 96.0, h: 4.0 }, 2.0, Rgba::parse("#8a909e", Rgba::WHITE));
            }
            SimulatorMode::DevicesPanel => {}
        }

        if self.show_devtools {
            let drawer = Rect {
                x: area.x,
                y: frame_area.y + frame_area.h + devtools_gap,
                w: area.w,
                h: devtools_h,
            };
            self.paint_devtools_drawer(pm, drawer);
        }
    }

    fn paint_devtools_drawer(&mut self, pm: &mut Pixmap, r: Rect) {
        fill_round_rect(pm, r, 8.0, self.theme.surface_elevated);
        stroke_round_rect(pm, r, 8.0, 1.0, self.theme.border);

        // Row 1: Header + RTL/LTR toggle + Clear Mocks
        let cap_count = self.simulator.capability_count();
        let hdr = format!("DevTools & Capabilities ({cap_count})");
        self.draw_text(pm, &hdr, r.x + 10.0, r.y + 7.0, 11.6, Weight::BOLD, false, self.theme.text_primary, Some(r.w - 145.0));

        let rtl_r = Rect { x: r.x + r.w - 134.0, y: r.y + 5.0, w: 62.0, h: 22.0 };
        fill_round_rect(pm, rtl_r, 5.0, if self.simulator.rtl_mode { self.theme.accent } else { self.theme.editor_bg });
        stroke_round_rect(pm, rtl_r, 5.0, 1.0, if self.simulator.rtl_mode { self.theme.accent } else { self.theme.border_subtle });
        self.draw_text(
            pm,
            if self.simulator.rtl_mode { "RTL ON" } else { "LTR" },
            rtl_r.x + 11.0,
            rtl_r.y + 4.0,
            10.8,
            Weight::SEMIBOLD,
            true,
            if self.simulator.rtl_mode { Rgba::WHITE } else { self.theme.text_secondary },
            None,
        );
        self.hit_zones.push(HitZone { rect: rtl_r, action: HitAction::ToggleRtl });

        let clr_r = Rect { x: r.x + r.w - 66.0, y: r.y + 5.0, w: 58.0, h: 22.0 };
        fill_round_rect(pm, clr_r, 5.0, self.theme.editor_bg);
        stroke_round_rect(pm, clr_r, 5.0, 1.0, self.theme.border_subtle);
        self.draw_text(pm, "Reset", clr_r.x + 12.0, clr_r.y + 4.0, 10.8, Weight::MEDIUM, false, self.theme.text_secondary, None);
        self.hit_zones.push(HitZone { rect: clr_r, action: HitAction::ClearMocks });

        // Row 2: Deep Link simulator input + Trigger button
        let dl_y = r.y + 34.0;
        let btn_w = 64.0_f32;
        let inp_r = Rect { x: r.x + 10.0, y: dl_y, w: (r.w - 26.0 - btn_w).max(100.0), h: 26.0 };
        fill_round_rect(pm, inp_r, 6.0, self.theme.editor_bg);
        stroke_round_rect(pm, inp_r, 6.0, 1.0, if self.focus == FocusPane::DevToolsDeepLink { self.theme.accent } else { self.theme.border_subtle });
        let dl_txt = if self.focus == FocusPane::DevToolsDeepLink {
            format!("{}▏", self.simulator.deep_link_input)
        } else {
            self.simulator.deep_link_input.clone()
        };
        self.draw_text(pm, &dl_txt, inp_r.x + 8.0, inp_r.y + 5.0, 11.2, Weight::NORMAL, true, self.theme.text_primary, Some(inp_r.w - 14.0));
        self.hit_zones.push(HitZone { rect: inp_r, action: HitAction::Focus(FocusPane::DevToolsDeepLink) });

        let go_r = Rect { x: inp_r.x + inp_r.w + 6.0, y: dl_y, w: btn_w, h: 26.0 };
        fill_round_rect(pm, go_r, 6.0, self.theme.accent);
        self.draw_text(pm, "Link ↗", go_r.x + 11.0, go_r.y + 5.5, 11.0, Weight::SEMIBOLD, false, Rgba::WHITE, None);
        self.hit_zones.push(HitZone { rect: go_r, action: HitAction::TriggerDeepLink });

        // Row 3: Hardware mock presets
        let mock_y = dl_y + 34.0;
        self.draw_text(pm, "Mock Capabilities:", r.x + 10.0, mock_y, 10.6, Weight::SEMIBOLD, false, self.theme.text_muted, None);
        let presets = [
            ("gps", "geolocation", "GPS: SF"),
            ("camera", "camera", "Camera"),
            ("ble", "bluetooth", "BLE Scan"),
            ("bio_pass", "biometrics", "Bio ✓"),
            ("bio_fail", "biometrics", "Bio ✗"),
        ];
        let mut px = r.x + 10.0;
        let py = mock_y + 18.0;
        for (id, cap_key, label) in presets {
            let pw = (label.len() as f32 * 6.8 + 16.0).max(52.0);
            if px + pw > r.x + r.w - 8.0 {
                break;
            }
            let pr = Rect { x: px, y: py, w: pw, h: 24.0 };
            let is_active = self.simulator.active_mocks.contains_key(cap_key);
            fill_round_rect(pm, pr, 5.0, if is_active { self.theme.accent_soft } else { self.theme.editor_bg });
            stroke_round_rect(pm, pr, 5.0, 1.0, if is_active { self.theme.run_green } else { self.theme.border_subtle });
            self.draw_text(pm, label, pr.x + 8.0, pr.y + 4.5, 10.8, Weight::SEMIBOLD, false, if is_active { self.theme.run_green } else { self.theme.text_secondary }, None);
            self.hit_zones.push(HitZone { rect: pr, action: HitAction::ApplyMockPreset(id) });
            px += pw + 5.0;
        }

        // Row 4: Active mocks & Deep link status readout
        let status_y = py + 32.0;
        let mocks_line = if self.simulator.active_mocks.is_empty() {
            format!("Mocks: none  ·  {}", self.simulator.last_deep_link_status)
        } else {
            let vals: Vec<String> = self.simulator.active_mocks.values().cloned().collect();
            format!("Active mocks: {}", vals.join(" | "))
        };
        self.draw_text(pm, &mocks_line, r.x + 10.0, status_y, 10.8, Weight::NORMAL, true, self.theme.info, Some(r.w - 20.0));
        let dev_state = if self.simulator.dev_server_online { "Dev server: online (127.0.0.1:8181)" } else { "Local sandbox runtime (aloft-runtime)" };
        self.draw_text(pm, dev_state, r.x + 10.0, status_y + 18.0, 10.4, Weight::NORMAL, false, self.theme.text_muted, Some(r.w - 20.0));
    }

    fn paint_devices_panel(&mut self, pm: &mut Pixmap, area: Rect) {
        self.draw_text(pm, "Run Targets, Simulators & Physical Devices", area.x + 2.0, area.y + 4.0, 13.0, Weight::BOLD, false, self.theme.text_primary, Some(area.w - 90.0));
        let ref_r = Rect { x: area.x + area.w - 82.0, y: area.y, w: 82.0, h: 26.0 };
        fill_round_rect(pm, ref_r, 6.0, self.theme.surface_elevated);
        stroke_round_rect(pm, ref_r, 6.0, 1.0, self.theme.border);
        self.draw_text(pm, "↻ Scan", ref_r.x + 16.0, ref_r.y + 5.0, 11.8, Weight::SEMIBOLD, false, self.theme.info, None);
        self.hit_zones.push(HitZone { rect: ref_r, action: HitAction::RefreshDevices });

        let targets = self.devices.targets.clone();
        let sel = self.devices.selected;
        let mut cy = area.y + 38.0;
        for (i, t) in targets.iter().enumerate() {
            let row_h = 58.0_f32;
            if cy + row_h > area.y + area.h {
                break;
            }
            let rr = Rect { x: area.x, y: cy, w: area.w, h: row_h - 6.0 };
            let active = i == sel;
            fill_round_rect(pm, rr, 8.0, if active { self.theme.accent_soft } else { self.theme.surface_elevated });
            stroke_round_rect(pm, rr, 8.0, 1.0, if active { self.theme.accent } else { self.theme.border_subtle });
            let dot = if t.connected { self.theme.run_green } else { self.theme.warning };
            fill_round_rect(pm, Rect { x: rr.x + 12.0, y: rr.y + 16.0, w: 8.0, h: 8.0 }, 4.0, dot);
            self.draw_text(pm, &t.name, rr.x + 28.0, rr.y + 9.0, 12.5, Weight::SEMIBOLD, false, self.theme.text_primary, Some(rr.w - 40.0));
            self.draw_text(pm, &t.detail, rr.x + 28.0, rr.y + 28.0, 11.2, Weight::NORMAL, false, self.theme.text_muted, Some(rr.w - 40.0));
            self.hit_zones.push(HitZone { rect: rr, action: HitAction::SelectDevice(i) });
            cy += row_h;
        }
    }

    fn paint_status_bar(&mut self, pm: &mut Pixmap, r: Rect) {
        fill_rect(pm, r, self.theme.status_bar_bg);
        fill_rect(pm, Rect { x: r.x, y: r.y, w: r.w, h: 1.0 }, self.theme.border);

        let (errs, warns) = count_severities(&self.diagnostics);
        let err_r = Rect { x: 10.0, y: r.y + 3.0, w: 145.0, h: 20.0 };
        let status_col = if errs > 0 { self.theme.error } else if warns > 0 { self.theme.warning } else { self.theme.run_green };
        self.draw_text(pm, &format!("⊗ {errs}  ⚠ {warns}  Problems"), err_r.x + 4.0, err_r.y + 2.0, 11.5, Weight::MEDIUM, false, status_col, None);
        self.hit_zones.push(HitZone { rect: err_r, action: HitAction::SelectBottomTab(BottomTab::Problems) });

        let target_lbl = format!("Target: {}   ·   LSP: {}", self.devices.active_target().name, self.lsp.server_status());
        self.draw_text(pm, &target_lbl, 175.0, r.y + 5.0, 11.2, Weight::NORMAL, false, self.theme.text_secondary, Some(520.0));

        let (ln, col, lang_str) = self
            .editor
            .active_tab()
            .map(|t| (t.cursor_line + 1, t.cursor_col + 1, t.language.display_name()))
            .unwrap_or((1, 1, "Plain Text"));
        let right_txt = format!("Ln {ln}, Col {col}   ·   UTF-8   ·   {lang_str}   ·   Aloft OS UI 1.0");
        self.draw_text(pm, &right_txt, (r.w - 390.0).max(480.0), r.y + 5.0, 11.5, Weight::NORMAL, false, self.theme.text_muted, Some(380.0));
    }

    pub fn on_pointer_down(&mut self, x: f32, y: f32) {
        // Check hit zones from front-most to back-most
        let action = self
            .hit_zones
            .iter()
            .rev()
            .find(|hz| hz.rect.contains(x, y))
            .map(|hz| hz.action.clone());

        let Some(act) = action else { return; };
        match act {
            HitAction::ToggleTheme => self.theme.toggle(),
            HitAction::ToggleLeftPane => self.show_left = !self.show_left,
            HitAction::ToggleRightPane => self.show_right = !self.show_right,
            HitAction::ToggleBottomPane => self.show_bottom = !self.show_bottom,
            HitAction::RunActiveTarget => {
                self.reload_simulator();
                self.devices.trigger_run(&self.navigator.root);
                self.bottom_tab = BottomTab::RunOutput;
                self.show_bottom = true;
            }
            HitAction::StartDevServer => {
                self.bottom_tab = BottomTab::Terminal;
                self.show_bottom = true;
                self.terminal.active_tab_mut().run_command_line("aloft dev --port 8181");
                self.devices.log(RunLogKind::Info, "[Dev Server] Launched 'aloft dev --port 8181' with live HMR.");
            }
            HitAction::OpenQuickOpen => self.open_quick_open(),
            HitAction::QuickOpenSelect(idx) => {
                if let Some((_, path)) = self.quick_open_matches.get(idx).cloned() {
                    self.close_quick_open();
                    if self.editor.open_file(&path, &self.navigator.root).is_ok() {
                        self.focus = FocusPane::Editor;
                        self.recompute_diagnostics();
                        self.reload_simulator();
                    }
                }
            }
            HitAction::StopActiveTarget => self.devices.trigger_stop(),
            HitAction::ReloadSimulator => {
                self.recompute_diagnostics();
                self.reload_simulator();
                self.devices.log(RunLogKind::Success, "[Hot Reload] Re-parsed active .aloft component into live simulator.");
            }
            HitAction::CycleTarget => {
                self.devices.cycle_target();
                match self.devices.active_target().kind {
                    TargetKind::InAppWeb => self.simulator.mode = SimulatorMode::WebDesktop,
                    TargetKind::InAppMobileIos => self.simulator.mode = SimulatorMode::MobileIos,
                    TargetKind::InAppMobileAndroid => self.simulator.mode = SimulatorMode::MobileAndroid,
                    _ => self.simulator.mode = SimulatorMode::DevicesPanel,
                }
            }
            HitAction::OpenFile(path) => {
                if self.editor.open_file(&path, &self.navigator.root).is_ok() {
                    self.focus = FocusPane::Editor;
                    self.recompute_diagnostics();
                    self.reload_simulator();
                }
            }
            HitAction::ToggleDir(dir) => self.navigator.toggle_dir(&dir),
            HitAction::SelectEditorTab(i) => {
                if i < self.editor.tabs.len() {
                    self.editor.active = i;
                    self.focus = FocusPane::Editor;
                    self.reload_simulator();
                }
            }
            HitAction::CloseEditorTab(i) => self.editor.close_tab(i),
            HitAction::SelectBottomTab(t) => {
                self.bottom_tab = t;
                self.show_bottom = true;
                self.focus = match t {
                    BottomTab::Terminal => FocusPane::Terminal,
                    BottomTab::AiAssistant => FocusPane::AiInput,
                    _ => FocusPane::Editor,
                };
            }
            HitAction::SelectTerminalTab(i) => {
                self.terminal.active = i;
                self.focus = FocusPane::Terminal;
            }
            HitAction::AddTerminalTab => {
                self.terminal.add_tab();
                self.focus = FocusPane::Terminal;
            }
            HitAction::CloseTerminalTab(i) => self.terminal.close_tab(i),
            HitAction::JumpDiagnostic(i) => {
                if let Some(d) = self.diagnostics.get(i).cloned() {
                    if self.editor.open_file(&d.file, &self.navigator.root).is_ok() {
                        if let Some(tab) = self.editor.active_tab_mut() {
                            tab.goto_line(d.line);
                        }
                        self.focus = FocusPane::Editor;
                    }
                }
            }
            HitAction::ClearRunLogs => self.devices.clear_logs(),
            HitAction::AiQuickPrompt(p) => {
                let active = self.editor.active_tab().cloned();
                self.assistant.submit_prompt(p, active.as_ref(), &self.diagnostics);
                self.focus = FocusPane::AiInput;
            }
            HitAction::SetSimMode(m) => {
                self.simulator.mode = m;
                self.simulator.invalidate();
                match m {
                    SimulatorMode::WebDesktop => self.devices.select_by_kind(TargetKind::InAppWeb),
                    SimulatorMode::MobileIos => self.devices.select_by_kind(TargetKind::InAppMobileIos),
                    SimulatorMode::MobileAndroid => self.devices.select_by_kind(TargetKind::InAppMobileAndroid),
                    SimulatorMode::DevicesPanel => {}
                }
            }
            HitAction::SimNavigate(rt) => self.simulator.navigate(&rt),
            HitAction::ToggleSimTheme => self.simulator.toggle_theme(),
            HitAction::ToggleDevTools => {
                self.show_devtools = !self.show_devtools;
                self.simulator.invalidate();
            }
            HitAction::ToggleRtl => {
                self.simulator.toggle_rtl();
                self.devices.log(
                    RunLogKind::Info,
                    format!("[DevTools] Preview direction -> {}", if self.simulator.rtl_mode { "RTL (ar)" } else { "LTR (en)" }),
                );
            }
            HitAction::TriggerDeepLink => {
                let url = self.simulator.deep_link_input.clone();
                let res = self.simulator.trigger_deep_link(&url);
                self.devices.log(RunLogKind::Info, format!("[DeepLink] {url} -> {res}"));
            }
            HitAction::ApplyMockPreset(preset) => {
                let msg = self.simulator.apply_mock_preset(preset);
                self.devices.log(RunLogKind::Success, format!("[DevTools] {msg}"));
            }
            HitAction::ClearMocks => {
                self.simulator.clear_mocks();
                self.devices.log(RunLogKind::Info, "[DevTools] Cleared all mocked capabilities.");
            }
            HitAction::RefreshDevices => self.devices.discover_targets(),
            HitAction::SelectDevice(i) => {
                if i < self.devices.targets.len() {
                    self.devices.selected = i;
                    match self.devices.targets[i].kind {
                        TargetKind::InAppWeb => self.simulator.mode = SimulatorMode::WebDesktop,
                        TargetKind::InAppMobileIos => self.simulator.mode = SimulatorMode::MobileIos,
                        TargetKind::InAppMobileAndroid => self.simulator.mode = SimulatorMode::MobileAndroid,
                        _ => {}
                    }
                    self.devices.trigger_run(&self.navigator.root);
                }
            }
            HitAction::Focus(fp) => self.focus = fp,
            HitAction::ClickEditorLine(lidx, _) => {
                self.focus = FocusPane::Editor;
                self.lsp.popup.close();
                self.lsp.hover = None;
                let col = ((x - (self.editor_body_rect.x + 64.0)).max(0.0) / 7.95).round() as usize;
                if let Some(tab) = self.editor.active_tab_mut() {
                    tab.cursor_line = lidx.min(tab.lines.len().saturating_sub(1));
                    tab.cursor_col = col.min(tab.current_line_len());
                }
            }
            HitAction::AcceptCompletion(idx) => {
                self.lsp.popup.selected = idx;
                self.accept_selected_completion();
            }
            HitAction::SimCanvasClick(canvas) => {
                self.focus = FocusPane::Simulator;
                self.simulator.on_click(x - canvas.x, y - canvas.y);
            }
        }
    }

    pub fn trigger_autocomplete(&mut self, explicit: bool) {
        if let Some(tab) = self.editor.active_tab() {
            self.lsp.trigger_autocomplete(tab, explicit);
        }
    }

    pub fn accept_selected_completion(&mut self) -> bool {
        if !self.lsp.popup.visible {
            return false;
        }
        let start_col = self.lsp.popup.start_col;
        let Some(item) = self.lsp.popup.selected_item().cloned() else {
            self.lsp.popup.close();
            return false;
        };
        if let Some(tab) = self.editor.active_tab_mut() {
            tab.apply_completion(start_col, &item.insert_text);
        }
        self.lsp.popup.close();
        self.recompute_diagnostics();
        true
    }

    pub fn toggle_hover_info(&mut self) {
        if self.lsp.hover.is_some() {
            self.lsp.hover = None;
        } else if let Some(tab) = self.editor.active_tab() {
            self.lsp.hover = self.lsp.hover_at(tab);
        }
    }

    pub fn goto_definition(&mut self) {
        let loc = self.editor.active_tab().and_then(|t| self.lsp.goto_definition(t));
        if let Some(sym) = loc {
            if self.editor.open_file(&sym.file, &self.navigator.root).is_ok() {
                if let Some(tab) = self.editor.active_tab_mut() {
                    tab.goto_line(sym.line);
                }
                self.focus = FocusPane::Editor;
                self.lsp.popup.close();
            }
        }
    }

    pub fn on_escape(&mut self) {
        if self.quick_open_visible {
            self.close_quick_open();
            return;
        }
        self.lsp.popup.close();
        self.lsp.hover = None;
        if self.focus == FocusPane::Terminal {
            self.terminal.active_tab_mut().write_bytes(&[0x1b]);
        }
    }

    pub fn on_tab_key(&mut self) {
        match self.focus {
            FocusPane::Editor => {
                if !self.accept_selected_completion() {
                    self.on_text_input("\t");
                }
            }
            FocusPane::Terminal => {
                self.terminal.active_tab_mut().write_bytes(b"\t");
            }
            _ => {}
        }
    }

    pub fn on_ctrl_key(&mut self, ch: &str) -> bool {
        if ch == "p" {
            if self.quick_open_visible {
                self.close_quick_open();
            } else {
                self.open_quick_open();
            }
            return true;
        }
        if self.focus == FocusPane::Terminal {
            match ch {
                "c" => { self.terminal.active_tab_mut().write_bytes(&[0x03]); return true; }
                "d" => { self.terminal.active_tab_mut().write_bytes(&[0x04]); return true; }
                "l" => { self.terminal.active_tab_mut().write_bytes(&[0x0c]); return true; }
                _ => {}
            }
        }
        false
    }

    pub fn on_scroll(&mut self, x: f32, y: f32, delta_y: f32) {
        if self.sim_canvas_rect.contains(x, y) {
            self.simulator.on_scroll(delta_y);
        } else if self.editor_body_rect.contains(x, y) {
            if let Some(tab) = self.editor.active_tab_mut() {
                let max_s = (tab.lines.len() as f32 * 21.0 - self.editor_body_rect.h + 40.0).max(0.0);
                tab.scroll_y = (tab.scroll_y - delta_y).clamp(0.0, max_s);
            }
        } else if self.left_body_rect.contains(x, y) {
            let max_s = (self.navigator.rows.len() as f32 * 26.0 - self.left_body_rect.h + 24.0).max(0.0);
            self.navigator.scroll_y = (self.navigator.scroll_y - delta_y).clamp(0.0, max_s);
        }
    }

    pub fn on_text_input(&mut self, text: &str) {
        match self.focus {
            FocusPane::QuickOpen => {
                self.quick_open_query.push_str(text);
                self.refresh_quick_open_matches();
            }
            FocusPane::Editor => {
                if let Some(tab) = self.editor.active_tab_mut() {
                    tab.insert_str(text);
                }
                self.lsp.hover = None;
                self.trigger_autocomplete(false);
                self.recompute_diagnostics();
            }
            FocusPane::Terminal => {
                self.terminal.active_tab_mut().write_str(text);
            }
            FocusPane::AiInput => {
                self.assistant.input.push_str(text);
            }
            FocusPane::DevToolsDeepLink => {
                self.simulator.deep_link_input.push_str(text);
            }
            _ => {}
        }
    }

    pub fn on_enter(&mut self) {
        match self.focus {
            FocusPane::QuickOpen => {
                if let Some((_, path)) = self.quick_open_matches.get(self.quick_open_selected).cloned() {
                    self.close_quick_open();
                    if self.editor.open_file(&path, &self.navigator.root).is_ok() {
                        self.focus = FocusPane::Editor;
                        self.recompute_diagnostics();
                        self.reload_simulator();
                    }
                } else {
                    self.close_quick_open();
                }
            }
            FocusPane::Editor => {
                if self.accept_selected_completion() {
                    return;
                }
                if let Some(tab) = self.editor.active_tab_mut() {
                    tab.insert_newline();
                }
                self.recompute_diagnostics();
            }
            FocusPane::Terminal => {
                self.terminal.active_tab_mut().write_bytes(b"\r");
            }
            FocusPane::AiInput => {
                let prompt = self.assistant.input.clone();
                let active = self.editor.active_tab().cloned();
                self.assistant.submit_prompt(&prompt, active.as_ref(), &self.diagnostics);
            }
            FocusPane::DevToolsDeepLink => {
                let url = self.simulator.deep_link_input.clone();
                let res = self.simulator.trigger_deep_link(&url);
                self.devices.log(RunLogKind::Info, format!("[DeepLink] {url} -> {res}"));
            }
            _ => {}
        }
    }

    pub fn on_backspace(&mut self) {
        match self.focus {
            FocusPane::QuickOpen => {
                self.quick_open_query.pop();
                self.refresh_quick_open_matches();
            }
            FocusPane::Editor => {
                if let Some(tab) = self.editor.active_tab_mut() {
                    tab.backspace();
                }
                if self.lsp.popup.visible {
                    self.trigger_autocomplete(false);
                }
                self.recompute_diagnostics();
            }
            FocusPane::Terminal => {
                self.terminal.active_tab_mut().write_bytes(&[0x7f]);
            }
            FocusPane::AiInput => {
                self.assistant.input.pop();
            }
            FocusPane::DevToolsDeepLink => {
                self.simulator.deep_link_input.pop();
            }
            _ => {}
        }
    }

    pub fn on_arrow(&mut self, dir: &str) {
        match self.focus {
            FocusPane::QuickOpen => match dir {
                "up" => {
                    if self.quick_open_selected > 0 {
                        self.quick_open_selected -= 1;
                    }
                }
                "down" => {
                    if self.quick_open_selected + 1 < self.quick_open_matches.len() {
                        self.quick_open_selected += 1;
                    }
                }
                _ => {}
            },
            FocusPane::Editor => {
                if self.lsp.popup.visible {
                    match dir {
                        "up" => { self.lsp.popup.move_up(); return; }
                        "down" => { self.lsp.popup.move_down(); return; }
                        _ => self.lsp.popup.close(),
                    }
                }
                if let Some(tab) = self.editor.active_tab_mut() {
                    match dir {
                        "up" => tab.move_up(),
                        "down" => tab.move_down(),
                        "left" => tab.move_left(),
                        "right" => tab.move_right(),
                        _ => {}
                    }
                }
            }
            FocusPane::Terminal => match dir {
                "up" => self.terminal.active_tab_mut().write_bytes(b"\x1b[A"),
                "down" => self.terminal.active_tab_mut().write_bytes(b"\x1b[B"),
                "right" => self.terminal.active_tab_mut().write_bytes(b"\x1b[C"),
                "left" => self.terminal.active_tab_mut().write_bytes(b"\x1b[D"),
                _ => {}
            },
            _ => {}
        }
    }

    fn draw_text(
        &mut self,
        pm: &mut Pixmap,
        text: &str,
        x: f32,
        y: f32,
        size: f32,
        weight: Weight,
        mono: bool,
        color: Rgba,
        max_w: Option<f32>,
    ) {
        let _ = self.draw_text_wrapped(pm, text, x, y, size, weight, mono, color, max_w.unwrap_or(2000.0), size * 1.45);
    }

    #[allow(clippy::too_many_arguments)]
    fn draw_text_wrapped(
        &mut self,
        pm: &mut Pixmap,
        text: &str,
        x: f32,
        y: f32,
        size: f32,
        weight: Weight,
        mono: bool,
        color: Rgba,
        max_w: f32,
        max_h: f32,
    ) -> f32 {
        if text.is_empty() {
            return 0.0;
        }
        let line_h = size * 1.38;
        let metrics = Metrics::new(size, line_h);
        let mut buf = Buffer::new(&mut self.font_system, metrics);
        buf.set_size(&mut self.font_system, Some(max_w), Some(max_h));
        let mut attrs = Attrs::new().weight(weight);
        attrs = attrs.family(if mono { Family::Monospace } else { Family::SansSerif });
        buf.set_text(&mut self.font_system, text, attrs, Shaping::Advanced);
        buf.shape_until_scroll(&mut self.font_system, false);

        let pw = pm.width() as i32;
        let ph = pm.height() as i32;
        let pixels = pm.pixels_mut();
        let mut run_count = 0usize;

        for run in buf.layout_runs() {
            run_count += 1;
            for glyph in run.glyphs.iter() {
                let physical = glyph.physical((x, y), 1.0);
                let Some(img) = self.swash_cache.get_image(&mut self.font_system, physical.cache_key) else {
                    continue;
                };
                let gx = physical.x + img.placement.left;
                let gy = physical.y + run.line_y as i32 - img.placement.top;
                let iw = img.placement.width as i32;
                let ih = img.placement.height as i32;
                for row in 0..ih {
                    let py = gy + row;
                    if py < 0 || py >= ph {
                        continue;
                    }
                    for col in 0..iw {
                        let px = gx + col;
                        if px < 0 || px >= pw {
                            continue;
                        }
                        let alpha = img.data[(row * iw + col) as usize] as f32 / 255.0;
                        if alpha <= 0.01 {
                            continue;
                        }
                        let a = alpha * (color.a as f32 / 255.0);
                        let idx = (py * pw + px) as usize;
                        let dst = pixels[idx];
                        let inv = 1.0 - a;
                        let r = (color.r as f32 * a + dst.red() as f32 * inv).round().clamp(0.0, 255.0) as u8;
                        let g = (color.g as f32 * a + dst.green() as f32 * inv).round().clamp(0.0, 255.0) as u8;
                        let b = (color.b as f32 * a + dst.blue() as f32 * inv).round().clamp(0.0, 255.0) as u8;
                        if let Some(c) = tiny_skia::PremultipliedColorU8::from_rgba(r, g, b, 255) {
                            pixels[idx] = c;
                        }
                    }
                }
            }
        }
        (run_count.max(1) as f32) * line_h
    }
}

fn fill_rect(pm: &mut Pixmap, r: Rect, color: Rgba) {
    let x = r.x.round();
    let y = r.y.round();
    let w = r.w.round().max(1.0);
    let h = r.h.round().max(1.0);
    if !x.is_finite() || !y.is_finite() || !w.is_finite() || !h.is_finite() {
        return;
    }
    let Some(rect) = tiny_skia::Rect::from_xywh(x, y, w, h) else { return; };
    let mut paint = Paint::default();
    paint.set_color(color.to_skia());
    paint.anti_alias = false;
    pm.fill_rect(rect, &paint, Transform::identity(), None);
}

fn round_rect_path(r: Rect, radius: f32) -> Option<tiny_skia::Path> {
    let w = r.w.max(0.5);
    let h = r.h.max(0.5);
    let rad = radius.min(w * 0.5).min(h * 0.5);
    let x = r.x;
    let y = r.y;
    let k = rad * 0.55228475;
    let mut pb = PathBuilder::new();
    pb.move_to(x + rad, y);
    pb.line_to(x + w - rad, y);
    if rad > 0.0 {
        pb.cubic_to(x + w - rad + k, y, x + w, y + rad - k, x + w, y + rad);
    }
    pb.line_to(x + w, y + h - rad);
    if rad > 0.0 {
        pb.cubic_to(x + w, y + h - rad + k, x + w - rad + k, y + h, x + w - rad, y + h);
    }
    pb.line_to(x + rad, y + h);
    if rad > 0.0 {
        pb.cubic_to(x + rad - k, y + h, x, y + h - rad + k, x, y + h - rad);
    }
    pb.line_to(x, y + rad);
    if rad > 0.0 {
        pb.cubic_to(x, y + rad - k, x + rad - k, y, x + rad, y);
    }
    pb.close();
    pb.finish()
}

fn fill_round_rect(pm: &mut Pixmap, r: Rect, radius: f32, color: Rgba) {
    let Some(path) = round_rect_path(r, radius) else { return; };
    let mut paint = Paint::default();
    paint.set_color(color.to_skia());
    paint.anti_alias = true;
    pm.fill_path(&path, &paint, FillRule::Winding, Transform::identity(), None);
}

fn stroke_round_rect(pm: &mut Pixmap, r: Rect, radius: f32, width: f32, color: Rgba) {
    let Some(path) = round_rect_path(r, radius) else { return; };
    let mut paint = Paint::default();
    paint.set_color(color.to_skia());
    paint.anti_alias = true;
    let stroke = Stroke { width, ..Stroke::default() };
    pm.stroke_path(&path, &paint, &stroke, Transform::identity(), None);
}

fn collect_project_files(root: &Path, dir: &Path, out: &mut Vec<(String, PathBuf)>, depth: usize) {
    if depth > 5 || out.len() >= 250 {
        return;
    }
    let Ok(rd) = std::fs::read_dir(dir) else { return; };
    for entry in rd.flatten() {
        let p = entry.path();
        let name = entry.file_name().to_string_lossy().to_string();
        if name.starts_with('.') || matches!(name.as_str(), "target" | "node_modules" | "dist" | "build") {
            continue;
        }
        if p.is_dir() {
            collect_project_files(root, &p, out, depth + 1);
        } else if p.is_file() {
            let rel = p.strip_prefix(root).unwrap_or(&p).to_string_lossy().replace('\\', "/");
            out.push((rel, p));
        }
    }
}

fn fuzzy_match_score(query: &str, candidate: &str) -> Option<i32> {
    if query.is_empty() {
        return Some(10);
    }
    let cand_lower = candidate.to_ascii_lowercase();
    let file_name = cand_lower.rsplit('/').next().unwrap_or(&cand_lower);
    if file_name == query {
        return Some(1000);
    }
    if file_name.starts_with(query) {
        return Some(750 - file_name.len() as i32);
    }
    if let Some(pos) = file_name.find(query) {
        return Some(500 - pos as i32);
    }
    if let Some(pos) = cand_lower.find(query) {
        return Some(300 - pos as i32);
    }
    // Subsequence fuzzy match
    let mut qi = query.chars().peekable();
    let mut score = 100_i32;
    let mut streak = 0_i32;
    for ch in cand_lower.chars() {
        if qi.peek() == Some(&ch) {
            qi.next();
            streak += 1;
            score += streak * 8;
        } else {
            streak = 0;
        }
    }
    if qi.peek().is_none() {
        Some(score - cand_lower.len() as i32)
    } else {
        None
    }
}

const SAMPLE_JAVA_STYLE_MODULE: &str = r#"package com.inteliense.aloft.plugins;

import io.extendedweb.aloft.lib.DefaultModule;
import io.extendedweb.aloft.lib.ModuleElement;

/**
 * Native Java StyleModule extending Aloft OS UI (Radix Colors v3 + Win11/macOS).
 */
public class CustomStyleModule extends DefaultModule {

    @Override
    protected ModuleElement buttonAloftElement(ModuleElement e) {
        super.buttonAloftElement(e);
        e.addSubclasses("button", "brand", "btn-solid color-accent");
        return e;
    }
}
"#;
