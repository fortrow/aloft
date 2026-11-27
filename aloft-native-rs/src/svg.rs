//! Lightweight SVG `d="..."` vector path parser & built-in Bootstrap/Lucide-style icon registry
//! rendered directly with anti-aliased `tiny-skia` vector paths (zero Material icons).

use crate::style::Rgba;
use tiny_skia::{LineCap, LineJoin, Paint, Path, PathBuilder, Pixmap, Stroke, Transform};

pub fn draw_icon(
    pixmap: &mut Pixmap,
    name_or_d: &str,
    x: f32,
    y: f32,
    size: f32,
    color: Rgba,
    stroke_width: f32,
) {
    let Some(d) = resolve_icon_path(name_or_d) else { return; };
    let Some(path) = parse_svg_d(d) else { return; };

    let scale = size / 24.0;
    let transform = Transform::from_scale(scale, scale).post_translate(x, y);

    let mut paint = Paint::default();
    paint.set_color(color.to_skia());
    paint.anti_alias = true;

    let stroke = Stroke {
        width: stroke_width / scale.max(0.001),
        line_cap: LineCap::Round,
        line_join: LineJoin::Round,
        ..Stroke::default()
    };
    pixmap.stroke_path(&path, &paint, &stroke, transform, None);
}

pub fn resolve_icon_path(name: &str) -> Option<&str> {
    let raw = name.trim();
    if raw.is_empty() {
        return None;
    }
    let key = raw.strip_prefix("bi-").unwrap_or(raw);
    match key.to_ascii_lowercase().as_str() {
        "sun" => Some("M12 8 C9.79 8 8 9.79 8 12 C8 14.21 9.79 16 12 16 C14.21 16 16 14.21 16 12 C16 9.79 14.21 8 12 8 Z M12 2 V4 M12 20 V22 M4.93 4.93 L6.34 6.34 M17.66 17.66 L19.07 19.07 M2 12 H4 M20 12 H22 M6.34 17.66 L4.93 19.07 M19.07 4.93 L17.66 6.34"),
        "moon" => Some("M21 12.79 C20.84 14.49 20.2 16.11 19.14 17.46 C18.08 18.81 16.65 19.83 15.02 20.39 C13.39 20.95 11.63 21.03 9.96 20.61 C8.29 20.19 6.78 19.29 5.61 18.02 C4.44 16.75 3.66 15.17 3.37 13.47 C3.08 11.77 3.29 10.02 3.98 8.44 C4.67 6.86 5.8 5.52 7.23 4.58 C8.66 3.64 10.33 3.14 12.04 3.14 C10.95 4.56 10.45 6.34 10.65 8.12 C10.85 9.9 11.73 11.53 13.1 12.68 C14.47 13.83 16.23 14.41 18.02 14.29 C19.07 14.22 20.08 13.7 21 12.79 Z"),
        "check" => Some("M20 6 L9 17 L4 12"),
        "x" => Some("M18 6 L6 18 M6 6 L18 18"),
        "chevron-down" => Some("M6 9 L12 15 L18 9"),
        "arrow-right" => Some("M5 12 H19 M13 6 L19 12 L13 18"),
        "info" => Some("M12 2 C6.48 2 2 6.48 2 12 C2 17.52 6.48 22 12 22 C17.52 22 22 17.52 22 12 C22 6.48 17.52 2 12 2 Z M12 16 V12 M12 8 H12.01"),
        "check-circle" => Some("M12 2 C6.48 2 2 6.48 2 12 C2 17.52 6.48 22 12 22 C17.52 22 22 17.52 22 12 C22 6.48 17.52 2 12 2 Z M9 12 L11 14 L15 10"),
        "alert-circle" => Some("M12 2 C6.48 2 2 6.48 2 12 C2 17.52 6.48 22 12 22 C17.52 22 22 17.52 22 12 C22 6.48 17.52 2 12 2 Z M12 8 V12 M12 16 H12.01"),
        "alert-triangle" => Some("M10.29 3.86 L1.82 18 C1.45 18.64 1.91 19.5 2.68 19.5 H21.32 C22.09 19.5 22.55 18.64 22.18 18 L13.71 3.86 C13.33 3.22 12.67 3.22 10.29 3.86 Z M12 9 V13 M12 17 H12.01"),
        "lock" => Some("M5 11 H19 V21 H5 Z M7 11 V7 C7 4.24 9.24 2 12 2 C14.76 2 17 4.24 17 7 V11"),
        "mail" => Some("M4 4 H20 V20 H4 Z M4 6 L12 13 L20 6"),
        "user" => Some("M20 21 V19 C20 16.79 18.21 15 16 15 H8 C5.79 15 4 16.79 4 19 V21 M12 3 C9.79 3 8 4.79 8 7 C8 9.21 9.79 11 12 11 C14.21 11 16 9.21 16 7 C16 4.79 14.21 3 12 3 Z"),
        "shield" => Some("M12 2 L4 5 V11 C4 16.55 7.42 21.74 12 23 C16.58 21.74 20 16.55 20 11 V5 L12 2 Z"),
        "code" => Some("M16 18 L22 12 L16 6 M8 6 L2 12 L8 18"),
        "terminal" => Some("M4 17 L10 11 L4 5 M12 19 H20"),
        "home" => Some("M3 10 L12 3 L21 10 V21 H15 V14 H9 V21 H3 Z"),
        "search" => Some("M11 3 C6.58 3 3 6.58 3 11 C3 15.42 6.58 19 11 19 C15.42 19 19 15.42 19 11 C19 6.58 15.42 3 11 3 Z M21 21 L16.65 16.65"),
        _ => if raw.starts_with('M') || raw.starts_with('m') { Some(raw) } else { None },
    }
}

pub fn parse_svg_d(d: &str) -> Option<Path> {
    let bytes = d.as_bytes();
    let n = bytes.len();
    let mut i = 0;
    let mut pb = PathBuilder::new();
    let mut cmd = b' ';
    let (mut cx, mut cy, mut sx, mut sy) = (0.0f32, 0.0f32, 0.0f32, 0.0f32);

    while i < n {
        i = skip_sep(bytes, i);
        if i >= n { break; }
        let b = bytes[i];
        if b.is_ascii_alphabetic() {
            cmd = b;
            i += 1;
        } else if cmd == b' ' {
            i += 1;
            continue;
        }
        let rel = cmd.is_ascii_lowercase();
        match cmd.to_ascii_uppercase() {
            b'M' => {
                let (x, y, next) = read_2(d, i);
                i = next;
                let (tx, ty) = if rel { (cx + x, cy + y) } else { (x, y) };
                pb.move_to(tx, ty);
                cx = tx; cy = ty; sx = tx; sy = ty;
                cmd = if rel { b'l' } else { b'L' };
            }
            b'L' => {
                let (x, y, next) = read_2(d, i);
                i = next;
                let (tx, ty) = if rel { (cx + x, cy + y) } else { (x, y) };
                pb.line_to(tx, ty);
                cx = tx; cy = ty;
            }
            b'H' => {
                let (x, next) = read_1(d, i);
                i = next;
                let tx = if rel { cx + x } else { x };
                pb.line_to(tx, cy);
                cx = tx;
            }
            b'V' => {
                let (y, next) = read_1(d, i);
                i = next;
                let ty = if rel { cy + y } else { y };
                pb.line_to(cx, ty);
                cy = ty;
            }
            b'C' => {
                let (x1, y1, i1) = read_2(d, i);
                let (x2, y2, i2) = read_2(d, i1);
                let (x, y, i3) = read_2(d, i2);
                i = i3;
                let (ax1, ay1) = if rel { (cx + x1, cy + y1) } else { (x1, y1) };
                let (ax2, ay2) = if rel { (cx + x2, cy + y2) } else { (x2, y2) };
                let (ax, ay) = if rel { (cx + x, cy + y) } else { (x, y) };
                pb.cubic_to(ax1, ay1, ax2, ay2, ax, ay);
                cx = ax; cy = ay;
            }
            b'Q' => {
                let (x1, y1, i1) = read_2(d, i);
                let (x, y, i2) = read_2(d, i1);
                i = i2;
                let (ax1, ay1) = if rel { (cx + x1, cy + y1) } else { (x1, y1) };
                let (ax, ay) = if rel { (cx + x, cy + y) } else { (x, y) };
                pb.quad_to(ax1, ay1, ax, ay);
                cx = ax; cy = ay;
            }
            b'Z' => {
                pb.close();
                cx = sx; cy = sy;
                cmd = b' ';
            }
            _ => { i += 1; }
        }
    }
    pb.finish()
}

fn skip_sep(b: &[u8], mut i: usize) -> usize {
    while i < b.len() && matches!(b[i], b' ' | b',' | b'\t' | b'\n' | b'\r') {
        i += 1;
    }
    i
}

fn read_1(d: &str, start: usize) -> (f32, usize) {
    let b = d.as_bytes();
    let mut i = skip_sep(b, start);
    let s = i;
    if i < b.len() && matches!(b[i], b'+' | b'-') { i += 1; }
    let mut dot = false;
    while i < b.len() {
        if b[i].is_ascii_digit() { i += 1; }
        else if b[i] == b'.' && !dot { dot = true; i += 1; }
        else { break; }
    }
    let val = if i > s { d[s..i].parse::<f32>().unwrap_or(0.0) } else { 0.0 };
    (val, i)
}

fn read_2(d: &str, start: usize) -> (f32, f32, usize) {
    let (a, i1) = read_1(d, start);
    let (b, i2) = read_1(d, i1);
    (a, b, i2)
}
