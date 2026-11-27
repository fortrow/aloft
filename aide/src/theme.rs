//! JetBrains Fleet + VS Code Island UI Theme (Dark & Light) for A.IDE.

use aloft_runtime::style::Rgba;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum IdeThemeMode {
    FleetDark,
    FleetLight,
}

#[derive(Debug, Clone, Copy)]
pub struct IdeTheme {
    pub mode: IdeThemeMode,
    // Workbench Chrome & Islands (Fleet-style floating panels separated by deep canvas gap)
    pub canvas_bg: Rgba,
    pub island_bg: Rgba,
    pub editor_bg: Rgba,
    pub header_bg: Rgba,
    pub tab_bar_bg: Rgba,
    pub tab_active_bg: Rgba,
    pub status_bar_bg: Rgba,
    pub surface_elevated: Rgba,
    pub hover_bg: Rgba,
    pub selection_bg: Rgba,
    pub active_line_bg: Rgba,
    pub border: Rgba,
    pub border_subtle: Rgba,

    // Typography
    pub text_primary: Rgba,
    pub text_secondary: Rgba,
    pub text_muted: Rgba,
    pub gutter_fg: Rgba,
    pub gutter_active_fg: Rgba,

    // Fleet Semantic Accents
    pub accent: Rgba,
    pub accent_soft: Rgba,
    pub accent_fg: Rgba,
    pub run_green: Rgba,
    pub stop_red: Rgba,
    pub warning: Rgba,
    pub warning_bg: Rgba,
    pub error: Rgba,
    pub error_bg: Rgba,
    pub info: Rgba,

    // Syntax Highlighting (JetBrains Fleet / Darcula + VS Code Dark+ hybrid)
    pub syn_keyword: Rgba,
    pub syn_aloft_directive: Rgba,
    pub syn_type: Rgba,
    pub syn_component: Rgba,
    pub syn_function: Rgba,
    pub syn_property: Rgba,
    pub syn_string: Rgba,
    pub syn_number: Rgba,
    pub syn_comment: Rgba,
    pub syn_annotation: Rgba,
    pub syn_selector: Rgba,
    pub syn_operator: Rgba,
}

impl IdeTheme {
    pub fn fleet_dark() -> Self {
        Self {
            mode: IdeThemeMode::FleetDark,
            canvas_bg: Rgba::parse("#141517", Rgba::BLACK),
            island_bg: Rgba::parse("#1c1d20", Rgba::BLACK),
            editor_bg: Rgba::parse("#18191c", Rgba::BLACK),
            header_bg: Rgba::parse("#1c1d20", Rgba::BLACK),
            tab_bar_bg: Rgba::parse("#18191c", Rgba::BLACK),
            tab_active_bg: Rgba::parse("#23252a", Rgba::BLACK),
            status_bar_bg: Rgba::parse("#191a1d", Rgba::BLACK),
            surface_elevated: Rgba::parse("#25272c", Rgba::BLACK),
            hover_bg: Rgba::parse("#2a2d33", Rgba::BLACK),
            selection_bg: Rgba::parse("#284375", Rgba::BLACK),
            active_line_bg: Rgba::parse("#202227", Rgba::BLACK),
            border: Rgba::parse("#2c2e34", Rgba::BLACK),
            border_subtle: Rgba::parse("#23252a", Rgba::BLACK),

            text_primary: Rgba::parse("#e6e8ec", Rgba::WHITE),
            text_secondary: Rgba::parse("#a8adb8", Rgba::WHITE),
            text_muted: Rgba::parse("#6f7582", Rgba::WHITE),
            gutter_fg: Rgba::parse("#545965", Rgba::WHITE),
            gutter_active_fg: Rgba::parse("#a8adb8", Rgba::WHITE),

            accent: Rgba::parse("#3574f0", Rgba::WHITE),
            accent_soft: Rgba::parse("#21345c", Rgba::BLACK),
            accent_fg: Rgba::WHITE,
            run_green: Rgba::parse("#499c54", Rgba::WHITE),
            stop_red: Rgba::parse("#e55353", Rgba::WHITE),
            warning: Rgba::parse("#e5a93c", Rgba::WHITE),
            warning_bg: Rgba::parse("#332a18", Rgba::BLACK),
            error: Rgba::parse("#f75464", Rgba::WHITE),
            error_bg: Rgba::parse("#3b1c20", Rgba::BLACK),
            info: Rgba::parse("#548af7", Rgba::WHITE),

            // Fleet Dark syntax palette
            syn_keyword: Rgba::parse("#cf8e6d", Rgba::WHITE),
            syn_aloft_directive: Rgba::parse("#c77dbb", Rgba::WHITE),
            syn_type: Rgba::parse("#56a8f5", Rgba::WHITE),
            syn_component: Rgba::parse("#2aacb8", Rgba::WHITE),
            syn_function: Rgba::parse("#56a8f5", Rgba::WHITE),
            syn_property: Rgba::parse("#c77dbb", Rgba::WHITE),
            syn_string: Rgba::parse("#6aab73", Rgba::WHITE),
            syn_number: Rgba::parse("#2aacb8", Rgba::WHITE),
            syn_comment: Rgba::parse("#7a7e85", Rgba::WHITE),
            syn_annotation: Rgba::parse("#b3ae60", Rgba::WHITE),
            syn_selector: Rgba::parse("#e0b86b", Rgba::WHITE),
            syn_operator: Rgba::parse("#bcbec4", Rgba::WHITE),
        }
    }

    pub fn fleet_light() -> Self {
        Self {
            mode: IdeThemeMode::FleetLight,
            canvas_bg: Rgba::parse("#e9ebef", Rgba::WHITE),
            island_bg: Rgba::parse("#f7f8fa", Rgba::WHITE),
            editor_bg: Rgba::parse("#ffffff", Rgba::WHITE),
            header_bg: Rgba::parse("#f4f5f8", Rgba::WHITE),
            tab_bar_bg: Rgba::parse("#f2f3f6", Rgba::WHITE),
            tab_active_bg: Rgba::parse("#ffffff", Rgba::WHITE),
            status_bar_bg: Rgba::parse("#f4f5f8", Rgba::WHITE),
            surface_elevated: Rgba::parse("#ffffff", Rgba::WHITE),
            hover_bg: Rgba::parse("#e6e9f0", Rgba::WHITE),
            selection_bg: Rgba::parse("#cde0ff", Rgba::WHITE),
            active_line_bg: Rgba::parse("#f3f6fc", Rgba::WHITE),
            border: Rgba::parse("#d7dbe3", Rgba::WHITE),
            border_subtle: Rgba::parse("#e4e7ed", Rgba::WHITE),

            text_primary: Rgba::parse("#1c2024", Rgba::BLACK),
            text_secondary: Rgba::parse("#535965", Rgba::BLACK),
            text_muted: Rgba::parse("#838996", Rgba::BLACK),
            gutter_fg: Rgba::parse("#9aa0ac", Rgba::BLACK),
            gutter_active_fg: Rgba::parse("#3574f0", Rgba::BLACK),

            accent: Rgba::parse("#3574f0", Rgba::BLACK),
            accent_soft: Rgba::parse("#e5eeff", Rgba::WHITE),
            accent_fg: Rgba::WHITE,
            run_green: Rgba::parse("#2e8540", Rgba::BLACK),
            stop_red: Rgba::parse("#d93f4c", Rgba::BLACK),
            warning: Rgba::parse("#b87503", Rgba::BLACK),
            warning_bg: Rgba::parse("#fff6db", Rgba::WHITE),
            error: Rgba::parse("#d93848", Rgba::BLACK),
            error_bg: Rgba::parse("#ffe8ea", Rgba::WHITE),
            info: Rgba::parse("#2f6feb", Rgba::BLACK),

            // Fleet Light syntax palette
            syn_keyword: Rgba::parse("#0033b3", Rgba::BLACK),
            syn_aloft_directive: Rgba::parse("#871094", Rgba::BLACK),
            syn_type: Rgba::parse("#00627a", Rgba::BLACK),
            syn_component: Rgba::parse("#0a7582", Rgba::BLACK),
            syn_function: Rgba::parse("#00627a", Rgba::BLACK),
            syn_property: Rgba::parse("#871094", Rgba::BLACK),
            syn_string: Rgba::parse("#067d17", Rgba::BLACK),
            syn_number: Rgba::parse("#1750eb", Rgba::BLACK),
            syn_comment: Rgba::parse("#8c8c8c", Rgba::BLACK),
            syn_annotation: Rgba::parse("#9e880d", Rgba::BLACK),
            syn_selector: Rgba::parse("#b56200", Rgba::BLACK),
            syn_operator: Rgba::parse("#383a42", Rgba::BLACK),
        }
    }

    pub fn is_dark(&self) -> bool {
        self.mode == IdeThemeMode::FleetDark
    }

    pub fn toggle(&mut self) {
        *self = if self.is_dark() {
            Self::fleet_light()
        } else {
            Self::fleet_dark()
        };
    }
}
