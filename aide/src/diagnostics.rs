//! Live static diagnostics engine for `.aloft` and `.java` files (warnings & errors)
//! plus parser for Aloft compiler / `javac` / `cargo` build errors.

use crate::syntax::Language;
use std::path::{Path, PathBuf};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Severity {
    Error,
    Warning,
    Info,
}

#[derive(Debug, Clone)]
pub struct Diagnostic {
    pub file: PathBuf,
    pub display_file: String,
    pub line: usize, // 1-based
    pub col: usize,  // 1-based
    pub severity: Severity,
    pub code: String,
    pub message: String,
}

pub fn analyze_document(path: &Path, display_file: &str, text: &str) -> Vec<Diagnostic> {
    let lang = Language::from_path(display_file);
    let mut out = Vec::new();
    match lang {
        Language::Aloft => analyze_aloft(path, display_file, text, &mut out),
        Language::Java => analyze_java(path, display_file, text, &mut out),
        Language::Json => analyze_json(path, display_file, text, &mut out),
        _ => {}
    }
    out
}

fn check_balanced_delimiters(path: &Path, display_file: &str, text: &str, out: &mut Vec<Diagnostic>) {
    let mut stack: Vec<(char, usize, usize)> = Vec::new();
    let mut in_block_comment = false;

    for (line_idx, raw_line) in text.lines().enumerate() {
        let line_no = line_idx + 1;
        let chars: Vec<char> = raw_line.chars().collect();
        let mut i = 0;
        let mut in_str: Option<char> = None;

        while i < chars.len() {
            let c = chars[i];
            let next = chars.get(i + 1).copied();

            if in_block_comment {
                if c == '*' && next == Some('/') {
                    in_block_comment = false;
                    i += 2;
                    continue;
                }
                i += 1;
                continue;
            }

            if let Some(q) = in_str {
                if c == '\\' {
                    i += 2;
                    continue;
                }
                if c == q {
                    in_str = None;
                }
                i += 1;
                continue;
            }

            if c == '/' && next == Some('/') {
                break;
            }
            if c == '/' && next == Some('*') {
                in_block_comment = true;
                i += 2;
                continue;
            }
            if c == '"' || c == '\'' {
                in_str = Some(c);
                i += 1;
                continue;
            }

            match c {
                '{' | '(' | '[' => stack.push((c, line_no, i + 1)),
                '}' | ')' | ']' => {
                    let expected = match c {
                        '}' => '{',
                        ')' => '(',
                        ']' => '[',
                        _ => unreachable!(),
                    };
                    match stack.pop() {
                        Some((open, _, _)) if open == expected => {}
                        Some((open, open_line, _)) => {
                            out.push(Diagnostic {
                                file: path.to_path_buf(),
                                display_file: display_file.to_string(),
                                line: line_no,
                                col: i + 1,
                                severity: Severity::Error,
                                code: "SYN001".into(),
                                message: format!("Mismatched closing '{c}' (expected match for '{open}' from line {open_line})."),
                            });
                        }
                        None => {
                            out.push(Diagnostic {
                                file: path.to_path_buf(),
                                display_file: display_file.to_string(),
                                line: line_no,
                                col: i + 1,
                                severity: Severity::Error,
                                code: "SYN002".into(),
                                message: format!("Unexpected closing delimiter '{c}'."),
                            });
                        }
                    }
                }
                _ => {}
            }
            i += 1;
        }

        if let Some(q) = in_str {
            out.push(Diagnostic {
                file: path.to_path_buf(),
                display_file: display_file.to_string(),
                line: line_no,
                col: chars.len().max(1),
                severity: Severity::Error,
                code: "SYN003".into(),
                message: format!("Unterminated string literal ({q})."),
            });
        }
    }

    for (open, open_line, open_col) in stack {
        out.push(Diagnostic {
            file: path.to_path_buf(),
            display_file: display_file.to_string(),
            line: open_line,
            col: open_col,
            severity: Severity::Error,
            code: "SYN004".into(),
            message: format!("Unclosed delimiter '{open}'."),
        });
    }
}

fn analyze_aloft(path: &Path, display_file: &str, text: &str, out: &mut Vec<Diagnostic>) {
    check_balanced_delimiters(path, display_file, text, out);

    let trimmed = text.trim();
    if trimmed.is_empty() {
        out.push(Diagnostic {
            file: path.to_path_buf(),
            display_file: display_file.to_string(),
            line: 1,
            col: 1,
            severity: Severity::Warning,
            code: "ALOFT001".into(),
            message: "Empty .aloft source file — declare a component, ::page, ::routes, model, theme, or ::project.".into(),
        });
        return;
    }

    let mut has_component = false;
    let mut has_mount = false;
    let mut component_line = 1;

    for (idx, line) in text.lines().enumerate() {
        let lno = idx + 1;
        let t = line.trim();
        if t.starts_with("component ") {
            has_component = true;
            component_line = lno;
        }
        if t.starts_with("mount:") || t.contains(" mount:") {
            has_mount = true;
        }
        if t.contains("bg-base-100") || t.contains("bg-base-200") || t.contains("text-base-content") {
            out.push(Diagnostic {
                file: path.to_path_buf(),
                display_file: display_file.to_string(),
                line: lno,
                col: 1,
                severity: Severity::Warning,
                code: "ALOFT010".into(),
                message: "Legacy DaisyUI token detected — migrate to Aloft OS UI Radix classes (bg-gray-1, text-gray-12).".into(),
            });
        }
        if t.contains("TODO") || t.contains("FIXME") {
            out.push(Diagnostic {
                file: path.to_path_buf(),
                display_file: display_file.to_string(),
                line: lno,
                col: 1,
                severity: Severity::Warning,
                code: "ALOFT020".into(),
                message: format!("Unresolved marker: {t}"),
            });
        }
    }

    if has_component && !has_mount {
        out.push(Diagnostic {
            file: path.to_path_buf(),
            display_file: display_file.to_string(),
            line: component_line,
            col: 1,
            severity: Severity::Warning,
            code: "ALOFT002".into(),
            message: "Component declaration has no `mount:` root element.".into(),
        });
    }
}

fn analyze_java(path: &Path, display_file: &str, text: &str, out: &mut Vec<Diagnostic>) {
    check_balanced_delimiters(path, display_file, text, out);

    let mut has_package = false;
    for (idx, line) in text.lines().enumerate() {
        let lno = idx + 1;
        let t = line.trim();
        if t.starts_with("package ") {
            has_package = true;
        }
        if t.contains("String.valueOf(var(") {
            out.push(Diagnostic {
                file: path.to_path_buf(),
                display_file: display_file.to_string(),
                line: lno,
                col: 1,
                severity: Severity::Error,
                code: "JAVA001".into(),
                message: "Ambiguous generic overload `String.valueOf(var(...))` resolves to `char[]` — use `String.valueOf((Object) var(...))`.".into(),
            });
        }
        if t.contains("TODO") || t.contains("FIXME") {
            out.push(Diagnostic {
                file: path.to_path_buf(),
                display_file: display_file.to_string(),
                line: lno,
                col: 1,
                severity: Severity::Warning,
                code: "JAVA020".into(),
                message: format!("Unresolved marker: {t}"),
            });
        }
    }

    if !text.trim().is_empty() && !has_package {
        out.push(Diagnostic {
            file: path.to_path_buf(),
            display_file: display_file.to_string(),
            line: 1,
            col: 1,
            severity: Severity::Warning,
            code: "JAVA002".into(),
            message: "Java plugin/module file is missing a `package` declaration.".into(),
        });
    }
}

fn analyze_json(path: &Path, display_file: &str, text: &str, out: &mut Vec<Diagnostic>) {
    if let Err(err) = serde_json::from_str::<serde_json::Value>(text) {
        out.push(Diagnostic {
            file: path.to_path_buf(),
            display_file: display_file.to_string(),
            line: err.line().max(1),
            col: err.column().max(1),
            severity: Severity::Error,
            code: "JSON001".into(),
            message: err.to_string(),
        });
    }
}

pub fn count_severities(diags: &[Diagnostic]) -> (usize, usize) {
    let mut errors = 0;
    let mut warnings = 0;
    for d in diags {
        match d.severity {
            Severity::Error => errors += 1,
            Severity::Warning => warnings += 1,
            Severity::Info => {}
        }
    }
    (errors, warnings)
}
