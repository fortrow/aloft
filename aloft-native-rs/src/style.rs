//! Light/Dark theme tokens & DaisyUI 5.8.3 / Tailwind v4 `AloftStyleResolver`.

use std::cell::RefCell;
use std::collections::BTreeMap;
use std::rc::Rc;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Rgba {
    pub r: u8,
    pub g: u8,
    pub b: u8,
    pub a: u8,
}

impl Rgba {
    pub const TRANSPARENT: Self = Self { r: 0, g: 0, b: 0, a: 0 };
    pub const WHITE: Self = Self { r: 255, g: 255, b: 255, a: 255 };
    pub const BLACK: Self = Self { r: 0, g: 0, b: 0, a: 255 };

    pub fn parse(hex: &str, fallback: Self) -> Self {
        let s = hex.trim().trim_start_matches('#');
        if s.len() == 6 {
            if let (Ok(r), Ok(g), Ok(b)) = (
                u8::from_str_radix(&s[0..2], 16),
                u8::from_str_radix(&s[2..4], 16),
                u8::from_str_radix(&s[4..6], 16),
            ) {
                return Self { r, g, b, a: 255 };
            }
        } else if s.len() == 8 {
            if let (Ok(r), Ok(g), Ok(b), Ok(a)) = (
                u8::from_str_radix(&s[0..2], 16),
                u8::from_str_radix(&s[2..4], 16),
                u8::from_str_radix(&s[4..6], 16),
                u8::from_str_radix(&s[6..8], 16),
            ) {
                return Self { r, g, b, a };
            }
        }
        fallback
    }

    pub fn with_alpha(self, alpha: f32) -> Self {
        Self { a: (alpha.clamp(0.0, 1.0) * 255.0).round() as u8, ..self }
    }

    pub fn blend(base: Self, over: Self, t: f32) -> Self {
        let t = t.clamp(0.0, 1.0);
        let lerp = |a: u8, b: u8| ((a as f32) * (1.0 - t) + (b as f32) * t).round() as u8;
        Self { r: lerp(base.r, over.r), g: lerp(base.g, over.g), b: lerp(base.b, over.b), a: 255 }
    }

    pub fn darken(self, t: f32) -> Self { Self::blend(self, Self::BLACK, t) }
    pub fn lighten(self, t: f32) -> Self { Self::blend(self, Self::WHITE, t) }

    pub fn to_skia(self) -> tiny_skia::Color {
        tiny_skia::Color::from_rgba8(self.r, self.g, self.b, self.a)
    }

    pub fn to_cosmic(self) -> cosmic_text::Color {
        cosmic_text::Color::rgba(self.r, self.g, self.b, self.a)
    }
}

#[derive(Debug, Clone)]
pub struct ThemeState {
    pub dark: bool,
    pub light: BTreeMap<String, String>,
    pub dark_palette: BTreeMap<String, String>,
}

#[derive(Clone)]
pub struct AloftThemeTokens {
    inner: Rc<RefCell<ThemeState>>,
}

impl Default for AloftThemeTokens {
    fn default() -> Self {
        let mut light = BTreeMap::new();
        for (k, v) in [
            ("primary", "#3e63dd"),
            ("primaryContent", "#ffffff"),
            ("secondary", "#6e56cf"),
            ("secondaryContent", "#ffffff"),
            ("accent", "#3a5bc7"),
            ("accentContent", "#ffffff"),
            ("neutral", "#1c2024"),
            ("neutralContent", "#fcfcfd"),
            ("base100", "#ffffff"),
            ("base200", "#f9f9fb"),
            ("base300", "#d9d9e0"),
            ("baseContent", "#1c2024"),
            ("muted", "#60646c"),
            ("info", "#00a2c7"),
            ("success", "#30a46c"),
            ("warning", "#ffc53d"),
            ("error", "#e5484d"),
        ] {
            light.insert(k.to_string(), v.to_string());
        }

        let mut dark = light.clone();
        for (k, v) in [
            ("primary", "#3e63dd"),
            ("primaryContent", "#ffffff"),
            ("secondary", "#6e56cf"),
            ("secondaryContent", "#ffffff"),
            ("accent", "#9eb1ff"),
            ("base100", "#111113"),
            ("base200", "#18191b"),
            ("base300", "#363a3f"),
            ("baseContent", "#edeef0"),
            ("muted", "#b0b4ba"),
            ("neutral", "#111113"),
            ("neutralContent", "#edeef0"),
        ] {
            dark.insert(k.to_string(), v.to_string());
        }

        Self {
            inner: Rc::new(RefCell::new(ThemeState { dark: false, light, dark_palette: dark })),
        }
    }
}

impl AloftThemeTokens {
    pub fn set_dark(&self, dark: bool) {
        self.inner.borrow_mut().dark = dark;
    }

    pub fn is_dark(&self) -> bool {
        self.inner.borrow().dark
    }

    pub fn toggle_mode(&self) {
        let mut st = self.inner.borrow_mut();
        st.dark = !st.dark;
    }

    pub fn put_light(&self, k: &str, v: &str) {
        self.inner.borrow_mut().light.insert(k.to_string(), v.to_string());
    }

    pub fn put_dark(&self, k: &str, v: &str) {
        self.inner.borrow_mut().dark_palette.insert(k.to_string(), v.to_string());
    }

    pub fn color(&self, token: &str, fallback: &str) -> Rgba {
        let st = self.inner.borrow();
        let map = if st.dark { &st.dark_palette } else { &st.light };
        let hex = map.get(token).map(String::as_str).unwrap_or(fallback);
        Rgba::parse(hex, Rgba::parse(fallback, Rgba::BLACK))
    }
}

#[derive(Debug, Clone)]
pub struct AloftComputedStyle {
    pub bg: Option<Rgba>,
    pub bg_gradient_end: Option<Rgba>,
    pub text_color: Rgba,
    pub border_color: Option<Rgba>,
    pub border_width: f32,
    pub radius: f32,
    pub shadow_elevation: f32,

    pub pad_top: f32,
    pub pad_right: f32,
    pub pad_bottom: f32,
    pub pad_left: f32,

    pub margin_top: f32,
    pub margin_bottom: f32,

    pub font_size: f32,
    pub font_bold: bool,
    pub font_semibold: bool,
    pub font_mono: bool,
    pub line_height: f32,
    pub text_align: &'static str,
    pub opacity: f32,

    pub visible: bool,
    pub text_selectable: bool,
    pub full_width: bool,
    pub center_horizontal: bool,
    pub max_width: Option<f32>,

    pub flex_row: bool,
    pub flex_wrap: bool,
    pub gap: f32,
    pub justify: &'static str,
    pub align: &'static str,
    pub grid_cols: usize,
}

impl AloftComputedStyle {
    pub fn set_pad_all(&mut self, v: f32) {
        self.pad_top = v; self.pad_right = v; self.pad_bottom = v; self.pad_left = v;
    }

    pub fn set_pad_xy(&mut self, x: f32, y: f32) {
        self.pad_left = x; self.pad_right = x; self.pad_top = y; self.pad_bottom = y;
    }
}

pub struct AloftStyleResolver;

impl AloftStyleResolver {
    pub fn resolve(
        theme: &AloftThemeTokens,
        class_name: &str,
        inline: &BTreeMap<String, String>,
    ) -> AloftComputedStyle {
        let is_dark = theme.is_dark();
        let base100 = theme.color("base100", "#ffffff");
        let base200 = theme.color("base200", "#f8fafc");
        let base300 = theme.color("base300", "#e2e8f0");
        let base_content = theme.color("baseContent", "#0f172a");
        let muted = theme.color("muted", "#64748b");

        let mut s = AloftComputedStyle {
            bg: None,
            bg_gradient_end: None,
            text_color: base_content,
            border_color: None,
            border_width: 0.0,
            radius: 0.0,
            shadow_elevation: 0.0,
            pad_top: 0.0,
            pad_right: 0.0,
            pad_bottom: 0.0,
            pad_left: 0.0,
            margin_top: 0.0,
            margin_bottom: 0.0,
            font_size: 15.0,
            font_bold: false,
            font_semibold: false,
            font_mono: false,
            line_height: 1.48,
            text_align: "left",
            opacity: 1.0,
            visible: true,
            text_selectable: true,
            full_width: false,
            center_horizontal: false,
            max_width: None,
            flex_row: false,
            flex_wrap: false,
            gap: 0.0,
            justify: "start",
            align: "stretch",
            grid_cols: 1,
        };

        let tokens: Vec<&str> = class_name.split_whitespace().collect();
        let is_soft = tokens.iter().any(|t| *t == "soft" || t.ends_with("-soft"));

        for raw in tokens {
            let t = raw.rsplit(':').next().unwrap_or(raw);
            match t {
                "hidden" => s.visible = false,
                "select-none" => s.text_selectable = false,
                "select-text" => s.text_selectable = true,
                "w-full" | "btn-block" => s.full_width = true,
                "mx-auto" => s.center_horizontal = true,
                "flex-row" => s.flex_row = true,
                "flex-col" => s.flex_row = false,
                "flex-wrap" => s.flex_wrap = true,
                "justify-center" => s.justify = "center",
                "justify-end" => s.justify = "end",
                "justify-between" => s.justify = "between",
                "items-center" => s.align = "center",
                "items-start" => s.align = "start",
                "items-end" => s.align = "end",
                "text-center" => s.text_align = "center",
                "text-right" => s.text_align = "right",
                "font-bold" | "font-extrabold" => s.font_bold = true,
                "font-semibold" | "font-medium" => s.font_semibold = true,
                "font-mono" => s.font_mono = true,

                // DaisyUI 5 Button
                "btn" => {
                    s.radius = 10.0;
                    s.set_pad_xy(18.0, 10.0);
                    s.font_size = 14.0;
                    s.font_semibold = true;
                    s.text_selectable = false;
                    s.bg = Some(base200);
                    s.text_color = base_content;
                    s.shadow_elevation = 1.0;
                }
                "btn-primary" => apply_semantic(&mut s, theme.color("primary", "#2563eb"), theme.color("primaryContent", "#ffffff"), base100, is_soft, is_dark),
                "btn-secondary" => apply_semantic(&mut s, theme.color("secondary", "#7c3aed"), theme.color("secondaryContent", "#ffffff"), base100, is_soft, is_dark),
                "btn-accent" => apply_semantic(&mut s, theme.color("accent", "#0ea5e9"), theme.color("accentContent", "#ffffff"), base100, is_soft, is_dark),
                "btn-success" => apply_semantic(&mut s, theme.color("success", "#16a34a"), Rgba::WHITE, base100, is_soft, is_dark),
                "btn-error" => apply_semantic(&mut s, theme.color("error", "#dc2626"), Rgba::WHITE, base100, is_soft, is_dark),
                "btn-warning" => apply_semantic(&mut s, theme.color("warning", "#d97706"), Rgba::WHITE, base100, is_soft, is_dark),
                "btn-info" => apply_semantic(&mut s, theme.color("info", "#0284c7"), Rgba::WHITE, base100, is_soft, is_dark),
                "btn-ghost" => { s.bg = None; s.shadow_elevation = 0.0; s.text_color = base_content; }
                "btn-outline" => { s.bg = None; s.border_width = 1.0; s.border_color = Some(base300); }
                "btn-sm" => { s.font_size = 13.0; s.set_pad_xy(14.0, 7.0); s.radius = 8.0; }
                "btn-lg" => { s.font_size = 15.5; s.set_pad_xy(24.0, 13.0); s.radius = 10.0; }

                // DaisyUI 5 Badge
                "badge" => {
                    s.radius = 999.0;
                    s.set_pad_xy(12.0, 4.5);
                    s.font_size = 12.0;
                    s.font_semibold = true;
                    s.bg = Some(base200);
                    s.text_color = base_content;
                }
                "badge-primary" => apply_semantic(&mut s, theme.color("primary", "#2563eb"), theme.color("primaryContent", "#ffffff"), base100, is_soft, is_dark),
                "badge-secondary" => apply_semantic(&mut s, theme.color("secondary", "#7c3aed"), theme.color("secondaryContent", "#ffffff"), base100, is_soft, is_dark),
                "badge-accent" => apply_semantic(&mut s, theme.color("accent", "#0ea5e9"), Rgba::WHITE, base100, is_soft, is_dark),
                "badge-success" => apply_semantic(&mut s, theme.color("success", "#16a34a"), Rgba::WHITE, base100, is_soft, is_dark),
                "badge-error" => apply_semantic(&mut s, theme.color("error", "#dc2626"), Rgba::WHITE, base100, is_soft, is_dark),
                "badge-info" => apply_semantic(&mut s, theme.color("info", "#0284c7"), Rgba::WHITE, base100, is_soft, is_dark),

                // DaisyUI 5 Card
                "card" => {
                    s.bg = Some(base100);
                    s.radius = 14.0;
                    s.border_width = 1.0;
                    s.border_color = Some(base300);
                    s.shadow_elevation = 3.0;
                    s.set_pad_all(24.0);
                    s.gap = 12.0;
                }

                // DaisyUI 5 Alert
                "alert" => {
                    s.radius = 10.0;
                    s.set_pad_xy(14.0, 11.0);
                    s.bg = Some(base200);
                    s.border_width = 1.0;
                    s.border_color = Some(base300);
                    s.font_size = 13.5;
                }
                "alert-info" => apply_semantic(&mut s, theme.color("info", "#0284c7"), Rgba::WHITE, base100, is_soft, is_dark),
                "alert-success" => apply_semantic(&mut s, theme.color("success", "#16a34a"), Rgba::WHITE, base100, is_soft, is_dark),
                "alert-warning" => apply_semantic(&mut s, theme.color("warning", "#d97706"), Rgba::WHITE, base100, is_soft, is_dark),
                "alert-error" => apply_semantic(&mut s, theme.color("error", "#dc2626"), Rgba::WHITE, base100, is_soft, is_dark),

                // Input / Select
                "input" | "select" => {
                    s.bg = Some(base100);
                    s.text_color = base_content;
                    s.border_width = 1.0;
                    s.border_color = Some(base300);
                    s.radius = 9.0;
                    s.set_pad_xy(12.0, 9.0);
                    s.font_size = 14.0;
                    s.full_width = true;
                }

                // NavBar / Footer / Terminal CodeBlock
                "navbar" => {
                    s.bg = Some(base100.with_alpha(0.95));
                    s.border_width = 1.0;
                    s.border_color = Some(base300);
                    s.set_pad_xy(28.0, 12.0);
                    s.full_width = true;
                    s.flex_row = true;
                    s.align = "center";
                    s.justify = "between";
                    s.shadow_elevation = 1.5;
                }
                "footer" => {
                    s.bg = Some(base200);
                    s.border_width = 1.0;
                    s.border_color = Some(base300);
                    s.set_pad_xy(32.0, 28.0);
                    s.full_width = true;
                }
                "mockup-code" => {
                    s.bg = Some(Rgba::parse("#0f172a", Rgba::BLACK));
                    s.text_color = Rgba::parse("#e2e8f0", Rgba::WHITE);
                    s.border_width = 1.0;
                    s.border_color = Some(Rgba::parse("#334155", Rgba::BLACK));
                    s.radius = 14.0;
                    s.shadow_elevation = 5.0;
                    s.set_pad_all(18.0);
                    s.font_mono = true;
                    s.font_size = 13.0;
                }
                "muted" => {
                    s.text_color = muted;
                    s.font_size = 13.5;
                }
                "lead" => {
                    s.text_color = muted;
                    s.font_size = 16.5;
                    s.line_height = 1.62;
                }
                "nav" => {
                    s.font_size = 14.0;
                    s.font_semibold = true;
                    s.text_color = muted;
                    s.set_pad_xy(10.0, 6.0);
                    s.radius = 7.0;
                }
                "page" => {
                    s.bg = Some(base100);
                    s.full_width = true;
                }
                _ => {
                    if let Some(n) = t.strip_prefix("gap-").and_then(|v| v.parse::<f32>().ok()) {
                        s.gap = n * 4.0;
                    } else if let Some(n) = t.strip_prefix("p-").and_then(|v| v.parse::<f32>().ok()) {
                        s.set_pad_all(n * 4.0);
                    } else if let Some(n) = t.strip_prefix("grid-cols-").and_then(|v| v.parse::<usize>().ok()) {
                        s.grid_cols = n.max(1);
                    } else if let Some(sz) = t.strip_prefix("text-") {
                        match sz {
                            "xs" => s.font_size = 12.0,
                            "sm" => s.font_size = 13.5,
                            "base" => s.font_size = 15.0,
                            "lg" => s.font_size = 18.0,
                            "xl" => s.font_size = 20.0,
                            "2xl" => s.font_size = 24.0,
                            "3xl" => s.font_size = 30.0,
                            "4xl" => s.font_size = 38.0,
                            "primary" => s.text_color = theme.color("primary", "#2563eb"),
                            "secondary" => s.text_color = theme.color("secondary", "#7c3aed"),
                            "error" => s.text_color = theme.color("error", "#dc2626"),
                            "success" => s.text_color = theme.color("success", "#16a34a"),
                            _ => {}
                        }
                    } else if let Some(bg_tok) = t.strip_prefix("bg-") {
                        match bg_tok {
                            "base-100" => s.bg = Some(base100),
                            "base-200" => s.bg = Some(base200),
                            "base-300" => s.bg = Some(base300),
                            "primary" => s.bg = Some(theme.color("primary", "#2563eb")),
                            "secondary" => s.bg = Some(theme.color("secondary", "#7c3aed")),
                            _ => {}
                        }
                    }
                }
            }
        }

        // Inline CSS overrides
        for (k, v) in inline {
            match k.as_str() {
                "display" => s.visible = !v.eq_ignore_ascii_case("none"),
                "background" | "background-color" => if v.starts_with('#') { s.bg = Some(Rgba::parse(v, base100)); },
                "color" => if v.starts_with('#') { s.text_color = Rgba::parse(v, base_content); },
                "border-color" => if v.starts_with('#') { s.border_color = Some(Rgba::parse(v, base300)); },
                "opacity" => if let Ok(o) = v.parse::<f32>() { s.opacity = o.clamp(0.0, 1.0); },
                "user-select" => s.text_selectable = !v.eq_ignore_ascii_case("none"),
                _ => {}
            }
        }

        s
    }
}

fn apply_semantic(
    s: &mut AloftComputedStyle,
    color: Rgba,
    on_color: Rgba,
    base100: Rgba,
    is_soft: bool,
    is_dark: bool,
) {
    if is_soft {
        s.bg = Some(Rgba::blend(base100, color, if is_dark { 0.20 } else { 0.11 }));
        s.text_color = if is_dark { color.lighten(0.18) } else { color.darken(0.08) };
        s.border_width = 1.0;
        s.border_color = Some(Rgba::blend(base100, color, if is_dark { 0.36 } else { 0.22 }));
        s.shadow_elevation = 0.0;
    } else {
        s.bg = Some(color);
        s.text_color = on_color;
    }
}
