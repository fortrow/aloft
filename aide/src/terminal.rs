//! Full Cross-Platform Interactive PTY Shell (`portable-pty`: Linux openpty, macOS openpty,
//! Windows ConPTY) + ANSI/VT100 Screen Emulator (`vte`) with `aloft` CLI automatically on `PATH`.

use aloft_runtime::style::Rgba;
use portable_pty::{native_pty_system, CommandBuilder, MasterPty, PtySize};
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::thread;
use vte::{Params, Parser, Perform};

#[derive(Debug, Clone, Copy)]
pub struct TermCell {
    pub ch: char,
    pub fg: Option<Rgba>,
    pub bold: bool,
}

impl Default for TermCell {
    fn default() -> Self {
        Self { ch: ' ', fg: None, bold: false }
    }
}

pub struct PtyScreen {
    pub cols: usize,
    pub rows: usize,
    pub scrollback: Vec<Vec<TermCell>>,
    pub grid: Vec<Vec<TermCell>>,
    pub cursor_row: usize,
    pub cursor_col: usize,
    pub cur_fg: Option<Rgba>,
    pub cur_bold: bool,
    pub dirty: bool,
}

impl PtyScreen {
    pub fn new(cols: usize, rows: usize) -> Self {
        Self {
            cols,
            rows,
            scrollback: Vec::new(),
            grid: vec![vec![TermCell::default(); cols]; rows],
            cursor_row: 0,
            cursor_col: 0,
            cur_fg: None,
            cur_bold: false,
            dirty: true,
        }
    }

    pub fn visible_lines(&self) -> Vec<(String, Vec<TermCell>)> {
        let mut out = Vec::new();
        // Collect non-empty tail of scrollback + active grid up to cursor_row (or last non-empty row)
        let last_non_empty = self
            .grid
            .iter()
            .rposition(|row| row.iter().any(|c| c.ch != ' '))
            .unwrap_or(0)
            .max(self.cursor_row);
        for row in &self.scrollback {
            let s: String = row.iter().map(|c| c.ch).collect::<String>().trim_end().to_string();
            out.push((s, row.clone()));
        }
        for row in self.grid.iter().take(last_non_empty + 1) {
            let s: String = row.iter().map(|c| c.ch).collect::<String>().trim_end().to_string();
            out.push((s, row.clone()));
        }
        out
    }

    fn newline(&mut self) {
        self.cursor_col = 0;
        if self.cursor_row + 1 < self.rows {
            self.cursor_row += 1;
        } else {
            let top = self.grid.remove(0);
            self.scrollback.push(top);
            if self.scrollback.len() > 1500 {
                self.scrollback.remove(0);
            }
            self.grid.push(vec![TermCell::default(); self.cols]);
        }
    }

    fn put_char(&mut self, c: char) {
        if self.cursor_col >= self.cols {
            self.newline();
        }
        if self.cursor_row < self.rows && self.cursor_col < self.cols {
            self.grid[self.cursor_row][self.cursor_col] = TermCell {
                ch: c,
                fg: self.cur_fg,
                bold: self.cur_bold,
            };
            self.cursor_col += 1;
        }
    }
}

impl Perform for PtyScreen {
    fn print(&mut self, c: char) {
        self.put_char(c);
        self.dirty = true;
    }

    fn execute(&mut self, byte: u8) {
        match byte {
            b'\r' => self.cursor_col = 0,
            b'\n' | 0x0b | 0x0c => self.newline(),
            0x08 => {
                if self.cursor_col > 0 {
                    self.cursor_col -= 1;
                }
            }
            b'\t' => {
                let next_tab = ((self.cursor_col / 8) + 1) * 8;
                while self.cursor_col < next_tab.min(self.cols) {
                    self.put_char(' ');
                }
            }
            _ => {}
        }
        self.dirty = true;
    }

    fn csi_dispatch(&mut self, params: &Params, _intermediates: &[u8], _ignore: bool, action: char) {
        let p = |idx: usize, def: usize| -> usize {
            params
                .iter()
                .nth(idx)
                .and_then(|s| s.first().copied())
                .map(|v| if v == 0 { def } else { v as usize })
                .unwrap_or(def)
        };
        let p_raw = |idx: usize| -> usize {
            params
                .iter()
                .nth(idx)
                .and_then(|s| s.first().copied())
                .map(|v| v as usize)
                .unwrap_or(0)
        };

        match action {
            'm' => {
                if params.is_empty() {
                    self.cur_fg = None;
                    self.cur_bold = false;
                } else {
                    for sub in params.iter() {
                        match sub.first().copied().unwrap_or(0) {
                            0 => {
                                self.cur_fg = None;
                                self.cur_bold = false;
                            }
                            1 => self.cur_bold = true,
                            22 => self.cur_bold = false,
                            30 => self.cur_fg = Some(Rgba::parse("#4e525a", Rgba::WHITE)),
                            31 | 91 => self.cur_fg = Some(Rgba::parse("#f75464", Rgba::WHITE)),
                            32 | 92 => self.cur_fg = Some(Rgba::parse("#6aab73", Rgba::WHITE)),
                            33 | 93 => self.cur_fg = Some(Rgba::parse("#e5a93c", Rgba::WHITE)),
                            34 | 94 => self.cur_fg = Some(Rgba::parse("#56a8f5", Rgba::WHITE)),
                            35 | 95 => self.cur_fg = Some(Rgba::parse("#c77dbb", Rgba::WHITE)),
                            36 | 96 => self.cur_fg = Some(Rgba::parse("#2aacb8", Rgba::WHITE)),
                            37 | 97 => self.cur_fg = Some(Rgba::parse("#e6e8ec", Rgba::WHITE)),
                            39 => self.cur_fg = None,
                            _ => {}
                        }
                    }
                }
            }
            'H' | 'f' => {
                self.cursor_row = p(0, 1).saturating_sub(1).min(self.rows.saturating_sub(1));
                self.cursor_col = p(1, 1).saturating_sub(1).min(self.cols.saturating_sub(1));
            }
            'A' => self.cursor_row = self.cursor_row.saturating_sub(p(0, 1)),
            'B' => self.cursor_row = (self.cursor_row + p(0, 1)).min(self.rows.saturating_sub(1)),
            'C' => self.cursor_col = (self.cursor_col + p(0, 1)).min(self.cols.saturating_sub(1)),
            'D' => self.cursor_col = self.cursor_col.saturating_sub(p(0, 1)),
            'G' => self.cursor_col = p(0, 1).saturating_sub(1).min(self.cols.saturating_sub(1)),
            'K' => {
                let mode = p_raw(0);
                if self.cursor_row < self.rows {
                    match mode {
                        0 => {
                            for c in self.cursor_col..self.cols {
                                self.grid[self.cursor_row][c] = TermCell::default();
                            }
                        }
                        1 => {
                            for c in 0..=self.cursor_col.min(self.cols - 1) {
                                self.grid[self.cursor_row][c] = TermCell::default();
                            }
                        }
                        2 => {
                            for c in 0..self.cols {
                                self.grid[self.cursor_row][c] = TermCell::default();
                            }
                        }
                        _ => {}
                    }
                }
            }
            'J' => {
                let mode = p_raw(0);
                if mode == 2 || mode == 3 {
                    self.grid = vec![vec![TermCell::default(); self.cols]; self.rows];
                    if mode == 3 {
                        self.scrollback.clear();
                    }
                    self.cursor_row = 0;
                    self.cursor_col = 0;
                }
            }
            _ => {}
        }
        self.dirty = true;
    }
}

pub struct TerminalTab {
    pub title: String,
    pub cwd: PathBuf,
    pub screen: Arc<Mutex<PtyScreen>>,
    writer: Option<Box<dyn Write + Send>>,
    _master: Option<Box<dyn MasterPty + Send>>,
}

impl TerminalTab {
    pub fn new(title: String, cwd: PathBuf, aloft_bin_dir: Option<PathBuf>) -> Self {
        let cols = 112usize;
        let rows = 20usize;
        let screen = Arc::new(Mutex::new(PtyScreen::new(cols, rows)));

        let pty_system = native_pty_system();
        let pair = pty_system.openpty(PtySize {
            rows: rows as u16,
            cols: cols as u16,
            pixel_width: 0,
            pixel_height: 0,
        });

        let mut writer_opt: Option<Box<dyn Write + Send>> = None;
        let mut master_opt: Option<Box<dyn MasterPty + Send>> = None;

        if let Ok(pair) = pair {
            let mut cmd = if cfg!(target_os = "windows") {
                let mut cb = CommandBuilder::new("powershell.exe");
                cb.arg("-NoLogo");
                cb
            } else {
                let shell = std::env::var("SHELL").unwrap_or_else(|_| "/bin/bash".into());
                let mut cb = CommandBuilder::new(shell);
                cb.arg("-i");
                cb
            };
            cmd.cwd(&cwd);
            cmd.env("TERM", "xterm-256color");
            cmd.env("PS1", "\\[\\e[32m\\]\\W\\[\\e[0m\\] $ ");
            // Inject `<aloft-repo>/bin` and `~/.cargo/bin` so `aloft` CLI works out of the box!
            let sep = if cfg!(target_os = "windows") { ";" } else { ":" };
            let mut path_parts: Vec<String> = Vec::new();
            if let Some(ref bdir) = aloft_bin_dir {
                path_parts.push(bdir.to_string_lossy().to_string());
            }
            if let Ok(home) = std::env::var("HOME") {
                path_parts.push(format!("{home}/.cargo/bin"));
            }
            if let Ok(existing) = std::env::var("PATH") {
                path_parts.push(existing);
            }
            cmd.env("PATH", path_parts.join(sep));

            if pair.slave.spawn_command(cmd).is_ok() {
                if let Ok(mut reader) = pair.master.try_clone_reader() {
                    let scr = Arc::clone(&screen);
                    thread::spawn(move || {
                        let mut parser = Parser::new();
                        let mut buf = [0u8; 4096];
                        while let Ok(n) = reader.read(&mut buf) {
                            if n == 0 {
                                break;
                            }
                            if let Ok(mut s) = scr.lock() {
                                for &b in &buf[..n] {
                                    parser.advance(&mut *s, b);
                                }
                            }
                        }
                    });
                }
                if let Ok(w) = pair.master.take_writer() {
                    writer_opt = Some(w);
                }
                master_opt = Some(pair.master);
            }
        }

        if writer_opt.is_none() {
            if let Ok(mut s) = screen.lock() {
                for ch in "PTY unavailable in this environment.".chars() {
                    s.print(ch);
                }
            }
        }

        Self {
            title,
            cwd,
            screen,
            writer: writer_opt,
            _master: master_opt,
        }
    }

    pub fn write_bytes(&mut self, data: &[u8]) {
        if let Some(ref mut w) = self.writer {
            let _ = w.write_all(data);
            let _ = w.flush();
        }
    }

    pub fn write_str(&mut self, text: &str) {
        self.write_bytes(text.as_bytes());
    }

    pub fn run_command_line(&mut self, cmd: &str) {
        self.write_str(cmd);
        self.write_bytes(b"\r");
    }

    pub fn take_dirty(&self) -> bool {
        if let Ok(mut s) = self.screen.lock() {
            let d = s.dirty;
            s.dirty = false;
            return d;
        }
        false
    }
}

pub struct TerminalManager {
    pub tabs: Vec<TerminalTab>,
    pub active: usize,
    next_id: usize,
    default_cwd: PathBuf,
    pub aloft_bin_dir: Option<PathBuf>,
}

impl TerminalManager {
    pub fn new(cwd: PathBuf) -> Self {
        let aloft_bin_dir = find_aloft_bin_dir(&cwd);
        let mut mgr = Self {
            tabs: Vec::new(),
            active: 0,
            next_id: 1,
            default_cwd: cwd,
            aloft_bin_dir,
        };
        mgr.add_tab();
        mgr.add_tab();
        mgr.active = 0;
        mgr
    }

    pub fn add_tab(&mut self) {
        let title = format!("Terminal {}", self.next_id);
        self.next_id += 1;
        self.tabs.push(TerminalTab::new(
            title,
            self.default_cwd.clone(),
            self.aloft_bin_dir.clone(),
        ));
        self.active = self.tabs.len() - 1;
    }

    pub fn close_tab(&mut self, idx: usize) {
        if self.tabs.len() <= 1 || idx >= self.tabs.len() {
            return;
        }
        self.tabs.remove(idx);
        if self.active >= self.tabs.len() {
            self.active = self.tabs.len() - 1;
        }
    }

    pub fn active_tab(&self) -> &TerminalTab {
        &self.tabs[self.active.min(self.tabs.len().saturating_sub(1))]
    }

    pub fn active_tab_mut(&mut self) -> &mut TerminalTab {
        let i = self.active.min(self.tabs.len().saturating_sub(1));
        &mut self.tabs[i]
    }

    pub fn poll_dirty(&self) -> bool {
        self.tabs.iter().any(|t| t.take_dirty())
    }
}

pub fn find_aloft_bin_dir(start: &Path) -> Option<PathBuf> {
    let mut cur = start.to_path_buf();
    for _ in 0..6 {
        let cand = cur.join("bin");
        if cand.join("aloft").is_file() || cand.join("aloft.cmd").is_file() {
            return Some(cand);
        }
        if !cur.pop() {
            break;
        }
    }
    if let Ok(exe) = std::env::current_exe() {
        let mut ec = exe;
        for _ in 0..5 {
            let cand = ec.join("bin");
            if cand.join("aloft").is_file() || cand.join("aloft.cmd").is_file() {
                return Some(cand);
            }
            if !ec.pop() {
                break;
            }
        }
    }
    None
}
