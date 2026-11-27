//! Multi-tab code editor with line buffer, cursor, undo stack, save-to-disk, and syntax metadata.

use crate::syntax::Language;
use std::fs;
use std::path::{Path, PathBuf};

#[derive(Debug, Clone)]
pub struct EditorTab {
    pub path: PathBuf,
    pub rel_path: String,
    pub title: String,
    pub language: Language,
    pub lines: Vec<String>,
    pub cursor_line: usize,
    pub cursor_col: usize,
    pub scroll_y: f32,
    pub dirty: bool,
    pub undo_stack: Vec<(Vec<String>, usize, usize)>,
}

impl EditorTab {
    pub fn from_file(path: &Path, root: &Path) -> Result<Self, String> {
        let content = fs::read_to_string(path).map_err(|e| format!("Failed to read {}: {e}", path.display()))?;
        let rel_path = path
            .strip_prefix(root)
            .unwrap_or(path)
            .to_string_lossy()
            .replace('\\', "/");
        let title = path
            .file_name()
            .and_then(|s| s.to_str())
            .unwrap_or("untitled")
            .to_string();
        let language = Language::from_path(&title);
        let mut lines: Vec<String> = content.lines().map(|l| l.trim_end_matches('\r').to_string()).collect();
        if lines.is_empty() {
            lines.push(String::new());
        }
        Ok(Self {
            path: path.to_path_buf(),
            rel_path,
            title,
            language,
            lines,
            cursor_line: 0,
            cursor_col: 0,
            scroll_y: 0.0,
            dirty: false,
            undo_stack: Vec::new(),
        })
    }

    pub fn from_memory(title: &str, rel_path: &str, path: PathBuf, content: &str) -> Self {
        let mut lines: Vec<String> = content.lines().map(|l| l.trim_end_matches('\r').to_string()).collect();
        if lines.is_empty() {
            lines.push(String::new());
        }
        Self {
            path,
            rel_path: rel_path.to_string(),
            title: title.to_string(),
            language: Language::from_path(title),
            lines,
            cursor_line: 0,
            cursor_col: 0,
            scroll_y: 0.0,
            dirty: false,
            undo_stack: Vec::new(),
        }
    }

    pub fn full_text(&self) -> String {
        self.lines.join("\n")
    }

    pub fn save(&mut self) -> Result<(), String> {
        if let Some(parent) = self.path.parent() {
            let _ = fs::create_dir_all(parent);
        }
        fs::write(&self.path, self.full_text() + "\n")
            .map_err(|e| format!("Failed to save {}: {e}", self.path.display()))?;
        self.dirty = false;
        Ok(())
    }

    fn push_undo(&mut self) {
        if self.undo_stack.len() >= 100 {
            self.undo_stack.remove(0);
        }
        self.undo_stack.push((self.lines.clone(), self.cursor_line, self.cursor_col));
    }

    pub fn undo(&mut self) {
        if let Some((lines, l, c)) = self.undo_stack.pop() {
            self.lines = lines;
            self.cursor_line = l.min(self.lines.len().saturating_sub(1));
            self.cursor_col = c.min(self.current_line_len());
            self.dirty = true;
        }
    }

    pub fn current_line_len(&self) -> usize {
        self.lines
            .get(self.cursor_line)
            .map(|l| l.chars().count())
            .unwrap_or(0)
    }

    pub fn insert_str(&mut self, text: &str) {
        self.push_undo();
        for ch in text.chars() {
            if ch == '\n' {
                self.insert_newline_inner();
            } else if ch == '\t' {
                self.insert_char_inner(' ');
                self.insert_char_inner(' ');
                self.insert_char_inner(' ');
                self.insert_char_inner(' ');
            } else if !ch.is_control() {
                self.insert_char_inner(ch);
            }
        }
        self.dirty = true;
    }

    fn insert_char_inner(&mut self, ch: char) {
        if self.lines.is_empty() {
            self.lines.push(String::new());
        }
        let line = &mut self.lines[self.cursor_line];
        let byte_idx = char_to_byte(line, self.cursor_col);
        line.insert(byte_idx, ch);
        self.cursor_col += 1;
    }

    pub fn insert_newline(&mut self) {
        self.push_undo();
        self.insert_newline_inner();
        self.dirty = true;
    }

    fn insert_newline_inner(&mut self) {
        let line = &self.lines[self.cursor_line];
        let indent: String = line.chars().take_while(|c| *c == ' ' || *c == '\t').collect();
        let byte_idx = char_to_byte(line, self.cursor_col);
        let rest = line[byte_idx..].to_string();
        let trimmed_before = line[..byte_idx].trim_end();
        let extra = if trimmed_before.ends_with('{') || trimmed_before.ends_with('(') || trimmed_before.ends_with('[') {
            "    "
        } else {
            ""
        };
        self.lines[self.cursor_line].truncate(byte_idx);
        let new_line = format!("{indent}{extra}{rest}");
        let new_col = indent.chars().count() + extra.len();
        self.cursor_line += 1;
        self.lines.insert(self.cursor_line, new_line);
        self.cursor_col = new_col;
    }

    pub fn backspace(&mut self) {
        if self.cursor_col == 0 && self.cursor_line == 0 {
            return;
        }
        self.push_undo();
        if self.cursor_col > 0 {
            let line = &mut self.lines[self.cursor_line];
            let start = char_to_byte(line, self.cursor_col - 1);
            let end = char_to_byte(line, self.cursor_col);
            line.replace_range(start..end, "");
            self.cursor_col -= 1;
        } else {
            let cur = self.lines.remove(self.cursor_line);
            self.cursor_line -= 1;
            self.cursor_col = self.lines[self.cursor_line].chars().count();
            self.lines[self.cursor_line].push_str(&cur);
        }
        self.dirty = true;
    }

    pub fn move_up(&mut self) {
        if self.cursor_line > 0 {
            self.cursor_line -= 1;
            self.cursor_col = self.cursor_col.min(self.current_line_len());
        }
    }

    pub fn move_down(&mut self) {
        if self.cursor_line + 1 < self.lines.len() {
            self.cursor_line += 1;
            self.cursor_col = self.cursor_col.min(self.current_line_len());
        }
    }

    pub fn move_left(&mut self) {
        if self.cursor_col > 0 {
            self.cursor_col -= 1;
        } else if self.cursor_line > 0 {
            self.cursor_line -= 1;
            self.cursor_col = self.current_line_len();
        }
    }

    pub fn move_right(&mut self) {
        let len = self.current_line_len();
        if self.cursor_col < len {
            self.cursor_col += 1;
        } else if self.cursor_line + 1 < self.lines.len() {
            self.cursor_line += 1;
            self.cursor_col = 0;
        }
    }

    pub fn goto_line(&mut self, line_1_based: usize) {
        let idx = line_1_based.saturating_sub(1).min(self.lines.len().saturating_sub(1));
        self.cursor_line = idx;
        self.cursor_col = 0;
        self.scroll_y = ((idx as f32) * 21.0 - 120.0).max(0.0);
    }

    pub fn apply_completion(&mut self, start_col: usize, insert_text: &str) {
        if self.lines.is_empty() {
            self.lines.push(String::new());
        }
        self.push_undo();
        let line = &mut self.lines[self.cursor_line];
        let s_byte = char_to_byte(line, start_col.min(self.cursor_col));
        let e_byte = char_to_byte(line, self.cursor_col);
        if insert_text.contains('\n') {
            let before = line[..s_byte].to_string();
            let after = line[e_byte..].to_string();
            let parts: Vec<&str> = insert_text.split('\n').collect();
            self.lines[self.cursor_line] = format!("{before}{}", parts[0]);
            for (idx, p) in parts.iter().skip(1).enumerate() {
                let text = if idx + 2 == parts.len() {
                    format!("{p}{after}")
                } else {
                    (*p).to_string()
                };
                self.lines.insert(self.cursor_line + 1 + idx, text);
            }
            self.cursor_col = before.chars().count() + parts[0].chars().count();
        } else {
            line.replace_range(s_byte..e_byte, insert_text);
            let mut new_col = start_col.min(self.cursor_col) + insert_text.chars().count();
            if insert_text.ends_with("()") || insert_text.ends_with("\"\"") {
                new_col = new_col.saturating_sub(1);
            }
            self.cursor_col = new_col;
        }
        self.dirty = true;
    }
}

pub struct EditorWorkspace {
    pub tabs: Vec<EditorTab>,
    pub active: usize,
}

impl EditorWorkspace {
    pub fn new() -> Self {
        Self { tabs: Vec::new(), active: 0 }
    }

    pub fn active_tab(&self) -> Option<&EditorTab> {
        self.tabs.get(self.active)
    }

    pub fn active_tab_mut(&mut self) -> Option<&mut EditorTab> {
        self.tabs.get_mut(self.active)
    }

    pub fn open_file(&mut self, path: &Path, root: &Path) -> Result<(), String> {
        if let Some(pos) = self.tabs.iter().position(|t| t.path == path) {
            self.active = pos;
            return Ok(());
        }
        let tab = EditorTab::from_file(path, root)?;
        self.tabs.push(tab);
        self.active = self.tabs.len() - 1;
        Ok(())
    }

    pub fn close_tab(&mut self, idx: usize) {
        if idx < self.tabs.len() {
            self.tabs.remove(idx);
            if self.active >= self.tabs.len() && !self.tabs.is_empty() {
                self.active = self.tabs.len() - 1;
            }
        }
    }
}

fn char_to_byte(s: &str, char_idx: usize) -> usize {
    s.char_indices()
        .nth(char_idx)
        .map(|(b, _)| b)
        .unwrap_or(s.len())
}
