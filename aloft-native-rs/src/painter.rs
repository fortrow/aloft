//! Hand-built web-grade DaisyUI 5.8.3 + Tailwind v4 vector & typography painter
//! using `tiny-skia` + `cosmic-text` (Inter / JetBrains Mono subpixel glyphs + SVG vector icons).

use crate::dom::AloftReactiveState;
use crate::layout::TextMetricsHelper;
use crate::node::{Rect, UiNode};
use crate::style::{AloftThemeTokens, Rgba};
use crate::svg;
use cosmic_text::{Buffer, FontSystem, SwashCache};
use tiny_skia::{
    Color, GradientStop, LinearGradient, Paint, Path, PathBuilder, Pixmap, Point, SpreadMode,
    Stroke, Transform,
};

pub struct AloftPainter;

impl AloftPainter {
    pub fn render_scene(
        pixmap: &mut Pixmap,
        root: &UiNode,
        theme: &AloftThemeTokens,
        state: &AloftReactiveState,
        scroll_y: f32,
        content_h: f32,
        viewport_h: f32,
        scale: f32,
        fs: &mut FontSystem,
        swash: &mut SwashCache,
    ) {
        let base100 = theme.color("base100", "#ffffff");
        pixmap.fill(base100.to_skia());

        // 1. Render main scrolling content (skip sticky NavBar during scroll pass)
        paint_node(pixmap, root, theme, state, scroll_y, scale, fs, swash, false);

        // 2. Render sticky NavBar pinned cleanly at top y=0
        paint_sticky_navbars(pixmap, root, theme, state, scale, fs, swash);

        // 3. Custom slim overlay scrollbar when content exceeds viewport
        if content_h > viewport_h + 4.0 {
            let vw = (pixmap.width() as f32) / scale;
            let track_h = viewport_h - 16.0;
            let thumb_h = ((viewport_h / content_h) * track_h).clamp(32.0, track_h);
            let max_scroll = (content_h - viewport_h).max(1.0);
            let thumb_y = 8.0 + (scroll_y / max_scroll) * (track_h - thumb_h);
            let thumb_col = theme.color("baseContent", "#0f172a").with_alpha(0.24);
            fill_round_rect(pixmap, Rect { x: vw - 10.0, y: thumb_y, w: 6.0, h: thumb_h }, 3.0, thumb_col, scale);
        }
    }
}

fn paint_sticky_navbars(
    pixmap: &mut Pixmap,
    node: &UiNode,
    theme: &AloftThemeTokens,
    state: &AloftReactiveState,
    scale: f32,
    fs: &mut FontSystem,
    swash: &mut SwashCache,
) {
    if !node.style.visible { return; }
    if node.element_type == "NavBar" && node.prop("sticky") == "true" {
        paint_node(pixmap, node, theme, state, 0.0, scale, fs, swash, true);
        return;
    }
    for c in &node.children {
        paint_sticky_navbars(pixmap, c, theme, state, scale, fs, swash);
    }
}

fn paint_node(
    pixmap: &mut Pixmap,
    node: &UiNode,
    theme: &AloftThemeTokens,
    state: &AloftReactiveState,
    scroll_y: f32,
    scale: f32,
    fs: &mut FontSystem,
    swash: &mut SwashCache,
    is_sticky_pass: bool,
) {
    if !node.style.visible { return; }
    if !is_sticky_pass && node.element_type == "NavBar" && node.prop("sticky") == "true" {
        return;
    }

    let r = Rect { x: node.rect.x, y: node.rect.y - scroll_y, w: node.rect.w, h: node.rect.h };
    let vh = (pixmap.height() as f32) / scale;
    // Viewport culling for buttery-smooth 120fps scrolling
    if r.y + r.h < -80.0 || r.y > vh + 80.0 {
        if node.element_type != "Container" && node.element_type != "Section" {
            return;
        }
    }

    match node.element_type.as_str() {
        "NavBar" => {
            let bg = node.style.bg.unwrap_or_else(|| theme.color("base100", "#ffffff"));
            draw_shadow(pixmap, r, 0.0, 2.0, scale, theme.is_dark());
            fill_round_rect(pixmap, r, 0.0, bg, scale);
            let border = theme.color("base300", "#e2e8f0");
            fill_round_rect(pixmap, Rect { x: r.x, y: r.y + r.h - 1.0, w: r.w, h: 1.0 }, 0.0, border, scale);

            // Brand logo dot + text
            let brand = node.prop("brand");
            if !brand.is_empty() {
                let pad_x = 32.0f32.min(r.w * 0.05);
                let primary = theme.color("primary", "#2563eb");
                let text_col = theme.color("baseContent", "#0f172a");
                let bx = r.x + pad_x;
                draw_text_block(pixmap, fs, swash, brand, bx, r.y + (r.h - 24.0) * 0.5, 20.0, 1.2, true, false, false, None, text_col, None, primary, scale);
            }
            for c in &node.children {
                paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass);
            }
        }
        "Hero" => {
            // Subtle DaisyUI / Tailwind tinted hero gradient wash
            let base100 = theme.color("base100", "#ffffff");
            let base200 = theme.color("base200", "#f8fafc");
            let primary = theme.color("primary", "#2563eb");
            let top_tint = Rgba::blend(base200, primary, if theme.is_dark() { 0.08 } else { 0.045 });
            fill_vertical_gradient(pixmap, r, 0.0, top_tint, base100, scale);
            for c in &node.children {
                paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass);
            }
        }
        "StatGroup" | "Stats" => {
            let bg = theme.color("base100", "#ffffff");
            let border = theme.color("base300", "#e2e8f0");
            draw_shadow(pixmap, r, 14.0, 3.5, scale, theme.is_dark());
            fill_round_rect(pixmap, r, 14.0, bg, scale);
            stroke_round_rect(pixmap, r, 14.0, 1.0, border, scale);

            for (idx, c) in node.children.iter().enumerate() {
                paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass);
                if idx > 0 {
                    let cx = c.rect.x;
                    if (c.rect.y - node.children[0].rect.y).abs() < 2.0 {
                        fill_round_rect(
                            pixmap,
                            Rect { x: cx, y: r.y + 18.0, w: 1.0, h: (r.h - 36.0).max(8.0) },
                            0.0,
                            border,
                            scale,
                        );
                    }
                }
            }
        }
        "Stat" => {
            let pad_x = 22.0;
            let mut cy = r.y + 20.0;
            let inner_w = (r.w - pad_x * 2.0).max(60.0);
            let muted = theme.color("muted", "#64748b");
            let primary = theme.color("primary", "#2563eb");
            let secondary = theme.color("secondary", "#7c3aed");
            let val_col = if node.prop("variant").contains("secondary") { secondary } else { primary };

            let label = node.prop("label");
            let (_, h1) = TextMetricsHelper::measure(fs, label, 13.0, 1.35, false, true, false, Some(inner_w));
            draw_text_block(pixmap, fs, swash, label, r.x + pad_x, cy, 13.0, 1.35, false, true, false, Some(inner_w), muted, None, primary, scale);
            cy += h1 + 6.0;

            let val = node.prop("value");
            let (_, h2) = TextMetricsHelper::measure(fs, val, 28.0, 1.2, true, false, false, Some(inner_w));
            draw_text_block(pixmap, fs, swash, val, r.x + pad_x, cy, 28.0, 1.2, true, false, false, Some(inner_w), val_col, None, primary, scale);
            cy += h2 + 6.0;

            let desc = node.prop("description");
            draw_text_block(pixmap, fs, swash, desc, r.x + pad_x, cy, 12.5, 1.35, false, false, false, Some(inner_w), muted, None, primary, scale);
        }
        "Section" => {
            let max_w = 1140.0f32.min(r.w - 48.0).max(280.0);
            let inner_x = r.x + (r.w - max_w) * 0.5;
            let mut cy = r.y + 40.0;
            let text_col = theme.color("baseContent", "#0f172a");
            let muted = theme.color("muted", "#64748b");
            let primary = theme.color("primary", "#2563eb");

            let title = node.prop("title");
            if !title.is_empty() {
                let (_, th) = TextMetricsHelper::measure(fs, title, 28.0, 1.25, true, false, false, Some(max_w));
                draw_text_block(pixmap, fs, swash, title, inner_x, cy, 28.0, 1.25, true, false, false, Some(max_w), text_col, None, primary, scale);
                cy += th + 8.0;
            }
            let subtitle = node.prop("subtitle");
            if !subtitle.is_empty() {
                draw_text_block(pixmap, fs, swash, subtitle, inner_x, cy, 15.5, 1.5, false, false, false, Some(max_w), muted, None, primary, scale);
            }
            for c in &node.children {
                paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass);
            }
        }
        "Card" => {
            let bg = node.style.bg.unwrap_or_else(|| theme.color("base100", "#ffffff"));
            let border = node.style.border_color.unwrap_or_else(|| theme.color("base300", "#e2e8f0"));
            draw_shadow(pixmap, r, node.style.radius, 3.5, scale, theme.is_dark());
            fill_round_rect(pixmap, r, node.style.radius, bg, scale);
            stroke_round_rect(pixmap, r, node.style.radius, 1.0, border, scale);

            let pad = 24.0;
            let inner_w = (r.w - pad * 2.0).max(120.0);
            let mut cy = r.y + pad;
            let primary = theme.color("primary", "#2563eb");

            let badge = node.prop("badge");
            if !badge.is_empty() {
                let bv = node.prop_or("badgeVariant", "primary");
                let sem = if bv.contains("secondary") {
                    theme.color("secondary", "#7c3aed")
                } else if bv.contains("success") {
                    theme.color("success", "#16a34a")
                } else {
                    primary
                };
                let b_bg = Rgba::blend(bg, sem, if theme.is_dark() { 0.22 } else { 0.11 });
                let b_fg = if theme.is_dark() { sem.lighten(0.18) } else { sem.darken(0.08) };
                let (bw, bh) = TextMetricsHelper::measure(fs, badge, 11.5, 1.25, false, true, false, Some(inner_w - 20.0));
                let br = Rect { x: r.x + pad, y: cy, w: (bw + 20.0).min(inner_w), h: bh + 8.0 };
                fill_round_rect(pixmap, br, 999.0, b_bg, scale);
                draw_text_block(pixmap, fs, swash, badge, br.x + 10.0, br.y + 4.0, 11.5, 1.25, false, true, false, Some(inner_w - 20.0), b_fg, None, primary, scale);
                cy += 26.0 + 10.0;
            }
            let title = node.prop("title");
            if !title.is_empty() {
                let (_, th) = TextMetricsHelper::measure(fs, title, 19.0, 1.3, true, false, false, Some(inner_w));
                draw_text_block(pixmap, fs, swash, title, r.x + pad, cy, 19.0, 1.3, true, false, false, Some(inner_w), theme.color("baseContent", "#0f172a"), None, primary, scale);
                cy += th + 8.0;
            }
            let body = node.prop("text");
            if !body.is_empty() {
                draw_text_block(pixmap, fs, swash, body, r.x + pad, cy, 14.0, 1.5, false, false, false, Some(inner_w), theme.color("muted", "#64748b"), None, primary, scale);
            }
            for c in &node.children {
                paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass);
            }
        }
        "CodeBlock" => {
            let bg = Rgba::parse("#0f172a", Rgba::BLACK);
            let border = Rgba::parse("#334155", Rgba::BLACK);
            draw_shadow(pixmap, r, 14.0, 6.0, scale, true);
            fill_round_rect(pixmap, r, 14.0, bg, scale);
            stroke_round_rect(pixmap, r, 14.0, 1.0, border, scale);

            // Authentic macOS terminal header bar + traffic-light dots
            fill_round_rect(pixmap, Rect { x: r.x + 1.0, y: r.y + 32.0, w: r.w - 2.0, h: 1.0 }, 0.0, Rgba::parse("#1e293b", Rgba::BLACK), scale);
            let dot_y = r.y + 16.0;
            fill_circle(pixmap, r.x + 20.0, dot_y, 5.5, Rgba::parse("#ff5f56", Rgba::WHITE), scale);
            fill_circle(pixmap, r.x + 38.0, dot_y, 5.5, Rgba::parse("#ffbd2e", Rgba::WHITE), scale);
            fill_circle(pixmap, r.x + 56.0, dot_y, 5.5, Rgba::parse("#27c93f", Rgba::WHITE), scale);

            for c in &node.children {
                let cr = Rect { x: c.rect.x, y: c.rect.y - scroll_y, w: c.rect.w, h: c.rect.h };
                let prefix = c.prop("prefix");
                if !prefix.is_empty() {
                    draw_text_block(pixmap, fs, swash, prefix, cr.x, cr.y, 12.5, 1.55, false, false, true, None, Rgba::parse("#64748b", Rgba::WHITE), None, Rgba::WHITE, scale);
                }
                let txt = c.display_text(state);
                let code_col = if txt.trim_start().starts_with("theme ") || txt.trim_start().starts_with("component ") {
                    Rgba::parse("#93c5fd", Rgba::WHITE)
                } else if txt.contains("mount:") {
                    Rgba::parse("#a78bfa", Rgba::WHITE)
                } else {
                    Rgba::parse("#e2e8f0", Rgba::WHITE)
                };
                draw_text_block(
                    pixmap, fs, swash, &txt, cr.x + 26.0, cr.y, 13.0, 1.55, false, false, true,
                    Some((cr.w - 28.0).max(80.0)), code_col, c.interaction.selection_range(), theme.color("primary", "#60a5fa"), scale,
                );
            }
        }
        "Button" | "IconButton" => {
            let mut bg = node.style.bg.unwrap_or_else(|| theme.color("base200", "#f3f4f6"));
            if node.interaction.pressed {
                bg = bg.darken(0.14);
            } else if node.interaction.hovered {
                bg = if theme.is_dark() { bg.lighten(0.08) } else { bg.darken(0.07) };
            }
            if node.style.shadow_elevation > 0.0 {
                draw_shadow(pixmap, r, node.style.radius, node.style.shadow_elevation, scale, theme.is_dark());
            }
            fill_round_rect(pixmap, r, node.style.radius, bg, scale);
            if let Some(bc) = node.style.border_color {
                if node.style.border_width > 0.0 {
                    stroke_round_rect(pixmap, r, node.style.radius, node.style.border_width, bc, scale);
                }
            }
            if node.interaction.focused {
                let ring = theme.color("primary", "#2563eb").with_alpha(0.45);
                stroke_round_rect(pixmap, Rect { x: r.x - 2.0, y: r.y - 2.0, w: r.w + 4.0, h: r.h + 4.0 }, node.style.radius + 2.0, 2.0, ring, scale);
            }
            let txt = node.display_text(state);
            let (tw, th) = TextMetricsHelper::measure(fs, &txt, node.style.font_size, 1.25, node.style.font_bold, node.style.font_semibold, false, None);
            let tx = r.x + (r.w - tw) * 0.5;
            let ty = r.y + (r.h - th) * 0.5;
            draw_text_block(pixmap, fs, swash, &txt, tx, ty, node.style.font_size, 1.25, node.style.font_bold, node.style.font_semibold, false, None, node.style.text_color, None, theme.color("primary", "#2563eb"), scale);
        }
        "Badge" => {
            let bg = node.style.bg.unwrap_or_else(|| theme.color("base200", "#f3f4f6"));
            fill_round_rect(pixmap, r, 999.0, bg, scale);
            if let Some(bc) = node.style.border_color {
                stroke_round_rect(pixmap, r, 999.0, 1.0, bc, scale);
            }
            let txt = node.display_text(state);
            draw_text_block(pixmap, fs, swash, &txt, r.x + 12.0, r.y + 4.5, 12.0, 1.25, false, true, false, Some((r.w - 24.0).max(40.0)), node.style.text_color, node.interaction.selection_range(), theme.color("primary", "#2563eb"), scale);
        }
        "Link" => {
            if node.interaction.hovered {
                let hover_bg = theme.color("base200", "#f1f5f9");
                fill_round_rect(pixmap, r, 7.0, hover_bg, scale);
            }
            let col = if node.interaction.hovered { theme.color("primary", "#2563eb") } else { node.style.text_color };
            let txt = node.display_text(state);
            draw_text_block(pixmap, fs, swash, &txt, r.x + node.style.pad_left, r.y + node.style.pad_top, node.style.font_size, 1.25, false, true, false, None, col, None, theme.color("primary", "#2563eb"), scale);
        }
        "ThemeToggle" | "ThemeSelector" => {
            let dark = theme.is_dark();
            let track_bg = if dark { theme.color("primary", "#60a5fa").with_alpha(0.28) } else { theme.color("base200", "#e2e8f0") };
            let border = theme.color("base300", "#cbd5e1");
            fill_round_rect(pixmap, r, 999.0, track_bg, scale);
            stroke_round_rect(pixmap, r, 999.0, 1.0, border, scale);

            let knob_x = if dark { r.x + r.w - 28.0 } else { r.x + 4.0 };
            let knob_r = Rect { x: knob_x, y: r.y + 4.0, w: 24.0, h: 24.0 };
            fill_round_rect(pixmap, knob_r, 999.0, theme.color("base100", "#ffffff"), scale);
            let icon = if dark { "moon" } else { "sun" };
            let icon_col = if dark { theme.color("primary", "#60a5fa") } else { Rgba::parse("#d97706", Rgba::BLACK) };
            svg::draw_icon(pixmap, icon, (knob_r.x + 5.0) * scale, (knob_r.y + 5.0) * scale, 14.0 * scale, icon_col, 1.9 * scale);
        }
        "Input" | "InputBox" | "TextBox" | "TextField" => {
            let mut cy = r.y;
            let primary = theme.color("primary", "#2563eb");
            let label = node.prop("label");
            if !label.is_empty() {
                let (_, lh) = TextMetricsHelper::measure(fs, label, 13.0, 1.3, false, true, false, Some(r.w));
                draw_text_block(pixmap, fs, swash, label, r.x, cy, 13.0, 1.3, false, true, false, Some(r.w), theme.color("baseContent", "#0f172a"), None, primary, scale);
                cy += lh + 6.0;
            }
            let box_r = Rect { x: r.x, y: cy, w: r.w, h: 42.0 };
            let bg = theme.color("base100", "#ffffff");
            let border = if node.interaction.focused { primary } else { theme.color("base300", "#cbd5e1") };
            if node.interaction.focused {
                stroke_round_rect(pixmap, Rect { x: box_r.x - 2.5, y: box_r.y - 2.5, w: box_r.w + 5.0, h: box_r.h + 5.0 }, 11.0, 2.5, primary.with_alpha(0.28), scale);
            }
            fill_round_rect(pixmap, box_r, 9.0, bg, scale);
            stroke_round_rect(pixmap, box_r, 9.0, if node.interaction.focused { 1.5 } else { 1.0 }, border, scale);

            let raw_val = node.el_ref.borrow().value().to_string();
            let is_pw = node.prop("type").eq_ignore_ascii_case("password");
            let display = if raw_val.is_empty() {
                node.prop("placeholder").to_string()
            } else if is_pw {
                "•".repeat(raw_val.chars().count())
            } else {
                raw_val.clone()
            };
            let fg = if raw_val.is_empty() { theme.color("muted", "#94a3b8") } else { theme.color("baseContent", "#0f172a") };
            draw_text_block(
                pixmap, fs, swash, &display, box_r.x + 12.0, box_r.y + 11.0, 14.0, 1.35, false, false, false,
                Some((box_r.w - 24.0).max(40.0)), fg,
                if raw_val.is_empty() { None } else { node.interaction.selection_range() },
                primary, scale,
            );
            if node.interaction.focused {
                let prefix: String = display.chars().take(node.interaction.caret.min(display.chars().count())).collect();
                let (cw, _) = TextMetricsHelper::measure(fs, &prefix, 14.0, 1.35, false, false, false, None);
                fill_round_rect(pixmap, Rect { x: box_r.x + 12.0 + cw, y: box_r.y + 9.0, w: 1.8, h: 24.0 }, 1.0, primary, scale);
            }
        }
        "Alert" => {
            let bg = node.style.bg.unwrap_or_else(|| theme.color("base200", "#f1f5f9"));
            fill_round_rect(pixmap, r, 10.0, bg, scale);
            if let Some(bc) = node.style.border_color {
                stroke_round_rect(pixmap, r, 10.0, 1.0, bc, scale);
            }
            let cls = node.el_ref.borrow().class_name.clone();
            let icon = if cls.contains("alert-success") {
                "check-circle"
            } else if cls.contains("alert-error") {
                "alert-circle"
            } else if cls.contains("alert-warning") {
                "alert-triangle"
            } else {
                "info"
            };
            svg::draw_icon(pixmap, icon, (r.x + 14.0) * scale, (r.y + 12.0) * scale, 18.0 * scale, node.style.text_color, 1.8 * scale);
            let txt = node.display_text(state);
            draw_text_block(pixmap, fs, swash, &txt, r.x + 42.0, r.y + 11.0, 13.5, 1.45, false, true, false, Some((r.w - 56.0).max(60.0)), node.style.text_color, node.interaction.selection_range(), theme.color("primary", "#2563eb"), scale);
        }
        "Header" | "Text" | "CodeLine" => {
            let txt = node.display_text(state);
            if !txt.is_empty() {
                draw_text_block(
                    pixmap, fs, swash, &txt, r.x, r.y, node.style.font_size, node.style.line_height,
                    node.style.font_bold, node.style.font_semibold, node.style.font_mono,
                    Some(r.w), node.style.text_color, node.interaction.selection_range(),
                    theme.color("primary", "#2563eb"), scale,
                );
            }
        }
        "Footer" => {
            let bg = theme.color("base200", "#f8fafc");
            let border = theme.color("base300", "#e2e8f0");
            fill_round_rect(pixmap, r, 0.0, bg, scale);
            fill_round_rect(pixmap, Rect { x: r.x, y: r.y, w: r.w, h: 1.0 }, 0.0, border, scale);
            let mut cy = r.y + 24.0;
            let text = node.prop("text");
            if !text.is_empty() {
                let (tw, th) = TextMetricsHelper::measure(fs, text, 14.5, 1.4, true, false, false, Some(r.w - 64.0));
                let tx = r.x + (r.w - tw) * 0.5;
                draw_text_block(pixmap, fs, swash, text, tx, cy, 14.5, 1.4, true, false, false, None, theme.color("baseContent", "#0f172a"), None, theme.color("primary", "#2563eb"), scale);
                cy += th + 6.0;
            }
            let sub = node.prop("subtext");
            if !sub.is_empty() {
                let (sw, _) = TextMetricsHelper::measure(fs, sub, 13.0, 1.4, false, false, false, Some(r.w - 64.0));
                let sx = r.x + (r.w - sw) * 0.5;
                draw_text_block(pixmap, fs, swash, sub, sx, cy, 13.0, 1.4, false, false, false, None, theme.color("muted", "#64748b"), None, theme.color("primary", "#2563eb"), scale);
            }
        }
        "ProgressIndicator" | "Progress" | "ProgressBar" => {
            fill_round_rect(pixmap, r, 999.0, theme.color("base300", "#e2e8f0"), scale);
            let val: f32 = node.prop("value").parse::<f32>().unwrap_or(50.0);
            let max: f32 = node.prop("max").parse::<f32>().unwrap_or(100.0).max(1.0);
            let frac = (val / max).clamp(0.0, 1.0);
            fill_round_rect(pixmap, Rect { x: r.x, y: r.y, w: r.w * frac, h: r.h }, 999.0, theme.color("primary", "#2563eb"), scale);
        }
        "TitleBar" => {
            let top = Rgba::blend(theme.color("base200", "#f8fafc"), theme.color("primary", "#2563eb"), if theme.is_dark() { 0.08 } else { 0.04 });
            fill_vertical_gradient(pixmap, r, 0.0, top, theme.color("base100", "#ffffff"), scale);
            fill_round_rect(pixmap, Rect { x: r.x, y: r.y + r.h - 1.0, w: r.w, h: 1.0 }, 0.0, theme.color("base300", "#e2e8f0"), scale);
            // macOS traffic-light dots + Win11 title/subtitle
            fill_circle(pixmap, r.x + 18.0, r.y + r.h * 0.5, 5.5, Rgba::parse("#ff5f56", Rgba::WHITE), scale);
            fill_circle(pixmap, r.x + 36.0, r.y + r.h * 0.5, 5.5, Rgba::parse("#ffbd2e", Rgba::WHITE), scale);
            fill_circle(pixmap, r.x + 54.0, r.y + r.h * 0.5, 5.5, Rgba::parse("#27c93f", Rgba::WHITE), scale);
            draw_text_block(pixmap, fs, swash, node.prop("title"), r.x + 76.0, r.y + 11.0, 13.5, 1.25, true, false, false, None, theme.color("baseContent", "#0f172a"), None, theme.color("primary", "#2563eb"), scale);
            let sub = node.prop("subtitle");
            if !sub.is_empty() {
                let (tw, _) = TextMetricsHelper::measure(fs, node.prop("title"), 13.5, 1.25, true, false, false, None);
                draw_text_block(pixmap, fs, swash, sub, r.x + 88.0 + tw, r.y + 12.0, 12.0, 1.25, false, false, false, None, theme.color("muted", "#64748b"), None, theme.color("primary", "#2563eb"), scale);
            }
        }
        "CommandBar" | "Toolbar" | "Menubar" => {
            let bg = theme.color("base100", "#ffffff").with_alpha(0.92);
            let border = theme.color("base300", "#e2e8f0");
            draw_shadow(pixmap, r, 10.0, 1.5, scale, theme.is_dark());
            fill_round_rect(pixmap, r, 10.0, bg, scale);
            stroke_round_rect(pixmap, r, 10.0, 1.0, border, scale);
            let items = node.prop("items");
            if !items.is_empty() {
                let mut cx = r.x + 12.0;
                for it in items.split(',').filter(|s| !s.trim().is_empty()) {
                    let lbl = it.trim();
                    let (tw, _) = TextMetricsHelper::measure(fs, lbl, 13.0, 1.25, false, true, false, None);
                    draw_text_block(pixmap, fs, swash, lbl, cx, r.y + 13.0, 13.0, 1.25, false, true, false, None, theme.color("baseContent", "#0f172a"), None, theme.color("primary", "#2563eb"), scale);
                    cx += tw + 18.0;
                }
            }
            for c in &node.children { paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass); }
        }
        "NavigationView" | "AppShell" | "Sidebar" => {
            let rail_w = if r.w >= 760.0 { 220.0 } else { 0.0 };
            let primary = theme.color("primary", "#2563eb");
            if rail_w > 0.0 {
                let mica_top = Rgba::blend(theme.color("base200", "#f8fafc"), primary, if theme.is_dark() { 0.09 } else { 0.045 });
                let rail_r = Rect { x: r.x, y: r.y, w: rail_w, h: r.h };
                fill_vertical_gradient(pixmap, rail_r, 0.0, mica_top, theme.color("base200", "#f8fafc"), scale);
                fill_round_rect(pixmap, Rect { x: r.x + rail_w - 1.0, y: r.y, w: 1.0, h: r.h }, 0.0, theme.color("base300", "#e2e8f0"), scale);

                let mut iy = r.y + 18.0;
                let title = node.prop("title");
                if !title.is_empty() {
                    draw_text_block(pixmap, fs, swash, title, r.x + 18.0, iy, 15.0, 1.25, true, false, false, Some(rail_w - 32.0), theme.color("baseContent", "#0f172a"), None, primary, scale);
                    iy += 34.0;
                }
                let active = node.prop("active");
                for raw_item in node.prop("items").split(',').filter(|s| !s.trim().is_empty()) {
                    let lbl = raw_item.trim();
                    let is_act = lbl.eq_ignore_ascii_case(active);
                    let ir = Rect { x: r.x + 10.0, y: iy, w: rail_w - 20.0, h: 34.0 };
                    if is_act {
                        fill_round_rect(pixmap, ir, 8.0, Rgba::blend(theme.color("base100", "#ffffff"), primary, if theme.is_dark() { 0.22 } else { 0.12 }), scale);
                        // Win11 vertical active indicator pill!
                        fill_round_rect(pixmap, Rect { x: ir.x + 2.0, y: ir.y + 8.0, w: 3.0, h: 18.0 }, 2.0, primary, scale);
                    }
                    let fg = if is_act { primary } else { theme.color("muted", "#64748b") };
                    draw_text_block(pixmap, fs, swash, lbl, ir.x + 14.0, ir.y + 8.0, 13.5, 1.3, false, is_act, false, Some(ir.w - 22.0), fg, None, primary, scale);
                    iy += 38.0;
                }
            }
            for c in &node.children { paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass); }
        }
        "SegmentedControl" | "ToggleGroup" => {
            let primary = theme.color("primary", "#2563eb");
            fill_round_rect(pixmap, r, 10.0, theme.color("base200", "#f1f5f9"), scale);
            stroke_round_rect(pixmap, r, 10.0, 1.0, theme.color("base300", "#e2e8f0"), scale);
            let opts: Vec<&str> = node.prop("options").split(',').map(str::trim).filter(|s| !s.is_empty()).collect();
            let val = node.prop("value");
            let n = opts.len().max(1) as f32;
            let seg_w = (r.w - 6.0) / n;
            for (idx, lbl) in opts.iter().enumerate() {
                let active = (val.is_empty() && idx == 0) || lbl.eq_ignore_ascii_case(val);
                let sr = Rect { x: r.x + 3.0 + (idx as f32) * seg_w, y: r.y + 3.0, w: seg_w, h: r.h - 6.0 };
                if active {
                    draw_shadow(pixmap, sr, 7.0, 1.0, scale, theme.is_dark());
                    fill_round_rect(pixmap, sr, 7.0, theme.color("base100", "#ffffff"), scale);
                }
                let (tw, th) = TextMetricsHelper::measure(fs, lbl, 13.0, 1.2, false, true, false, None);
                let fg = if active { theme.color("baseContent", "#0f172a") } else { theme.color("muted", "#64748b") };
                draw_text_block(pixmap, fs, swash, lbl, sr.x + (sr.w - tw) * 0.5, sr.y + (sr.h - th) * 0.5, 13.0, 1.2, false, true, false, None, fg, None, primary, scale);
            }
        }
        "Tabs" | "TabView" | "Pivot" => {
            let primary = theme.color("primary", "#2563eb");
            fill_round_rect(pixmap, Rect { x: r.x, y: r.y + 36.0, w: r.w, h: 1.0 }, 0.0, theme.color("base300", "#e2e8f0"), scale);
            let tabs: Vec<&str> = node.prop("tabs").split(',').map(str::trim).filter(|s| !s.is_empty()).collect();
            let active = node.prop("active");
            let mut cx = r.x;
            for (idx, lbl) in tabs.iter().enumerate() {
                let is_act = (active.is_empty() && idx == 0) || lbl.eq_ignore_ascii_case(active);
                let (tw, _) = TextMetricsHelper::measure(fs, lbl, 13.5, 1.25, false, true, false, None);
                let tab_w = tw + 24.0;
                let fg = if is_act { primary } else { theme.color("muted", "#64748b") };
                draw_text_block(pixmap, fs, swash, lbl, cx + 12.0, r.y + 9.0, 13.5, 1.25, false, true, false, None, fg, None, primary, scale);
                if is_act {
                    fill_round_rect(pixmap, Rect { x: cx + 6.0, y: r.y + 34.0, w: tab_w - 12.0, h: 2.5 }, 2.0, primary, scale);
                }
                cx += tab_w;
            }
            let active_idx = tabs.iter().position(|t| t.eq_ignore_ascii_case(active)).unwrap_or(0);
            for (i, c) in node.children.iter().enumerate() {
                if node.children.len() > 1 && i != active_idx { continue; }
                paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass);
            }
        }
        "TabBar" | "BottomNav" => {
            let primary = theme.color("primary", "#2563eb");
            fill_round_rect(pixmap, r, 12.0, theme.color("base100", "#ffffff").with_alpha(0.92), scale);
            stroke_round_rect(pixmap, r, 12.0, 1.0, theme.color("base300", "#e2e8f0"), scale);
            let items: Vec<&str> = node.prop("items").split(',').map(str::trim).filter(|s| !s.is_empty()).collect();
            let active = node.prop("active");
            let n = items.len().max(1) as f32;
            let iw = r.w / n;
            for (idx, lbl) in items.iter().enumerate() {
                let is_act = (active.is_empty() && idx == 0) || lbl.eq_ignore_ascii_case(active);
                let cx = r.x + (idx as f32) * iw;
                if is_act {
                    fill_round_rect(pixmap, Rect { x: cx + 10.0, y: r.y + 8.0, w: iw - 20.0, h: r.h - 16.0 }, 10.0, Rgba::blend(theme.color("base100", "#ffffff"), primary, 0.13), scale);
                }
                let (tw, th) = TextMetricsHelper::measure(fs, lbl, 12.5, 1.2, false, true, false, None);
                let fg = if is_act { primary } else { theme.color("muted", "#64748b") };
                draw_text_block(pixmap, fs, swash, lbl, cx + (iw - tw) * 0.5, r.y + (r.h - th) * 0.5, 12.5, 1.2, false, true, false, None, fg, None, primary, scale);
            }
        }
        "BreadcrumbBar" | "Breadcrumbs" => {
            let items: Vec<&str> = node.prop("items").split(',').map(str::trim).filter(|s| !s.is_empty()).collect();
            let mut cx = r.x;
            for (idx, lbl) in items.iter().enumerate() {
                if idx > 0 {
                    draw_text_block(pixmap, fs, swash, "›", cx, r.y + 4.0, 13.5, 1.25, false, false, false, None, theme.color("muted", "#94a3b8"), None, theme.color("primary", "#2563eb"), scale);
                    cx += 14.0;
                }
                let is_last = idx + 1 == items.len();
                let fg = if is_last { theme.color("baseContent", "#0f172a") } else { theme.color("muted", "#64748b") };
                let (tw, _) = TextMetricsHelper::measure(fs, lbl, 13.5, 1.25, false, is_last, false, None);
                draw_text_block(pixmap, fs, swash, lbl, cx, r.y + 4.0, 13.5, 1.25, false, is_last, false, None, fg, None, theme.color("primary", "#2563eb"), scale);
                cx += tw + 10.0;
            }
        }
        "Switch" => {
            let checked = node.prop("checked") == "true";
            let primary = theme.color("primary", "#2563eb");
            let tr = Rect { x: r.x, y: r.y + 3.0, w: 44.0, h: 24.0 };
            fill_round_rect(pixmap, tr, 999.0, if checked { primary } else { theme.color("base300", "#cbd5e1") }, scale);
            let kx = if checked { tr.x + 22.0 } else { tr.x + 2.0 };
            fill_round_rect(pixmap, Rect { x: kx, y: tr.y + 2.0, w: 20.0, h: 20.0 }, 999.0, Rgba::WHITE, scale);
            draw_text_block(pixmap, fs, swash, node.prop("label"), r.x + 54.0, r.y + 6.0, 13.5, 1.3, false, false, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
        }
        "Checkbox" => {
            let checked = node.prop("checked") == "true";
            let primary = theme.color("primary", "#2563eb");
            let br = Rect { x: r.x, y: r.y + 5.0, w: 19.0, h: 19.0 };
            if checked {
                fill_round_rect(pixmap, br, 5.0, primary, scale);
                svg::draw_icon(pixmap, "check", (br.x + 3.0) * scale, (br.y + 3.0) * scale, 13.0 * scale, Rgba::WHITE, 2.2 * scale);
            } else {
                fill_round_rect(pixmap, br, 5.0, theme.color("base100", "#ffffff"), scale);
                stroke_round_rect(pixmap, br, 5.0, 1.5, theme.color("base300", "#cbd5e1"), scale);
            }
            draw_text_block(pixmap, fs, swash, node.prop("label"), r.x + 28.0, r.y + 5.0, 13.5, 1.3, false, false, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
        }
        "Slider" => {
            let primary = theme.color("primary", "#2563eb");
            let mut ty = r.y + 10.0;
            if !node.prop("label").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("label"), r.x, r.y, 13.0, 1.3, false, true, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
                ty = r.y + 30.0;
            }
            let min_v: f32 = node.prop("min").parse::<f32>().unwrap_or(0.0);
            let max_v: f32 = node.prop("max").parse::<f32>().unwrap_or(100.0).max(min_v + 1.0);
            let val: f32 = node.prop("value").parse::<f32>().unwrap_or(60.0);
            let frac = ((val - min_v) / (max_v - min_v)).clamp(0.0, 1.0);
            fill_round_rect(pixmap, Rect { x: r.x, y: ty, w: r.w, h: 6.0 }, 3.0, theme.color("base300", "#e2e8f0"), scale);
            fill_round_rect(pixmap, Rect { x: r.x, y: ty, w: r.w * frac, h: 6.0 }, 3.0, primary, scale);
            let thumb_x = r.x + r.w * frac;
            fill_circle(pixmap, thumb_x, ty + 3.0, 9.0, Rgba::WHITE, scale);
            stroke_round_rect(pixmap, Rect { x: thumb_x - 9.0, y: ty - 6.0, w: 18.0, h: 18.0 }, 9.0, 2.0, primary, scale);
        }
        "TextArea" | "TextEditor" => {
            let primary = theme.color("primary", "#3e63dd");
            let mut by = r.y;
            if !node.prop("label").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("label"), r.x, r.y, 13.0, 1.3, false, true, false, None, theme.color("baseContent", "#1c2024"), None, primary, scale);
                by += 26.0;
            }
            let br = Rect { x: r.x, y: by, w: r.w, h: (r.h - (by - r.y)).max(76.0) };
            fill_round_rect(pixmap, br, 10.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, br, 10.0, 1.0, if node.interaction.focused { primary } else { theme.color("base300", "#d9d9e0") }, scale);
            let val = node.el_ref.borrow().value().to_string();
            let shown = if val.is_empty() { node.prop("placeholder") } else { val.as_str() };
            let fg = if val.is_empty() { theme.color("muted", "#60646c") } else { theme.color("baseContent", "#1c2024") };
            draw_text_block(pixmap, fs, swash, shown, br.x + 14.0, br.y + 12.0, 14.0, 1.55, false, false, false, Some((br.w - 28.0).max(60.0)), fg, None, primary, scale);
        }
        "RichTextArea" | "RichEditBox" | "RichTextEditor" => {
            let primary = theme.color("primary", "#3e63dd");
            let mut by = r.y;
            if !node.prop("label").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("label"), r.x, r.y, 13.0, 1.3, false, true, false, None, theme.color("baseContent", "#1c2024"), None, primary, scale);
                by += 26.0;
            }
            let br = Rect { x: r.x, y: by, w: r.w, h: (r.h - (by - r.y)).max(118.0) };
            fill_round_rect(pixmap, br, 10.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, br, 10.0, 1.0, if node.interaction.focused { primary } else { theme.color("base300", "#d9d9e0") }, scale);
            let tb = Rect { x: br.x + 1.0, y: br.y + 1.0, w: (br.w - 2.0).max(1.0), h: 36.0 };
            fill_round_rect(pixmap, tb, 9.0, theme.color("base200", "#f9f9fb"), scale);
            fill_round_rect(pixmap, Rect { x: br.x, y: br.y + 37.0, w: br.w, h: 1.0 }, 0.0, theme.color("base300", "#d9d9e0"), scale);
            let mut tx = br.x + 12.0;
            for tool in ["B", "I", "U", "</>", "• List", "Clear"] {
                let (tw, _) = TextMetricsHelper::measure(fs, tool, 12.5, 1.2, false, true, false, None);
                draw_text_block(pixmap, fs, swash, tool, tx, br.y + 10.0, 12.5, 1.2, false, true, false, None, theme.color("muted", "#60646c"), None, primary, scale);
                tx += tw + 16.0;
            }
            let val = node.el_ref.borrow().value().to_string();
            let shown = if val.is_empty() { node.prop("placeholder") } else { val.as_str() };
            let fg = if val.is_empty() { theme.color("muted", "#60646c") } else { theme.color("baseContent", "#1c2024") };
            draw_text_block(pixmap, fs, swash, shown, br.x + 16.0, br.y + 50.0, 14.0, 1.58, false, false, false, Some((br.w - 32.0).max(60.0)), fg, None, primary, scale);
        }
        "NumberBox" | "Stepper" => {
            let primary = theme.color("primary", "#2563eb");
            let mut by = r.y;
            if !node.prop("label").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("label"), r.x, r.y, 13.0, 1.3, false, true, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
                by += 24.0;
            }
            let box_r = Rect { x: r.x, y: by, w: r.w, h: 38.0 };
            fill_round_rect(pixmap, box_r, 9.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, box_r, 9.0, 1.0, theme.color("base300", "#cbd5e1"), scale);
            draw_text_block(pixmap, fs, swash, node.prop_or("value", "0"), box_r.x + 12.0, box_r.y + 10.0, 14.0, 1.25, false, true, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
            // Stepper − / + dividers
            let d1 = box_r.x + box_r.w - 72.0;
            let d2 = box_r.x + box_r.w - 36.0;
            fill_round_rect(pixmap, Rect { x: d1, y: box_r.y, w: 1.0, h: box_r.h }, 0.0, theme.color("base300", "#cbd5e1"), scale);
            fill_round_rect(pixmap, Rect { x: d2, y: box_r.y, w: 1.0, h: box_r.h }, 0.0, theme.color("base300", "#cbd5e1"), scale);
            draw_text_block(pixmap, fs, swash, "−", d1 + 13.0, box_r.y + 9.0, 15.0, 1.2, true, false, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
            draw_text_block(pixmap, fs, swash, "+", d2 + 13.0, box_r.y + 9.0, 15.0, 1.2, true, false, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
        }
        "Rating" | "RatingControl" => {
            let max_s: usize = node.prop("max").parse().unwrap_or(5);
            let val: usize = node.prop("value").parse().unwrap_or(4);
            let on_col = theme.color("warning", "#d97706");
            let off_col = theme.color("base300", "#cbd5e1");
            for i in 0..max_s {
                draw_text_block(pixmap, fs, swash, "★", r.x + (i as f32) * 24.0, r.y + 2.0, 20.0, 1.2, true, false, false, None, if i < val { on_col } else { off_col }, None, on_col, scale);
            }
        }
        "Accordion" | "Expander" | "DisclosureGroup" => {
            let primary = theme.color("primary", "#2563eb");
            fill_round_rect(pixmap, r, 10.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, r, 10.0, 1.0, theme.color("base300", "#e2e8f0"), scale);
            let title = node.prop_or("title", node.prop_or("header", "Details"));
            draw_text_block(pixmap, fs, swash, title, r.x + 16.0, r.y + 13.0, 14.0, 1.3, false, true, false, Some(r.w - 50.0), theme.color("baseContent", "#0f172a"), None, primary, scale);
            svg::draw_icon(pixmap, "chevron-down", (r.x + r.w - 30.0) * scale, (r.y + 15.0) * scale, 16.0 * scale, theme.color("muted", "#64748b"), 1.8 * scale);
            if node.prop("open") != "false" {
                fill_round_rect(pixmap, Rect { x: r.x, y: r.y + 44.0, w: r.w, h: 1.0 }, 0.0, theme.color("base300", "#e2e8f0"), scale);
                if !node.prop("text").is_empty() {
                    draw_text_block(pixmap, fs, swash, node.prop("text"), r.x + 16.0, r.y + 54.0, 13.5, 1.48, false, false, false, Some((r.w - 32.0).max(80.0)), theme.color("muted", "#64748b"), None, primary, scale);
                }
                for c in &node.children { paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass); }
            }
        }
        "TreeView" => {
            let mut cy = r.y + 6.0;
            for item in node.prop("items").split(',').map(str::trim).filter(|s| !s.is_empty()) {
                draw_text_block(pixmap, fs, swash, &format!("▸  {item}"), r.x + 8.0, cy, 13.5, 1.35, false, false, false, Some(r.w - 16.0), theme.color("baseContent", "#0f172a"), None, theme.color("primary", "#2563eb"), scale);
                cy += 28.0;
            }
        }
        "DataList" | "KeyValueList" => {
            let mut cy = r.y + 2.0;
            for entry in node.prop("items").split(',') {
                if let Some((k, v)) = entry.split_once(':') {
                    draw_text_block(pixmap, fs, swash, k.trim(), r.x, cy, 13.0, 1.35, false, false, false, Some(130.0), theme.color("muted", "#64748b"), None, theme.color("primary", "#2563eb"), scale);
                    draw_text_block(pixmap, fs, swash, v.trim(), r.x + 140.0, cy, 13.0, 1.35, false, true, false, Some((r.w - 140.0).max(60.0)), theme.color("baseContent", "#0f172a"), None, theme.color("primary", "#2563eb"), scale);
                    cy += 27.0;
                }
            }
        }
        "Avatar" | "PersonPicture" => {
            let primary = theme.color("primary", "#2563eb");
            fill_round_rect(pixmap, r, 999.0, Rgba::blend(theme.color("base100", "#ffffff"), primary, 0.16), scale);
            stroke_round_rect(pixmap, r, 999.0, 1.0, theme.color("base300", "#e2e8f0"), scale);
            let name = node.prop_or("name", node.prop_or("fallback", "A"));
            let init: String = name.split_whitespace().take(2).filter_map(|w| w.chars().next()).collect::<String>().to_uppercase();
            let (tw, th) = TextMetricsHelper::measure(fs, &init, 14.0, 1.2, true, false, false, None);
            draw_text_block(pixmap, fs, swash, &init, r.x + (r.w - tw) * 0.5, r.y + (r.h - th) * 0.5, 14.0, 1.2, true, false, false, None, primary, None, primary, scale);
        }
        "Kbd" => {
            fill_round_rect(pixmap, r, 5.0, theme.color("base200", "#f1f5f9"), scale);
            stroke_round_rect(pixmap, r, 5.0, 1.0, theme.color("base300", "#cbd5e1"), scale);
            let txt = node.prop_or("text", node.prop("keys"));
            draw_text_block(pixmap, fs, swash, txt, r.x + 7.0, r.y + 4.0, 11.5, 1.2, false, true, true, None, theme.color("baseContent", "#0f172a"), None, theme.color("primary", "#2563eb"), scale);
        }
        "Quote" | "Blockquote" => {
            fill_round_rect(pixmap, Rect { x: r.x, y: r.y + 2.0, w: 3.0, h: (r.h - 4.0).max(16.0) }, 2.0, theme.color("primary", "#2563eb"), scale);
            draw_text_block(pixmap, fs, swash, node.prop("text"), r.x + 14.0, r.y + 4.0, 14.0, 1.5, false, false, false, Some((r.w - 16.0).max(80.0)), theme.color("muted", "#64748b"), None, theme.color("primary", "#2563eb"), scale);
        }
        "Separator" | "Divider" => {
            fill_round_rect(pixmap, Rect { x: r.x, y: r.y + 5.5, w: r.w, h: 1.0 }, 0.0, theme.color("base300", "#e2e8f0"), scale);
        }
        "PipsPager" | "Pagination" => {
            let count: usize = node.prop("count").parse().unwrap_or(5);
            let active: usize = node.prop("active").parse().unwrap_or(0);
            let mut px = r.x;
            for i in 0..count {
                let w = if i == active { 20.0 } else { 8.0 };
                let col = if i == active { theme.color("primary", "#2563eb") } else { theme.color("base300", "#cbd5e1") };
                fill_round_rect(pixmap, Rect { x: px, y: r.y + 6.0, w, h: 8.0 }, 4.0, col, scale);
                px += w + 7.0;
            }
        }
        "Gauge" => {
            let primary = theme.color("primary", "#2563eb");
            fill_round_rect(pixmap, r, 14.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, r, 14.0, 1.0, theme.color("base300", "#e2e8f0"), scale);
            let val: f32 = node.prop("value").parse::<f32>().unwrap_or(72.0);
            let max_v: f32 = node.prop("max").parse::<f32>().unwrap_or(100.0).max(1.0);
            let pct = ((val / max_v) * 100.0).clamp(0.0, 100.0).round() as i32;
            let pct_s = format!("{pct}%");
            let (tw, _) = TextMetricsHelper::measure(fs, &pct_s, 24.0, 1.2, true, false, false, None);
            draw_text_block(pixmap, fs, swash, &pct_s, r.x + (r.w - tw) * 0.5, r.y + 28.0, 24.0, 1.2, true, false, false, None, primary, None, primary, scale);
            let lbl = node.prop("label");
            if !lbl.is_empty() {
                let (lw, _) = TextMetricsHelper::measure(fs, lbl, 11.5, 1.2, false, true, false, None);
                draw_text_block(pixmap, fs, swash, lbl, r.x + (r.w - lw) * 0.5, r.y + 64.0, 11.5, 1.2, false, true, false, None, theme.color("muted", "#64748b"), None, primary, scale);
            }
        }
        "Skeleton" => {
            fill_round_rect(pixmap, r, 6.0, theme.color("base300", "#e2e8f0"), scale);
        }
        "SplitButton" => {
            let primary = if node.prop("variant").contains("secondary") { theme.color("secondary", "#7c3aed") } else { theme.color("primary", "#2563eb") };
            let fg = theme.color("primaryContent", "#ffffff");
            draw_shadow(pixmap, r, 9.0, 1.5, scale, theme.is_dark());
            fill_round_rect(pixmap, r, 9.0, primary, scale);
            let div_x = r.x + r.w - 30.0;
            fill_round_rect(pixmap, Rect { x: div_x, y: r.y + 5.0, w: 1.0, h: r.h - 10.0 }, 0.0, fg.with_alpha(0.32), scale);
            let lbl = node.prop_or("text", node.prop_or("label", "Action"));
            draw_text_block(pixmap, fs, swash, lbl, r.x + 14.0, r.y + 9.0, 13.5, 1.25, false, true, false, None, fg, None, primary, scale);
            svg::draw_icon(pixmap, "chevron-down", (div_x + 8.0) * scale, (r.y + 11.0) * scale, 14.0 * scale, fg, 2.0 * scale);
        }
        "DropDownButton" => {
            let primary = theme.color("primary", "#2563eb");
            fill_round_rect(pixmap, r, 9.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, r, 9.0, 1.0, theme.color("base300", "#cbd5e1"), scale);
            let lbl = node.prop_or("text", node.prop_or("label", "Options"));
            draw_text_block(pixmap, fs, swash, lbl, r.x + 12.0, r.y + 9.0, 13.5, 1.25, false, true, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
            svg::draw_icon(pixmap, "chevron-down", (r.x + r.w - 24.0) * scale, (r.y + 11.0) * scale, 14.0 * scale, theme.color("muted", "#64748b"), 1.8 * scale);
        }
        "AutoSuggestBox" | "SearchField" | "CommandPalette" => {
            let primary = theme.color("primary", "#2563eb");
            let mut by = r.y;
            if !node.prop("label").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("label"), r.x, r.y, 13.0, 1.3, false, true, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
                by += 24.0;
            }
            let br = Rect { x: r.x, y: by, w: r.w, h: 38.0 };
            fill_round_rect(pixmap, br, 9.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, br, 9.0, 1.0, theme.color("base300", "#cbd5e1"), scale);
            svg::draw_icon(pixmap, "search", (br.x + 11.0) * scale, (br.y + 11.0) * scale, 15.0 * scale, theme.color("muted", "#64748b"), 1.8 * scale);
            let txt = node.prop_or("value", node.prop_or("placeholder", "Search commands..."));
            let fg = if node.prop("value").is_empty() { theme.color("muted", "#94a3b8") } else { theme.color("baseContent", "#0f172a") };
            draw_text_block(pixmap, fs, swash, txt, br.x + 34.0, br.y + 10.0, 13.5, 1.25, false, false, false, Some((br.w - 92.0).max(60.0)), fg, None, primary, scale);
            let sc = node.prop("shortcut");
            if !sc.is_empty() {
                let (sw, _) = TextMetricsHelper::measure(fs, sc, 11.0, 1.2, false, true, true, None);
                let kr = Rect { x: br.x + br.w - sw - 22.0, y: br.y + 8.0, w: sw + 14.0, h: 22.0 };
                fill_round_rect(pixmap, kr, 5.0, theme.color("base200", "#f1f5f9"), scale);
                stroke_round_rect(pixmap, kr, 5.0, 1.0, theme.color("base300", "#cbd5e1"), scale);
                draw_text_block(pixmap, fs, swash, sc, kr.x + 7.0, kr.y + 3.5, 11.0, 1.2, false, true, true, None, theme.color("muted", "#64748b"), None, primary, scale);
            }
        }
        "DatePicker" | "TimePicker" | "CalendarDatePicker" => {
            let primary = theme.color("primary", "#2563eb");
            let mut by = r.y;
            if !node.prop("label").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("label"), r.x, r.y, 13.0, 1.3, false, true, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
                by += 24.0;
            }
            let br = Rect { x: r.x, y: by, w: r.w, h: 38.0 };
            fill_round_rect(pixmap, br, 9.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, br, 9.0, 1.0, theme.color("base300", "#cbd5e1"), scale);
            draw_text_block(pixmap, fs, swash, node.prop_or("value", "2026-11-27"), br.x + 12.0, br.y + 10.0, 13.5, 1.25, false, true, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
            svg::draw_icon(pixmap, "chevron-down", (br.x + br.w - 24.0) * scale, (br.y + 12.0) * scale, 14.0 * scale, theme.color("muted", "#64748b"), 1.8 * scale);
        }
        "ColorPicker" => {
            let primary = theme.color("primary", "#2563eb");
            let mut cy = r.y;
            if !node.prop("label").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("label"), r.x, r.y, 13.0, 1.3, false, true, false, None, theme.color("baseContent", "#0f172a"), None, primary, scale);
                cy += 24.0;
            }
            let current = node.prop_or("value", "#2563eb");
            let swatches = node.prop_or("swatches", "#2563eb,#7c3aed,#0ea5e9,#16a34a,#d97706,#dc2626");
            let mut sx = r.x;
            for raw_hex in swatches.split(',').map(str::trim).filter(|s| !s.is_empty()) {
                let col = Rgba::parse(raw_hex, primary);
                let active = raw_hex.eq_ignore_ascii_case(current);
                if active {
                    stroke_round_rect(pixmap, Rect { x: sx - 2.5, y: cy - 2.5, w: 29.0, h: 29.0 }, 999.0, 2.0, col, scale);
                }
                fill_round_rect(pixmap, Rect { x: sx, y: cy, w: 24.0, h: 24.0 }, 999.0, col, scale);
                sx += 32.0;
            }
            draw_text_block(pixmap, fs, swash, current, sx + 6.0, cy + 4.0, 12.5, 1.25, false, true, true, None, theme.color("muted", "#64748b"), None, primary, scale);
        }
        "Form" | "FieldGroup" | "SettingsGroup" => {
            fill_round_rect(pixmap, r, 12.0, theme.color("base200", "#f8fafc"), scale);
            stroke_round_rect(pixmap, r, 12.0, 1.0, theme.color("base300", "#e2e8f0"), scale);
            let mut cy = r.y + 16.0;
            if !node.prop("title").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("title"), r.x + 18.0, cy, 14.5, 1.25, true, false, false, Some(r.w - 36.0), theme.color("baseContent", "#0f172a"), None, theme.color("primary", "#2563eb"), scale);
                cy += 22.0;
            }
            if !node.prop("description").is_empty() {
                draw_text_block(pixmap, fs, swash, node.prop("description"), r.x + 18.0, cy, 12.5, 1.35, false, false, false, Some(r.w - 36.0), theme.color("muted", "#64748b"), None, theme.color("primary", "#2563eb"), scale);
            }
            for c in &node.children { paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass); }
        }
        "TeachingTip" | "PopoverTip" => {
            let primary = theme.color("primary", "#2563eb");
            let bg = Rgba::blend(theme.color("base100", "#ffffff"), primary, if theme.is_dark() { 0.14 } else { 0.06 });
            draw_shadow(pixmap, r, 12.0, 3.0, scale, theme.is_dark());
            fill_round_rect(pixmap, r, 12.0, bg, scale);
            stroke_round_rect(pixmap, r, 12.0, 1.0, primary.with_alpha(0.45), scale);
            svg::draw_icon(pixmap, "info", (r.x + 14.0) * scale, (r.y + 14.0) * scale, 16.0 * scale, primary, 1.8 * scale);
            draw_text_block(pixmap, fs, swash, node.prop_or("title", "Tip"), r.x + 38.0, r.y + 13.0, 14.0, 1.25, true, false, false, Some(r.w - 64.0), theme.color("baseContent", "#0f172a"), None, primary, scale);
            draw_text_block(pixmap, fs, swash, node.prop("text"), r.x + 16.0, r.y + 40.0, 13.0, 1.48, false, false, false, Some((r.w - 32.0).max(80.0)), theme.color("muted", "#64748b"), None, primary, scale);
            let act = node.prop("actionText");
            if !act.is_empty() {
                let (aw, _) = TextMetricsHelper::measure(fs, act, 12.5, 1.2, false, true, false, None);
                let br = Rect { x: r.x + r.w - aw - 36.0, y: r.y + r.h - 40.0, w: aw + 22.0, h: 28.0 };
                fill_round_rect(pixmap, br, 7.0, primary, scale);
                draw_text_block(pixmap, fs, swash, act, br.x + 11.0, br.y + 6.0, 12.5, 1.2, false, true, false, None, theme.color("primaryContent", "#ffffff"), None, primary, scale);
            }
        }
        "Toast" | "Notification" => {
            let sem = if node.prop("variant").contains("success") { theme.color("success", "#16a34a") }
                else if node.prop("variant").contains("error") { theme.color("error", "#dc2626") }
                else { theme.color("primary", "#2563eb") };
            draw_shadow(pixmap, r, 12.0, 3.0, scale, theme.is_dark());
            fill_round_rect(pixmap, r, 12.0, theme.color("base100", "#ffffff"), scale);
            stroke_round_rect(pixmap, r, 12.0, 1.0, sem.with_alpha(0.45), scale);
            fill_round_rect(pixmap, Rect { x: r.x + 1.0, y: r.y + 10.0, w: 3.5, h: (r.h - 20.0).max(16.0) }, 2.0, sem, scale);
            svg::draw_icon(pixmap, "check-circle", (r.x + 14.0) * scale, (r.y + 16.0) * scale, 18.0 * scale, sem, 1.9 * scale);
            draw_text_block(pixmap, fs, swash, node.prop_or("title", "Notification"), r.x + 42.0, r.y + 11.0, 13.5, 1.25, true, false, false, Some((r.w - 130.0).max(80.0)), theme.color("baseContent", "#0f172a"), None, sem, scale);
            draw_text_block(pixmap, fs, swash, node.prop("text"), r.x + 42.0, r.y + 31.0, 12.5, 1.35, false, false, false, Some((r.w - 130.0).max(80.0)), theme.color("muted", "#64748b"), None, sem, scale);
            let act = node.prop("actionText");
            if !act.is_empty() {
                let (aw, _) = TextMetricsHelper::measure(fs, act, 12.0, 1.2, false, true, false, None);
                let br = Rect { x: r.x + r.w - aw - 30.0, y: r.y + (r.h - 26.0) * 0.5, w: aw + 18.0, h: 26.0 };
                fill_round_rect(pixmap, br, 7.0, Rgba::blend(theme.color("base100", "#ffffff"), sem, 0.14), scale);
                draw_text_block(pixmap, fs, swash, act, br.x + 9.0, br.y + 5.0, 12.0, 1.2, false, true, false, None, sem, None, sem, scale);
            }
        }
        "HoverCard" => {
            let primary = theme.color("primary", "#2563eb");
            let lbl = node.prop_or("triggerText", node.prop_or("label", "@aloft"));
            draw_text_block(pixmap, fs, swash, lbl, r.x, r.y + 3.0, 13.5, 1.25, false, true, false, None, primary, None, primary, scale);
        }
        _ => {
            if let Some(bg) = node.style.bg {
                fill_round_rect(pixmap, r, node.style.radius, bg, scale);
            }
            for c in &node.children {
                paint_node(pixmap, c, theme, state, scroll_y, scale, fs, swash, is_sticky_pass);
            }
        }
    }
}

fn draw_text_block(
    pixmap: &mut Pixmap,
    fs: &mut FontSystem,
    swash: &mut SwashCache,
    text: &str,
    x: f32,
    y: f32,
    font_size: f32,
    line_height_mult: f32,
    bold: bool,
    semibold: bool,
    mono: bool,
    max_width: Option<f32>,
    color: Rgba,
    selection: Option<(usize, usize)>,
    sel_color: Rgba,
    scale: f32,
) {
    if text.is_empty() { return; }
    let buf: Buffer = TextMetricsHelper::make_buffer(
        fs, text, font_size * scale, line_height_mult, bold, semibold, mono, max_width.map(|w| w * scale),
    );
    let ox = x * scale;
    let oy = y * scale;

    // Optional browser-like selection highlight background
    if let Some((s_start, s_end)) = selection {
        if s_end > s_start {
            let hl = sel_color.with_alpha(0.28);
            let lh = (font_size * line_height_mult * scale).max(font_size * scale + 4.0);
            for run in buf.layout_runs() {
                let mut x0: Option<f32> = None;
                let mut x1: f32 = 0.0;
                for glyph in run.glyphs.iter() {
                    if glyph.start >= s_start && glyph.start < s_end {
                        x0 = Some(x0.map(|v| v.min(glyph.x)).unwrap_or(glyph.x));
                        x1 = x1.max(glyph.x + glyph.w);
                    }
                }
                if let Some(left) = x0 {
                    fill_round_rect(
                        pixmap,
                        Rect { x: (ox + left) / scale, y: (oy + run.line_top) / scale, w: (x1 - left) / scale, h: lh / scale },
                        3.0,
                        hl,
                        scale,
                    );
                }
            }
        }
    }

    let pw = pixmap.width() as i32;
    let ph = pixmap.height() as i32;
    let pixels = pixmap.pixels_mut();
    let fg = color.to_cosmic();

    buf.draw(fs, swash, fg, |gx, gy, w, h, c| {
        if c.a() == 0 { return; }
        let px0 = ox.round() as i32 + gx;
        let py0 = oy.round() as i32 + gy;
        let sa = (c.a() as u32) * (color.a as u32) / 255;
        if sa == 0 { return; }
        let sr = c.r() as u32;
        let sg = c.g() as u32;
        let sb = c.b() as u32;

        for dy in 0..(h as i32) {
            let py = py0 + dy;
            if py < 0 || py >= ph { continue; }
            for dx in 0..(w as i32) {
                let px = px0 + dx;
                if px < 0 || px >= pw { continue; }
                let idx = (py as usize) * (pw as usize) + (px as usize);
                let dst = pixels[idx];
                let inv = 255 - sa;
                let out_r = ((sr * sa + (dst.red() as u32) * inv) / 255) as u8;
                let out_g = ((sg * sa + (dst.green() as u32) * inv) / 255) as u8;
                let out_b = ((sb * sa + (dst.blue() as u32) * inv) / 255) as u8;
                let out_a = (sa + ((dst.alpha() as u32) * inv) / 255).min(255) as u8;
                if let Some(pm) = tiny_skia::PremultipliedColorU8::from_rgba(out_r, out_g, out_b, out_a) {
                    pixels[idx] = pm;
                }
            }
        }
    });
}

fn rounded_rect_path(r: Rect, radius: f32) -> Option<Path> {
    if r.w <= 0.0 || r.h <= 0.0 { return None; }
    let rad = radius.min(r.w * 0.5).min(r.h * 0.5).max(0.0);
    let mut pb = PathBuilder::new();
    if rad <= 0.5 {
        pb.push_rect(tiny_skia::Rect::from_xywh(r.x, r.y, r.w, r.h)?);
        return pb.finish();
    }
    let k = 0.5522848 * rad;
    let (x, y, w, h) = (r.x, r.y, r.w, r.h);
    pb.move_to(x + rad, y);
    pb.line_to(x + w - rad, y);
    pb.cubic_to(x + w - rad + k, y, x + w, y + rad - k, x + w, y + rad);
    pb.line_to(x + w, y + h - rad);
    pb.cubic_to(x + w, y + h - rad + k, x + w - rad + k, y + h, x + w - rad, y + h);
    pb.line_to(x + rad, y + h);
    pb.cubic_to(x + rad - k, y + h, x, y + h - rad + k, x, y + h - rad);
    pb.line_to(x, y + rad);
    pb.cubic_to(x, y + rad - k, x + rad - k, y, x + rad, y);
    pb.close();
    pb.finish()
}

fn fill_round_rect(pixmap: &mut Pixmap, r: Rect, radius: f32, color: Rgba, scale: f32) {
    if color.a == 0 { return; }
    let sr = Rect { x: r.x * scale, y: r.y * scale, w: r.w * scale, h: r.h * scale };
    let Some(path) = rounded_rect_path(sr, radius * scale) else { return; };
    let mut paint = Paint::default();
    paint.set_color(color.to_skia());
    paint.anti_alias = true;
    pixmap.fill_path(&path, &paint, tiny_skia::FillRule::Winding, Transform::identity(), None);
}

fn fill_vertical_gradient(pixmap: &mut Pixmap, r: Rect, radius: f32, top: Rgba, bottom: Rgba, scale: f32) {
    let sr = Rect { x: r.x * scale, y: r.y * scale, w: r.w * scale, h: r.h * scale };
    let Some(path) = rounded_rect_path(sr, radius * scale) else { return; };
    let Some(shader) = LinearGradient::new(
        Point::from_xy(sr.x, sr.y),
        Point::from_xy(sr.x, sr.y + sr.h),
        vec![GradientStop::new(0.0, top.to_skia()), GradientStop::new(1.0, bottom.to_skia())],
        SpreadMode::Pad,
        Transform::identity(),
    ) else { return; };
    let paint = Paint { shader, anti_alias: true, ..Paint::default() };
    pixmap.fill_path(&path, &paint, tiny_skia::FillRule::Winding, Transform::identity(), None);
}

fn stroke_round_rect(pixmap: &mut Pixmap, r: Rect, radius: f32, width: f32, color: Rgba, scale: f32) {
    if color.a == 0 || width <= 0.0 { return; }
    let inset = width * 0.5;
    let sr = Rect {
        x: (r.x + inset) * scale,
        y: (r.y + inset) * scale,
        w: (r.w - width).max(0.0) * scale,
        h: (r.h - width).max(0.0) * scale,
    };
    let Some(path) = rounded_rect_path(sr, (radius - inset).max(0.0) * scale) else { return; };
    let mut paint = Paint::default();
    paint.set_color(color.to_skia());
    paint.anti_alias = true;
    let stroke = Stroke { width: width * scale, ..Stroke::default() };
    pixmap.stroke_path(&path, &paint, &stroke, Transform::identity(), None);
}

fn fill_circle(pixmap: &mut Pixmap, cx: f32, cy: f32, radius: f32, color: Rgba, scale: f32) {
    let Some(path) = PathBuilder::from_circle(cx * scale, cy * scale, radius * scale) else { return; };
    let mut paint = Paint::default();
    paint.set_color(color.to_skia());
    paint.anti_alias = true;
    pixmap.fill_path(&path, &paint, tiny_skia::FillRule::Winding, Transform::identity(), None);
}

/// Multi-layer smooth soft drop shadow approximating CSS `box-shadow`.
fn draw_shadow(pixmap: &mut Pixmap, r: Rect, radius: f32, elevation: f32, scale: f32, dark: bool) {
    if elevation <= 0.0 { return; }
    let base_alpha = if dark { 0.24 } else { 0.055 };
    let layers = 4;
    for i in 1..=layers {
        let spread = (i as f32) * elevation * 0.65;
        let offset_y = (i as f32) * elevation * 0.45;
        let alpha = base_alpha / (i as f32);
        let col = Color::from_rgba8(15, 23, 42, (alpha * 255.0).round() as u8);
        let sr = Rect {
            x: (r.x - spread * 0.4) * scale,
            y: (r.y + offset_y) * scale,
            w: (r.w + spread * 0.8) * scale,
            h: (r.h + spread * 0.5) * scale,
        };
        if let Some(path) = rounded_rect_path(sr, (radius + spread * 0.4) * scale) {
            let mut paint = Paint::default();
            paint.set_color(col);
            paint.anti_alias = true;
            pixmap.fill_path(&path, &paint, tiny_skia::FillRule::Winding, Transform::identity(), None);
        }
    }
}
