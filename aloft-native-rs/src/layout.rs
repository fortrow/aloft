//! W3C CSS Flexbox + CSS Grid layout powered by `taffy` combined with real HarfBuzz/Swash
//! text shaping & word-wrapping metrics from `cosmic-text`.

use crate::dom::AloftReactiveState;
use crate::node::{Rect, UiNode};
use cosmic_text::{Attrs, Buffer, Family, FontSystem, Metrics, Shaping, Weight, Wrap};
use taffy::prelude::*;

pub struct TextMetricsHelper;

impl TextMetricsHelper {
    pub fn make_buffer(
        font_system: &mut FontSystem,
        text: &str,
        font_size: f32,
        line_height_mult: f32,
        bold: bool,
        semibold: bool,
        mono: bool,
        max_width: Option<f32>,
    ) -> Buffer {
        let lh = (font_size * line_height_mult).max(font_size + 4.0);
        let mut buf = Buffer::new(font_system, Metrics::new(font_size, lh));
        buf.set_wrap(font_system, Wrap::WordOrGlyph);
        buf.set_size(font_system, max_width, None);

        let family = if mono {
            Family::Name("JetBrains Mono")
        } else {
            Family::Name("Inter")
        };
        let weight = if bold {
            Weight::BOLD
        } else if semibold {
            Weight::SEMIBOLD
        } else {
            Weight::NORMAL
        };
        let attrs = Attrs::new().family(family).weight(weight);
        buf.set_text(font_system, text, attrs, Shaping::Advanced);
        buf.shape_until_scroll(font_system, false);
        buf
    }

    pub fn measure(
        font_system: &mut FontSystem,
        text: &str,
        font_size: f32,
        line_height_mult: f32,
        bold: bool,
        semibold: bool,
        mono: bool,
        max_width: Option<f32>,
    ) -> (f32, f32) {
        if text.is_empty() {
            return (0.0, font_size * line_height_mult);
        }
        let buf = Self::make_buffer(font_system, text, font_size, line_height_mult, bold, semibold, mono, max_width);
        let mut max_w = 0.0f32;
        let mut total_h = 0.0f32;
        let lh = (font_size * line_height_mult).max(font_size + 4.0);
        for run in buf.layout_runs() {
            max_w = max_w.max(run.line_w);
            total_h = total_h.max(run.line_top + lh);
        }
        if total_h <= 0.0 {
            total_h = lh;
        }
        (max_w.ceil(), total_h.ceil())
    }
}

/// Computes exact `(x, y, w, h)` bounding boxes across the entire `UiNode` tree
/// using `taffy` Flexbox/Grid layout + `cosmic-text` typography metrics.
pub fn compute_layout(
    root: &mut UiNode,
    viewport_w: f32,
    viewport_h: f32,
    font_system: &mut FontSystem,
    state: &AloftReactiveState,
) -> f32 {
    layout_node(root, 0.0, 0.0, viewport_w, viewport_h, font_system, state);
    root.rect.h.max(viewport_h)
}

fn layout_node(
    node: &mut UiNode,
    origin_x: f32,
    origin_y: f32,
    avail_w: f32,
    viewport_h: f32,
    fs: &mut FontSystem,
    state: &AloftReactiveState,
) {
    if !node.style.visible {
        node.rect = Rect { x: origin_x, y: origin_y, w: 0.0, h: 0.0 };
        return;
    }

    let kind = node.element_type.as_str();
    match kind {
        "NavBar" => layout_navbar(node, origin_x, origin_y, avail_w, fs, state),
        "Hero" => layout_hero(node, origin_x, origin_y, avail_w, fs, state),
        "StatGroup" | "Stats" => layout_stat_group(node, origin_x, origin_y, avail_w, fs, state),
        "Stat" => layout_stat(node, origin_x, origin_y, avail_w, fs, state),
        "Section" => layout_section(node, origin_x, origin_y, avail_w, viewport_h, fs, state),
        "Grid" => layout_grid(node, origin_x, origin_y, avail_w, viewport_h, fs, state),
        "Card" => layout_card(node, origin_x, origin_y, avail_w, viewport_h, fs, state),
        "CodeBlock" => layout_code_block(node, origin_x, origin_y, avail_w, fs, state),
        "Row" => layout_row(node, origin_x, origin_y, avail_w, viewport_h, fs, state),
        "Footer" => layout_footer(node, origin_x, origin_y, avail_w, fs, state),
        "Header" => layout_header(node, origin_x, origin_y, avail_w, fs, state),
        "Text" | "CodeLine" => layout_text(node, origin_x, origin_y, avail_w, fs, state),
        "Badge" => layout_badge(node, origin_x, origin_y, avail_w, fs, state),
        "Button" | "IconButton" => layout_button(node, origin_x, origin_y, avail_w, fs, state),
        "Link" => layout_link(node, origin_x, origin_y, avail_w, fs, state),
        "ThemeToggle" | "ThemeSelector" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: 72.0, h: 32.0 };
        }
        "Input" | "InputBox" | "TextBox" | "TextField" => layout_input(node, origin_x, origin_y, avail_w, fs),
        "Alert" => layout_alert(node, origin_x, origin_y, avail_w, fs, state),
        "DropDown" | "Select" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w.min(480.0), h: 42.0 };
        }
        "ProgressIndicator" | "Progress" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: 12.0 };
        }
        "PageLoader" | "Loader" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: 44.0 };
        }
        "Table" | "DataGrid" => {
            let rows = 1 + node.table_rows.len().max(3);
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (rows as f32) * 38.0 + 4.0 };
        }
        "TitleBar" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: 40.0 };
        }
        "CommandBar" | "Toolbar" | "Menubar" => {
            layout_row_intrinsic(node, origin_x + 12.0, origin_y + 8.0, (avail_w - 24.0).max(120.0), fs, state);
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (node.rect.h + 16.0).max(44.0) };
        }
        "NavigationView" | "AppShell" | "Sidebar" | "SplitView" | "NavigationSplitView" => {
            let rail_w = if avail_w >= 760.0 { 220.0 } else { 0.0 };
            let content_x = origin_x + rail_w;
            let content_w = (avail_w - rail_w).max(240.0);
            let mut cy = origin_y + 20.0;
            for c in &mut node.children {
                if !c.style.visible { continue; }
                layout_node(c, content_x + 24.0, cy, (content_w - 48.0).max(180.0), viewport_h, fs, state);
                cy += c.rect.h + 18.0;
            }
            let min_rail_h = 320.0;
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (cy - origin_y + 12.0).max(min_rail_h) };
        }
        "TabBar" | "BottomNav" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: 56.0 };
        }
        "Tabs" | "TabView" | "Pivot" => {
            let tabs: Vec<&str> = node.prop("tabs").split(',').map(str::trim).filter(|s| !s.is_empty()).collect();
            let active = node.prop("active");
            let active_idx = tabs.iter().position(|t| t.eq_ignore_ascii_case(active)).unwrap_or(0);
            let child_count = node.children.len();
            let mut cy = origin_y + 44.0;
            for (i, c) in node.children.iter_mut().enumerate() {
                if !c.style.visible || (child_count > 1 && i != active_idx) {
                    c.rect = Rect::default();
                    continue;
                }
                layout_node(c, origin_x, cy, avail_w, viewport_h, fs, state);
                cy += c.rect.h + 12.0;
            }
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (cy - origin_y).max(48.0) };
        }
        "SegmentedControl" | "ToggleGroup" => {
            let count = node.prop("options").split(',').filter(|s| !s.trim().is_empty()).count().max(2);
            let w = ((count as f32) * 96.0 + 12.0).min(avail_w);
            node.rect = Rect { x: origin_x, y: origin_y, w, h: 36.0 };
        }
        "BreadcrumbBar" | "Breadcrumbs" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: 28.0 };
        }
        "Switch" | "Checkbox" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w.min(340.0), h: 30.0 };
        }
        "RadioGroup" | "Radio" => {
            let count = node.prop("options").split(',').filter(|s| !s.trim().is_empty()).count().max(2);
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (count as f32) * 28.0 };
        }
        "Slider" => {
            let h = if node.prop("label").is_empty() { 26.0 } else { 48.0 };
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h };
        }
        "NumberBox" | "Stepper" => {
            let h = if node.prop("label").is_empty() { 40.0 } else { 64.0 };
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w.min(280.0), h };
        }
        "TextArea" | "TextEditor" => {
            let h = if node.prop("label").is_empty() { 108.0 } else { 134.0 };
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h };
        }
        "RichTextArea" | "RichEditBox" | "RichTextEditor" => {
            let h = if node.prop("label").is_empty() { 156.0 } else { 184.0 };
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h };
        }
        "Rating" | "RatingControl" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: 140.0, h: 28.0 };
        }
        "Accordion" | "Expander" | "DisclosureGroup" => {
            let open = node.prop("open") != "false";
            let mut h = 46.0;
            if open {
                if !node.prop("text").is_empty() {
                    let (_, th) = TextMetricsHelper::measure(fs, node.prop("text"), 13.5, 1.48, false, false, false, Some((avail_w - 36.0).max(80.0)));
                    h += th + 20.0;
                }
                let mut cy = origin_y + h;
                for c in &mut node.children {
                    if !c.style.visible { continue; }
                    layout_node(c, origin_x + 18.0, cy, (avail_w - 36.0).max(100.0), viewport_h, fs, state);
                    cy += c.rect.h + 10.0;
                }
                h = (cy - origin_y) + 12.0;
            }
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h };
        }
        "TreeView" => {
            let count = node.prop("items").split(',').filter(|s| !s.trim().is_empty()).count().max(3);
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (count as f32) * 30.0 + 12.0 };
        }
        "DataList" | "KeyValueList" => {
            let count = node.prop("items").split(',').filter(|s| s.contains(':')).count().max(2);
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (count as f32) * 28.0 + 6.0 };
        }
        "Avatar" | "PersonPicture" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: 42.0, h: 42.0 };
        }
        "Kbd" => {
            let txt = node.prop_or("text", node.prop("keys"));
            let (tw, _) = TextMetricsHelper::measure(fs, txt, 12.0, 1.2, false, true, true, None);
            node.rect = Rect { x: origin_x, y: origin_y, w: (tw + 14.0).max(26.0), h: 24.0 };
        }
        "Quote" | "Blockquote" => {
            let txt = node.prop("text");
            let (_, th) = TextMetricsHelper::measure(fs, txt, 14.0, 1.5, false, false, false, Some((avail_w - 20.0).max(80.0)));
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: th + 12.0 };
        }
        "Label" => {
            let txt = node.prop("text");
            let (tw, th) = TextMetricsHelper::measure(fs, txt, 13.0, 1.3, false, true, false, Some(avail_w));
            node.rect = Rect { x: origin_x, y: origin_y, w: tw.min(avail_w), h: th };
        }
        "Separator" | "Divider" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: 12.0 };
        }
        "Spacer" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: 16.0, h: 12.0 };
        }
        "PipsPager" | "Pagination" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: 120.0, h: 20.0 };
        }
        "Gauge" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: 112.0, h: 112.0 };
        }
        "Skeleton" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: 18.0 };
        }
        "ToggleButton" | "Toggle" => layout_button(node, origin_x, origin_y, avail_w, fs, state),
        "Popover" | "Flyout" | "Menu" | "DropdownMenu" | "ContextMenu" => {
            node.rect = Rect { x: origin_x, y: origin_y, w: 128.0, h: 36.0 };
        }
        "SplitButton" => {
            let lbl = node.prop_or("text", node.prop_or("label", "Action"));
            let (tw, _) = TextMetricsHelper::measure(fs, lbl, 13.5, 1.25, false, true, false, None);
            node.rect = Rect { x: origin_x, y: origin_y, w: (tw + 64.0).min(avail_w), h: 36.0 };
        }
        "DropDownButton" => {
            let lbl = node.prop_or("text", node.prop_or("label", "Options"));
            let (tw, _) = TextMetricsHelper::measure(fs, lbl, 13.5, 1.25, false, true, false, None);
            node.rect = Rect { x: origin_x, y: origin_y, w: (tw + 48.0).min(avail_w), h: 36.0 };
        }
        "AutoSuggestBox" | "SearchField" | "CommandPalette" => {
            let h = if node.prop("label").is_empty() { 40.0 } else { 64.0 };
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h };
        }
        "DatePicker" | "TimePicker" | "CalendarDatePicker" => {
            let h = if node.prop("label").is_empty() { 40.0 } else { 64.0 };
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w.min(260.0), h };
        }
        "ColorPicker" => {
            let h = if node.prop("label").is_empty() { 34.0 } else { 58.0 };
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h };
        }
        "Form" | "FieldGroup" | "SettingsGroup" => {
            let pad = 18.0;
            let inner_w = (avail_w - pad * 2.0).max(120.0);
            let mut cy = origin_y + pad;
            if !node.prop("title").is_empty() { cy += 24.0; }
            if !node.prop("description").is_empty() { cy += 20.0; }
            for c in &mut node.children {
                if !c.style.visible { continue; }
                layout_node(c, origin_x + pad, cy, inner_w, viewport_h, fs, state);
                cy += c.rect.h + 12.0;
            }
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (cy - origin_y) + pad - 6.0 };
        }
        "TeachingTip" | "PopoverTip" => {
            let inner_w = (avail_w - 36.0).max(120.0);
            let (_, th) = TextMetricsHelper::measure(fs, node.prop("text"), 13.0, 1.48, false, false, false, Some(inner_w));
            let act_h = if node.prop("actionText").is_empty() { 0.0 } else { 38.0 };
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: 46.0 + th + act_h + 16.0 };
        }
        "Toast" | "Notification" => {
            let inner_w = (avail_w - 140.0).max(120.0);
            let (_, th) = TextMetricsHelper::measure(fs, node.prop("text"), 12.5, 1.4, false, false, false, Some(inner_w));
            node.rect = Rect { x: origin_x, y: origin_y, w: avail_w, h: (36.0 + th + 14.0).max(58.0) };
        }
        "HoverCard" => {
            let lbl = node.prop_or("triggerText", node.prop_or("label", "@aloft"));
            let (tw, _) = TextMetricsHelper::measure(fs, lbl, 13.5, 1.25, false, true, false, None);
            node.rect = Rect { x: origin_x, y: origin_y, w: tw + 8.0, h: 24.0 };
        }
        "AlertDialog" | "ConfirmDialog" => {
            if node.prop("open") != "true" {
                node.rect = Rect { x: origin_x, y: origin_y, w: 0.0, h: 0.0 };
            } else {
                node.rect = Rect { x: origin_x, y: origin_y, w: avail_w.min(460.0), h: 168.0 };
            }
        }
        _ => layout_column(node, origin_x, origin_y, avail_w, viewport_h, fs, state),
    }
}

fn layout_navbar(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let nav_h = 64.0;
    let pad_x = 32.0f32.min(avail_w * 0.05);
    let inner_w = (avail_w - pad_x * 2.0).max(200.0);

    // Measure brand + badge on left
    let brand = node.prop("brand");
    let (brand_w, _) = TextMetricsHelper::measure(fs, brand, 20.0, 1.2, true, false, false, None);
    let mut left_cursor = x + pad_x + brand_w + 14.0;

    // Partition children into badge (Badge), center (first Row), end (second Row or trailing)
    let mut badge_idx = None;
    let mut row_indices = Vec::new();
    for (idx, c) in node.children.iter().enumerate() {
        if c.element_type == "Badge" && badge_idx.is_none() {
            badge_idx = Some(idx);
        } else {
            row_indices.push(idx);
        }
    }

    if let Some(bi) = badge_idx {
        layout_node(&mut node.children[bi], left_cursor, y, inner_w * 0.35, nav_h, fs, state);
        let bh = node.children[bi].rect.h;
        node.children[bi].rect.y = y + (nav_h - bh) * 0.5;
        left_cursor += node.children[bi].rect.w + 16.0;
    }

    // Use Taffy to position end group right-aligned and center group centered
    let mut end_w = 0.0f32;
    if row_indices.len() >= 2 {
        let end_idx = *row_indices.last().unwrap();
        layout_row_intrinsic(&mut node.children[end_idx], 0.0, 0.0, inner_w * 0.45, fs, state);
        end_w = node.children[end_idx].rect.w;
        let eh = node.children[end_idx].rect.h;
        let end_x = (x + avail_w - pad_x - end_w).max(left_cursor + 12.0);
        shift_tree(&mut node.children[end_idx], end_x, y + (nav_h - eh) * 0.5);

        let center_idx = row_indices[0];
        if avail_w >= 820.0 {
            layout_row_intrinsic(&mut node.children[center_idx], 0.0, 0.0, inner_w * 0.5, fs, state);
            let cw = node.children[center_idx].rect.w;
            let ch = node.children[center_idx].rect.h;
            let cx = (x + (avail_w - cw) * 0.5).max(left_cursor + 8.0).min(end_x - cw - 12.0);
            shift_tree(&mut node.children[center_idx], cx, y + (nav_h - ch) * 0.5);
        } else {
            node.children[center_idx].rect = Rect::default();
        }
    } else if let Some(&only_idx) = row_indices.first() {
        layout_row_intrinsic(&mut node.children[only_idx], 0.0, 0.0, inner_w * 0.6, fs, state);
        let w = node.children[only_idx].rect.w;
        let h = node.children[only_idx].rect.h;
        shift_tree(&mut node.children[only_idx], (x + avail_w - pad_x - w).max(left_cursor), y + (nav_h - h) * 0.5);
    }

    let _ = end_w;
    node.rect = Rect { x, y, w: avail_w, h: nav_h };
}

fn layout_hero(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let max_w = 1180.0f32.min(avail_w - 48.0).max(280.0);
    let inner_x = x + (avail_w - max_w) * 0.5;
    let pad_y = 56.0;
    let split = node.prop("split") == "true" && avail_w >= 860.0 && node.children.len() >= 2;

    if split {
        let gap = 44.0;
        // Taffy 2-column flex row (56% lead, 44% aside)
        let mut taffy: TaffyTree<()> = TaffyTree::new();
        let lead_w = (max_w - gap) * 0.56;
        let aside_w = (max_w - gap) * 0.44;
        layout_node(&mut node.children[0], 0.0, 0.0, lead_w, 800.0, fs, state);
        layout_node(&mut node.children[1], 0.0, 0.0, aside_w, 800.0, fs, state);
        let lh = node.children[0].rect.h;
        let ah = node.children[1].rect.h;

        let c0 = taffy.new_leaf(Style {
            size: Size { width: length(lead_w), height: length(lh) },
            ..Default::default()
        }).unwrap();
        let c1 = taffy.new_leaf(Style {
            size: Size { width: length(aside_w), height: length(ah) },
            ..Default::default()
        }).unwrap();
        let root_t = taffy.new_with_children(Style {
            display: Display::Flex,
            flex_direction: FlexDirection::Row,
            align_items: Some(AlignItems::Center),
            gap: Size { width: length(gap), height: length(0.0_f32) },
            size: Size { width: length(max_w), height: auto() },
            ..Default::default()
        }, &[c0, c1]).unwrap();
        taffy.compute_layout(root_t, Size { width: AvailableSpace::Definite(max_w), height: AvailableSpace::MaxContent }).unwrap();

        let l0 = taffy.layout(c0).unwrap();
        let l1 = taffy.layout(c1).unwrap();
        let lr = taffy.layout(root_t).unwrap();
        shift_tree(&mut node.children[0], inner_x + l0.location.x, y + pad_y + l0.location.y);
        shift_tree(&mut node.children[1], inner_x + l1.location.x, y + pad_y + l1.location.y);
        node.rect = Rect { x, y, w: avail_w, h: lr.size.height + pad_y * 2.0 };
    } else {
        let mut cy = y + pad_y;
        for c in &mut node.children {
            layout_node(c, inner_x, cy, max_w, 800.0, fs, state);
            cy += c.rect.h + 24.0;
        }
        node.rect = Rect { x, y, w: avail_w, h: (cy - y) + pad_y - 24.0 };
    }
}

fn layout_stat_group(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let max_w = 1140.0f32.min(avail_w - 48.0).max(280.0);
    let inner_x = x + (avail_w - max_w) * 0.5;
    let count = node.children.len().max(1);
    let cols = if avail_w < 680.0 { 1 } else { count };
    let col_w = max_w / (cols as f32);

    let mut max_row_h = 0.0f32;
    for c in &mut node.children {
        layout_node(c, 0.0, 0.0, col_w, 200.0, fs, state);
        max_row_h = max_row_h.max(c.rect.h);
    }

    let mut cy = y + 12.0;
    for (idx, c) in node.children.iter_mut().enumerate() {
        let col = idx % cols;
        let row = idx / cols;
        let cx = inner_x + (col as f32) * col_w;
        let ry = cy + (row as f32) * max_row_h;
        c.rect = Rect { x: cx, y: ry, w: col_w, h: max_row_h };
    }
    let total_rows = ((count + cols - 1) / cols) as f32;
    cy += total_rows * max_row_h + 12.0;
    node.rect = Rect { x: inner_x, y: y + 12.0, w: max_w, h: total_rows * max_row_h };
    let _ = cy;
}

fn layout_stat(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, _state: &AloftReactiveState) {
    let inner_w = (avail_w - 40.0).max(80.0);
    let (_, h1) = TextMetricsHelper::measure(fs, node.prop("label"), 13.0, 1.35, false, true, false, Some(inner_w));
    let (_, h2) = TextMetricsHelper::measure(fs, node.prop("value"), 28.0, 1.2, true, false, false, Some(inner_w));
    let (_, h3) = TextMetricsHelper::measure(fs, node.prop("description"), 12.5, 1.35, false, false, false, Some(inner_w));
    node.rect = Rect { x, y, w: avail_w, h: 20.0 + h1 + 6.0 + h2 + 6.0 + h3 + 20.0 };
}

fn layout_section(node: &mut UiNode, x: f32, y: f32, avail_w: f32, viewport_h: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let max_w = 1140.0f32.min(avail_w - 48.0).max(280.0);
    let inner_x = x + (avail_w - max_w) * 0.5;
    let mut cy = y + 40.0;

    let title = node.prop("title");
    if !title.is_empty() {
        let (_, th) = TextMetricsHelper::measure(fs, title, 28.0, 1.25, true, false, false, Some(max_w));
        cy += th + 8.0;
    }
    let subtitle = node.prop("subtitle");
    if !subtitle.is_empty() {
        let (_, sh) = TextMetricsHelper::measure(fs, subtitle, 15.5, 1.5, false, false, false, Some(max_w));
        cy += sh + 24.0;
    }

    for c in &mut node.children {
        layout_node(c, inner_x, cy, max_w, viewport_h, fs, state);
        if c.style.visible {
            cy += c.rect.h + 20.0;
        }
    }
    node.rect = Rect { x, y, w: avail_w, h: (cy - y) + 28.0 };
}

fn layout_grid(node: &mut UiNode, x: f32, y: f32, avail_w: f32, viewport_h: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let req_cols = node.style.grid_cols.max(1);
    let cols = if avail_w < 680.0 {
        1
    } else if avail_w < 1020.0 {
        req_cols.min(2)
    } else {
        req_cols
    };
    let gap = node.style.gap.max(20.0);
    let col_w = ((avail_w - gap * ((cols - 1) as f32)) / (cols as f32)).max(180.0);

    // Measure every child at column width first, then run Taffy CSS Grid for exact row/col alignment
    let mut child_heights = Vec::with_capacity(node.children.len());
    for c in &mut node.children {
        layout_node(c, 0.0, 0.0, col_w, viewport_h, fs, state);
        child_heights.push(c.rect.h);
    }

    // Equalize card heights per row just like CSS Grid stretch!
    let mut row_heights = Vec::new();
    for chunk in child_heights.chunks(cols) {
        let max_h = chunk.iter().copied().fold(0.0f32, f32::max);
        row_heights.push(max_h);
    }

    let mut taffy: TaffyTree<()> = TaffyTree::new();
    let mut leaf_ids = Vec::with_capacity(node.children.len());
    for (idx, _) in node.children.iter().enumerate() {
        let rh = row_heights[idx / cols];
        let leaf = taffy.new_leaf(Style {
            size: Size { width: length(col_w), height: length(rh) },
            ..Default::default()
        }).unwrap();
        leaf_ids.push(leaf);
    }

    let root_t = taffy.new_with_children(Style {
        display: Display::Grid,
        grid_template_columns: vec![repeat(GridTrackRepetition::Count(cols as u16), vec![fr(1.0_f32)])],
        gap: Size { width: length(gap), height: length(gap) },
        size: Size { width: length(avail_w), height: auto() },
        ..Default::default()
    }, &leaf_ids).unwrap();

    taffy.compute_layout(root_t, Size { width: AvailableSpace::Definite(avail_w), height: AvailableSpace::MaxContent }).unwrap();

    for (idx, c) in node.children.iter_mut().enumerate() {
        let l = taffy.layout(leaf_ids[idx]).unwrap();
        let target_h = row_heights[idx / cols];
        shift_tree(c, x + l.location.x, y + l.location.y);
        c.rect.h = target_h;
    }
    let gr = taffy.layout(root_t).unwrap();
    node.rect = Rect { x, y, w: avail_w, h: gr.size.height };
}

fn layout_card(node: &mut UiNode, x: f32, y: f32, avail_w: f32, viewport_h: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let pad = 24.0;
    let inner_w = (avail_w - pad * 2.0).max(120.0);
    let mut cy = y + pad;

    if !node.prop("badge").is_empty() {
        cy += 26.0 + 10.0;
    }
    if !node.prop("title").is_empty() {
        let (_, th) = TextMetricsHelper::measure(fs, node.prop("title"), 19.0, 1.3, true, false, false, Some(inner_w));
        cy += th + 8.0;
    }
    if !node.prop("text").is_empty() {
        let (_, bh) = TextMetricsHelper::measure(fs, node.prop("text"), 14.0, 1.5, false, false, false, Some(inner_w));
        cy += bh + 14.0;
    }

    let gap = node.style.gap.max(12.0);
    for c in &mut node.children {
        if !c.style.visible {
            c.rect = Rect { x: x + pad, y: cy, w: 0.0, h: 0.0 };
            continue;
        }
        layout_node(c, x + pad, cy, inner_w, viewport_h, fs, state);
        if c.rect.h > 0.0 {
            cy += c.rect.h + gap;
        }
    }
    node.rect = Rect { x, y, w: avail_w, h: (cy - y) + pad - gap.min(8.0) };
}

fn layout_code_block(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let pad_x = 18.0;
    let top_chrome = 40.0; // macOS traffic-light dots bar
    let mut cy = y + top_chrome;
    let line_w = (avail_w - pad_x * 2.0 - 28.0).max(120.0);

    for c in &mut node.children {
        let txt = c.display_text(state);
        let (_, h) = TextMetricsHelper::measure(fs, &txt, 13.0, 1.55, false, false, true, Some(line_w));
        c.rect = Rect { x: x + pad_x, y: cy, w: avail_w - pad_x * 2.0, h };
        cy += h + 3.0;
    }
    node.rect = Rect { x, y, w: avail_w, h: (cy - y) + 16.0 };
}

fn layout_row(node: &mut UiNode, x: f32, y: f32, avail_w: f32, _viewport_h: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    layout_row_intrinsic(node, x, y, avail_w, fs, state);
}

fn layout_row_intrinsic(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let gap = node.style.gap.max(12.0);
    let mut cx = x;
    let mut cy = y;
    let mut row_h = 0.0f32;
    let mut total_w = 0.0f32;

    for c in &mut node.children {
        if !c.style.visible { continue; }
        layout_node(c, 0.0, 0.0, avail_w, 600.0, fs, state);
        if cx > x && (cx - x) + c.rect.w > avail_w {
            // Flex-wrap onto next line cleanly!
            cy += row_h + gap;
            cx = x;
            row_h = 0.0;
        }
        shift_tree(c, cx, cy);
        cx += c.rect.w + gap;
        total_w = total_w.max((cx - x - gap).max(0.0));
        row_h = row_h.max(c.rect.h);
    }

    // Vertically center items inside single-line rows (e.g. NavBar links + ThemeToggle + Button)
    if (cy - y).abs() < 0.5 && row_h > 0.0 {
        for c in &mut node.children {
            if c.style.visible && c.rect.h < row_h {
                let dy = (row_h - c.rect.h) * 0.5;
                shift_tree(c, 0.0, dy);
            }
        }
    }

    node.rect = Rect { x, y, w: total_w, h: (cy - y) + row_h };
}

fn layout_column(node: &mut UiNode, x: f32, y: f32, avail_w: f32, viewport_h: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let is_page = node.element_type == "Container" && node.prop("variant") == "page";
    let pad_l = if is_page { 0.0 } else { node.style.pad_left };
    let pad_r = if is_page { 0.0 } else { node.style.pad_right };
    let pad_t = if is_page { 0.0 } else { node.style.pad_top };
    let pad_b = if is_page { 0.0 } else { node.style.pad_bottom };
    let gap = if is_page { 0.0 } else { node.style.gap.max(14.0) };

    let inner_w = (avail_w - pad_l - pad_r).max(100.0);
    let mut cy = y + pad_t;
    let mut any = false;

    for c in &mut node.children {
        if !c.style.visible { continue; }
        layout_node(c, x + pad_l, cy, inner_w, viewport_h, fs, state);
        if c.rect.h > 0.0 {
            cy += c.rect.h + gap;
            any = true;
        }
    }
    if any {
        cy -= gap;
    }
    node.rect = Rect { x, y, w: avail_w, h: (cy - y) + pad_b };
}

fn layout_footer(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, _state: &AloftReactiveState) {
    let mut h = 56.0;
    if !node.prop("text").is_empty() {
        let (_, th) = TextMetricsHelper::measure(fs, node.prop("text"), 14.5, 1.4, true, false, false, Some(avail_w - 64.0));
        h += th;
    }
    if !node.prop("subtext").is_empty() {
        let (_, sh) = TextMetricsHelper::measure(fs, node.prop("subtext"), 13.0, 1.4, false, false, false, Some(avail_w - 64.0));
        h += sh + 6.0;
    }
    node.rect = Rect { x, y, w: avail_w, h };
}

fn layout_header(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let sz = match node.prop_or("level", "h1").to_ascii_lowercase().as_str() {
        "h1" => 40.0,
        "h2" => 28.0,
        "h3" => 21.0,
        _ => 17.0,
    };
    node.style.font_size = sz;
    node.style.font_bold = true;
    node.style.line_height = 1.18;
    let txt = node.display_text(state);
    let (_, h) = TextMetricsHelper::measure(fs, &txt, sz, 1.18, true, false, false, Some(avail_w));
    node.rect = Rect { x, y, w: avail_w, h };
}

fn layout_text(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let txt = node.display_text(state);
    if txt.is_empty() {
        node.rect = Rect { x, y, w: avail_w, h: 0.0 };
        return;
    }
    let (_, h) = TextMetricsHelper::measure(
        fs,
        &txt,
        node.style.font_size,
        node.style.line_height,
        node.style.font_bold,
        node.style.font_semibold,
        node.style.font_mono,
        Some(avail_w),
    );
    node.rect = Rect { x, y, w: avail_w, h };
}

fn layout_badge(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let txt = node.display_text(state);
    let (tw, th) = TextMetricsHelper::measure(fs, &txt, 12.0, 1.25, false, true, false, Some((avail_w - 24.0).max(60.0)));
    node.rect = Rect { x, y, w: (tw + 24.0).min(avail_w), h: th + 10.0 };
}

fn layout_button(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let txt = node.display_text(state);
    let (tw, th) = TextMetricsHelper::measure(
        fs,
        &txt,
        node.style.font_size,
        1.25,
        node.style.font_bold,
        node.style.font_semibold,
        false,
        None,
    );
    let w = if node.style.full_width {
        avail_w
    } else {
        (tw + node.style.pad_left + node.style.pad_right).min(avail_w)
    };
    let h = th + node.style.pad_top + node.style.pad_bottom;
    node.rect = Rect { x, y, w, h };
}

fn layout_link(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let txt = node.display_text(state);
    let (tw, th) = TextMetricsHelper::measure(fs, &txt, node.style.font_size, 1.25, false, true, false, None);
    node.rect = Rect {
        x,
        y,
        w: (tw + node.style.pad_left + node.style.pad_right).min(avail_w),
        h: th + node.style.pad_top + node.style.pad_bottom,
    };
}

fn layout_input(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem) {
    let mut h = 0.0f32;
    if !node.prop("label").is_empty() {
        let (_, lh) = TextMetricsHelper::measure(fs, node.prop("label"), 13.0, 1.3, false, true, false, Some(avail_w));
        h += lh + 6.0;
    }
    h += 42.0; // crisp 42px input box
    let help = node.prop_or("helpText", node.prop("help-text"));
    if !help.is_empty() {
        let (_, hh) = TextMetricsHelper::measure(fs, help, 12.0, 1.35, false, false, false, Some(avail_w));
        h += hh + 4.0;
    }
    node.rect = Rect { x, y, w: avail_w, h };
}

fn layout_alert(node: &mut UiNode, x: f32, y: f32, avail_w: f32, fs: &mut FontSystem, state: &AloftReactiveState) {
    let txt = node.display_text(state);
    let inner_w = (avail_w - 52.0).max(80.0);
    let (_, th) = TextMetricsHelper::measure(fs, &txt, 13.5, 1.45, false, true, false, Some(inner_w));
    node.rect = Rect { x, y, w: avail_w, h: (th + 22.0).max(42.0) };
}

fn shift_tree(node: &mut UiNode, dx: f32, dy: f32) {
    node.rect.x += dx;
    node.rect.y += dy;
    for c in &mut node.children {
        shift_tree(c, dx, dy);
    }
}
