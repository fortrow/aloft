//! Retained UI scene graph node (`UiNode`) bound to `AloftElementRef` and reactive state.

use crate::dom::{AloftDomRegistry, AloftReactiveState, SharedElementRef};
use crate::style::{AloftComputedStyle, AloftStyleResolver, AloftThemeTokens};
use std::collections::BTreeMap;
use std::rc::Rc;

pub type EventCallback = Rc<dyn Fn()>;

#[derive(Debug, Clone, Copy, Default)]
pub struct Rect {
    pub x: f32,
    pub y: f32,
    pub w: f32,
    pub h: f32,
}

impl Rect {
    pub fn contains(&self, px: f32, py: f32) -> bool {
        px >= self.x && px <= self.x + self.w && py >= self.y && py <= self.y + self.h
    }
}

#[derive(Debug, Clone, Default)]
pub struct NodeInteraction {
    pub hovered: bool,
    pub pressed: bool,
    pub focused: bool,
    pub caret: usize,
    pub sel_anchor: usize,
    pub sel_focus: usize,
    pub dropdown_open: bool,
}

impl NodeInteraction {
    pub fn selection_range(&self) -> Option<(usize, usize)> {
        if self.sel_anchor == self.sel_focus {
            None
        } else {
            Some((self.sel_anchor.min(self.sel_focus), self.sel_anchor.max(self.sel_focus)))
        }
    }
}

pub struct UiNode {
    pub uid: u64,
    pub element_type: String,
    pub el_ref: SharedElementRef,
    pub props: BTreeMap<String, String>,
    pub list_props: BTreeMap<String, Vec<String>>,
    pub table_rows: Vec<Vec<String>>,
    pub events: BTreeMap<String, EventCallback>,
    pub children: Vec<UiNode>,
    pub named_slot: Option<String>,
    pub bind_state_key: Option<String>,
    pub rect: Rect,
    pub interaction: NodeInteraction,
    pub style: AloftComputedStyle,
}

impl UiNode {
    pub fn new(
        uid: u64,
        element_type: &str,
        id: &str,
        props: BTreeMap<String, String>,
        events: BTreeMap<String, EventCallback>,
        children: Vec<UiNode>,
        dom: &AloftDomRegistry,
        theme: &AloftThemeTokens,
    ) -> Self {
        let el_ref = if !id.is_empty() {
            dom.register(id, &element_type.to_ascii_lowercase())
        } else {
            std::rc::Rc::new(std::cell::RefCell::new(crate::dom::AloftElementRef::new(
                "",
                &element_type.to_ascii_lowercase(),
            )))
        };

        let init_classes = compute_initial_classes(element_type, &props);
        {
            let mut r = el_ref.borrow_mut();
            r.set_class_name(init_classes);
            if matches!(element_type, "Button" | "IconButton" | "ThemeToggle" | "ThemeSelector") {
                r.text_selectable = false;
            }
            if element_type == "Input"
                && props.get("type").map(|t| t.eq_ignore_ascii_case("password")).unwrap_or(false)
            {
                r.is_secret = true;
            }
            if let Some(txt) = props.get("text").or_else(|| props.get("message")) {
                if r.text_content.is_empty() {
                    r.text_content = txt.clone();
                }
            }
            if let Some(val) = props.get("value") {
                if r.value().is_empty() {
                    r.set_value(val.clone());
                }
            }
        }

        let style = {
            let r = el_ref.borrow();
            AloftStyleResolver::resolve(theme, &r.class_name, &r.inline_styles)
        };
        let bind_state_key = props.get("bind").filter(|s| !s.is_empty()).cloned();

        Self {
            uid,
            element_type: element_type.to_string(),
            el_ref,
            props,
            list_props: BTreeMap::new(),
            table_rows: Vec::new(),
            events,
            children,
            named_slot: None,
            bind_state_key,
            rect: Rect::default(),
            interaction: NodeInteraction::default(),
            style,
        }
    }

    pub fn with_slot(mut self, slot: &str) -> Self {
        self.named_slot = Some(slot.to_string());
        self
    }

    pub fn prop(&self, key: &str) -> &str {
        self.props.get(key).map(String::as_str).unwrap_or("")
    }

    pub fn prop_or<'a>(&'a self, key: &str, fallback: &'a str) -> &'a str {
        self.props.get(key).map(String::as_str).filter(|s| !s.is_empty()).unwrap_or(fallback)
    }

    pub fn display_text(&self, state: &AloftReactiveState) -> String {
        if let Some(ref key) = self.bind_state_key {
            let v = state.get_string(key);
            if !v.is_empty() {
                return v;
            }
        }
        let raw = {
            let r = self.el_ref.borrow();
            if !r.text_content.is_empty() {
                r.text_content.clone()
            } else {
                self.prop("text").to_string()
            }
        };
        state.interpolate(&raw)
    }

    pub fn refresh_styles(&mut self, theme: &AloftThemeTokens, state: &AloftReactiveState) {
        if let Some(cond) = self.props.get("show").or_else(|| self.props.get("visibleIf")) {
            let visible = state.eval_condition(cond);
            let mut r = self.el_ref.borrow_mut();
            r.hidden = !visible;
            if !visible { r.class_add("hidden"); } else { r.class_remove("hidden"); }
        }
        if let Some(ref key) = self.bind_state_key {
            let v = state.get_string(key);
            if !v.is_empty() {
                self.el_ref.borrow_mut().text_content = v;
            }
        }
        {
            let r = self.el_ref.borrow();
            self.style = AloftStyleResolver::resolve(theme, &r.class_name, &r.inline_styles);
            if r.hidden {
                self.style.visible = false;
            }
        }
        for c in &mut self.children {
            c.refresh_styles(theme, state);
        }
    }

    pub fn is_interactive(&self) -> bool {
        matches!(
            self.element_type.as_str(),
            "Button" | "IconButton" | "Link" | "Input" | "ThemeToggle" | "ThemeSelector" | "DropDown" | "Select"
        )
    }
}

fn compute_initial_classes(element_type: &str, props: &BTreeMap<String, String>) -> String {
    let mut cls = Vec::new();
    match element_type {
        "Button" | "IconButton" => cls.push("btn".to_string()),
        "Card" => cls.push("card".to_string()),
        "Alert" => cls.push("alert".to_string()),
        "Badge" => cls.push("badge".to_string()),
        "Input" => cls.push("input".to_string()),
        "DropDown" | "Select" => cls.push("select".to_string()),
        "NavBar" => cls.push("navbar".to_string()),
        "Footer" => cls.push("footer".to_string()),
        "CodeBlock" => cls.push("mockup-code".to_string()),
        "Container" => cls.push("page".to_string()),
        _ => {}
    }

    if let Some(variant) = props.get("variant") {
        for tok in variant.split(|c: char| c.is_whitespace() || c == ',') {
            let t = tok.trim();
            if t.is_empty() { continue; }
            if t == "soft" {
                cls.push("soft".to_string());
                continue;
            }
            match element_type {
                "Button" | "IconButton" => cls.push(format!("btn-{t}")),
                "Alert" => cls.push(format!("alert-{t}")),
                "Badge" => cls.push(format!("badge-{t}")),
                _ => cls.push(t.to_string()),
            }
        }
    }

    if let Some(size) = props.get("size") {
        let sz = size.trim();
        if !sz.is_empty() && matches!(element_type, "Button" | "IconButton") {
            cls.push(format!("btn-{sz}"));
        }
    }

    if props.get("fullWidth").map(|v| v == "true").unwrap_or(false)
        || props.get("block").map(|v| v == "true").unwrap_or(false)
    {
        cls.push("w-full".to_string());
    }
    if props.get("hidden").map(|v| v == "true").unwrap_or(false) {
        cls.push("hidden".to_string());
    }
    if let Some(cols) = props.get("columns") {
        if let Ok(n) = cols.trim().parse::<usize>() {
            cls.push(format!("grid-cols-{n}"));
        }
    }
    if let Some(gap) = props.get("gap") {
        let g = match gap.trim() {
            "xs" => "1",
            "sm" => "2",
            "md" => "4",
            "lg" => "6",
            "xl" => "8",
            other => other,
        };
        cls.push(format!("gap-{g}"));
    }
    if let Some(extra) = props.get("class") {
        cls.push(extra.clone());
    }
    cls.join(" ")
}
