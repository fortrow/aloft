//! Left-pane Project Navigator tree backed by the real filesystem.

use std::collections::BTreeSet;
use std::fs;
use std::path::{Path, PathBuf};

#[derive(Debug, Clone)]
pub struct TreeRow {
    pub path: PathBuf,
    pub rel_path: String,
    pub name: String,
    pub depth: usize,
    pub is_dir: bool,
    pub expanded: bool,
}

pub struct ProjectNavigator {
    pub root: PathBuf,
    pub project_name: String,
    pub expanded: BTreeSet<PathBuf>,
    pub rows: Vec<TreeRow>,
    pub filter: String,
    pub scroll_y: f32,
}

impl ProjectNavigator {
    pub fn open(root: PathBuf) -> Self {
        let canon = fs::canonicalize(&root).unwrap_or(root);
        let project_name = canon
            .file_name()
            .and_then(|s| s.to_str())
            .unwrap_or("AloftProject")
            .to_string();
        let mut expanded = BTreeSet::new();
        expanded.insert(canon.clone());
        let src_dir = canon.join("src");
        if src_dir.is_dir() {
            expanded.insert(src_dir);
        }
        let plugins_dir = canon.join("plugins");
        if plugins_dir.is_dir() {
            expanded.insert(plugins_dir);
        }
        let mut nav = Self {
            root: canon,
            project_name,
            expanded,
            rows: Vec::new(),
            filter: String::new(),
            scroll_y: 0.0,
        };
        nav.refresh();
        nav
    }

    pub fn refresh(&mut self) {
        self.rows.clear();
        let root = self.root.clone();
        self.walk_dir(&root, 0);
    }

    pub fn toggle_dir(&mut self, dir: &Path) {
        if self.expanded.contains(dir) {
            self.expanded.remove(dir);
        } else {
            self.expanded.insert(dir.to_path_buf());
        }
        self.refresh();
    }

    pub fn all_source_files(&self) -> Vec<(PathBuf, String)> {
        let mut out = Vec::new();
        collect_sources(&self.root, &self.root, &mut out);
        out
    }

    fn walk_dir(&mut self, dir: &Path, depth: usize) {
        let Ok(rd) = fs::read_dir(dir) else { return; };
        let mut entries: Vec<PathBuf> = rd
            .flatten()
            .map(|e| e.path())
            .filter(|p| {
                let name = p.file_name().and_then(|s| s.to_str()).unwrap_or("");
                !name.starts_with('.')
                    && name != "target"
                    && name != "node_modules"
                    && !name.ends_with(".sqlite")
                    && !name.ends_with(".sqlite-journal")
            })
            .collect();

        entries.sort_by(|a, b| {
            let ad = a.is_dir();
            let bd = b.is_dir();
            bd.cmp(&ad).then_with(|| {
                a.file_name()
                    .and_then(|s| s.to_str())
                    .unwrap_or("")
                    .to_ascii_lowercase()
                    .cmp(
                        &b.file_name()
                            .and_then(|s| s.to_str())
                            .unwrap_or("")
                            .to_ascii_lowercase(),
                    )
            })
        });

        let q = self.filter.trim().to_ascii_lowercase();
        for p in entries {
            let is_dir = p.is_dir();
            let name = p
                .file_name()
                .and_then(|s| s.to_str())
                .unwrap_or("")
                .to_string();
            let rel_path = p
                .strip_prefix(&self.root)
                .unwrap_or(&p)
                .to_string_lossy()
                .replace('\\', "/");

            if !q.is_empty() && !is_dir && !rel_path.to_ascii_lowercase().contains(&q) {
                continue;
            }

            let is_exp = is_dir && self.expanded.contains(&p);
            self.rows.push(TreeRow {
                path: p.clone(),
                rel_path,
                name,
                depth,
                is_dir,
                expanded: is_exp,
            });
            if is_exp {
                self.walk_dir(&p, depth + 1);
            }
        }
    }
}

fn collect_sources(root: &Path, dir: &Path, out: &mut Vec<(PathBuf, String)>) {
    let Ok(rd) = fs::read_dir(dir) else { return; };
    let mut entries: Vec<PathBuf> = rd.flatten().map(|e| e.path()).collect();
    entries.sort();
    for p in entries {
        let name = p.file_name().and_then(|s| s.to_str()).unwrap_or("");
        if name.starts_with('.') || name == "target" || name == "node_modules" {
            continue;
        }
        if p.is_dir() {
            collect_sources(root, &p, out);
        } else if name.ends_with(".aloft") || name.ends_with(".java") || name.ends_with(".json") {
            let rel = p
                .strip_prefix(root)
                .unwrap_or(&p)
                .to_string_lossy()
                .replace('\\', "/");
            out.push((p, rel));
        }
    }
}
