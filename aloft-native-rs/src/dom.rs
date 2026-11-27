//! Unified HTML-DOM-parity registry (`#id` -> `AloftElementRef`) and `AloftReactiveState`
//! shared identically across Windows, Linux, macOS, Android, and iOS.

use crate::rt::AloftVal;
use crate::security::SecretText;
use serde_json::{Map, Value};
use std::cell::RefCell;
use std::collections::{BTreeMap, HashSet};
use std::rc::Rc;

#[derive(Debug, Clone)]
pub struct AloftElementRef {
    pub id: String,
    pub tag_name: String,
    value: String,
    secret_value: SecretText,
    pub is_secret: bool,
    pub text_content: String,
    pub class_name: String,
    pub hidden: bool,
    pub disabled: bool,
    pub checked: bool,
    /// Standard content text is browser-selectable by default unless `select-none` is applied.
    pub text_selectable: bool,
    pub inline_styles: BTreeMap<String, String>,
    pub attributes: BTreeMap<String, String>,
}

impl AloftElementRef {
    pub fn new(id: &str, tag_name: &str) -> Self {
        Self {
            id: id.trim_start_matches('#').to_string(),
            tag_name: tag_name.to_string(),
            value: String::new(),
            secret_value: SecretText::default(),
            is_secret: false,
            text_content: String::new(),
            class_name: String::new(),
            hidden: false,
            disabled: false,
            checked: false,
            text_selectable: true,
            inline_styles: BTreeMap::new(),
            attributes: BTreeMap::new(),
        }
    }

    pub fn value(&self) -> &str {
        if self.is_secret { self.secret_value.as_str() } else { &self.value }
    }

    pub fn set_value(&mut self, v: impl Into<String>) {
        let s = v.into();
        if self.is_secret {
            self.secret_value.set(s);
            self.value.clear();
        } else {
            self.value = s;
        }
    }

    pub fn set_class_name(&mut self, cls: impl Into<String>) {
        self.class_name = cls.into().trim().to_string();
        let tokens: HashSet<&str> = self.class_name.split_whitespace().collect();
        self.hidden = tokens.contains("hidden");
        self.text_selectable = !tokens.contains("select-none");
    }

    pub fn class_add(&mut self, tokens: &str) {
        let mut list: Vec<String> = self.class_name.split_whitespace().map(String::from).collect();
        for tok in tokens.split_whitespace() {
            if !list.iter().any(|x| x == tok) {
                list.push(tok.to_string());
            }
        }
        self.set_class_name(list.join(" "));
    }

    pub fn class_remove(&mut self, tokens: &str) {
        let remove: HashSet<&str> = tokens.split_whitespace().collect();
        let kept: Vec<&str> = self.class_name.split_whitespace().filter(|t| !remove.contains(t)).collect();
        self.set_class_name(kept.join(" "));
    }

    pub fn class_toggle(&mut self, token: &str) -> bool {
        if self.class_contains(token) {
            self.class_remove(token);
            false
        } else {
            self.class_add(token);
            true
        }
    }

    pub fn class_contains(&self, token: &str) -> bool {
        self.class_name.split_whitespace().any(|t| t == token.trim())
    }

    pub fn set_style(&mut self, prop: &str, value: &str) {
        let key = prop.trim().to_ascii_lowercase();
        if value.trim().is_empty() {
            self.inline_styles.remove(&key);
        } else {
            self.inline_styles.insert(key, value.trim().to_string());
        }
    }

    pub fn to_snapshot(&self) -> Value {
        let mut m = Map::new();
        m.insert("value".into(), Value::String(self.value().to_string()));
        m.insert("textContent".into(), Value::String(self.text_content.clone()));
        m.insert("className".into(), Value::String(self.class_name.clone()));
        m.insert("hidden".into(), Value::Bool(self.hidden));
        m.insert("disabled".into(), Value::Bool(self.disabled));
        m.insert("checked".into(), Value::Bool(self.checked));
        Value::Object(m)
    }

    pub fn apply_patch(&mut self, patch: &Map<String, Value>) {
        if let Some(v) = patch.get("value").and_then(Value::as_str) {
            self.set_value(v);
        }
        if let Some(t) = patch.get("textContent").or_else(|| patch.get("innerText")).and_then(Value::as_str) {
            self.text_content = t.to_string();
        }
        if let Some(c) = patch.get("className").and_then(Value::as_str) {
            self.set_class_name(c);
        }
        if let Some(h) = patch.get("hidden").and_then(Value::as_bool) {
            self.hidden = h;
            if h { self.class_add("hidden"); } else { self.class_remove("hidden"); }
        }
        if let Some(d) = patch.get("disabled").and_then(Value::as_bool) {
            self.disabled = d;
        }
        if let Some(ch) = patch.get("checked").and_then(Value::as_bool) {
            self.checked = ch;
        }
    }
}

pub type SharedElementRef = Rc<RefCell<AloftElementRef>>;

#[derive(Clone, Default)]
pub struct AloftDomRegistry {
    elements: Rc<RefCell<BTreeMap<String, SharedElementRef>>>,
    dirty: Rc<RefCell<bool>>,
}

impl AloftDomRegistry {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn register(&self, id: &str, tag_name: &str) -> SharedElementRef {
        let key = id.trim_start_matches('#').to_string();
        let mut map = self.elements.borrow_mut();
        if let Some(existing) = map.get(&key) {
            return existing.clone();
        }
        let created = Rc::new(RefCell::new(AloftElementRef::new(&key, tag_name)));
        map.insert(key, created.clone());
        created
    }

    pub fn get(&self, id: &str) -> SharedElementRef {
        self.register(id, "div")
    }

    pub fn mark_dirty(&self) {
        *self.dirty.borrow_mut() = true;
    }

    pub fn take_dirty(&self) -> bool {
        let mut d = self.dirty.borrow_mut();
        let was = *d;
        *d = false;
        was
    }

    pub fn to_dom_snapshot(&self) -> Value {
        let mut out = Map::new();
        for (k, v) in self.elements.borrow().iter() {
            out.insert(k.clone(), v.borrow().to_snapshot());
        }
        Value::Object(out)
    }

    pub fn apply_dom_patch(&self, patch: &Map<String, Value>) {
        for (k, v) in patch {
            if let Some(obj) = v.as_object() {
                let el = self.get(k);
                el.borrow_mut().apply_patch(obj);
            }
        }
        self.mark_dirty();
    }
}

#[derive(Clone, Default)]
pub struct AloftReactiveState {
    values: Rc<RefCell<BTreeMap<String, AloftVal>>>,
    dirty: Rc<RefCell<bool>>,
}

impl AloftReactiveState {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn get(&self, key: &str) -> AloftVal {
        self.values.borrow().get(key).cloned().unwrap_or(Value::Null)
    }

    pub fn get_string(&self, key: &str) -> String {
        let clean = key.trim().trim_start_matches("this.").replace("::", ".");
        let val = self.get(&clean);
        if !val.is_null() {
            return crate::rt::AloftRt::to_string(&val);
        }
        if let Some(dot) = clean.find('.') {
            let short = &clean[dot + 1..];
            let sv = self.get(short);
            if !sv.is_null() {
                return crate::rt::AloftRt::to_string(&sv);
            }
        }
        String::new()
    }

    /// Interpolates `${key}`, `${this.key}`, and `${Model::field}` placeholders against reactive state.
    pub fn interpolate(&self, template: &str) -> String {
        if !template.contains("${") {
            return template.to_string();
        }
        let mut out = String::with_capacity(template.len());
        let mut rest = template;
        while let Some(start) = rest.find("${") {
            out.push_str(&rest[..start]);
            let after = &rest[start + 2..];
            if let Some(end) = after.find('}') {
                let expr = after[..end].trim();
                out.push_str(&self.get_string(expr));
                rest = &after[end + 1..];
            } else {
                out.push_str(&rest[start..]);
                return out;
            }
        }
        out.push_str(rest);
        out
    }

    /// Evaluates a simple conditional visibility expression (`key`, `!key`, `a == 'b'`, `a != ''`).
    pub fn eval_condition(&self, expr: &str) -> bool {
        let mut s = expr.trim();
        if s.is_empty() {
            return true;
        }
        let negated = if let Some(stripped) = s.strip_prefix('!') {
            s = stripped.trim();
            true
        } else {
            false
        };
        let result = if let Some((lhs, rhs)) = s.split_once("==") {
            let lv = self.get_string(lhs.trim());
            let rv = rhs.trim().trim_matches('"').trim_matches('\'');
            lv == rv
        } else if let Some((lhs, rhs)) = s.split_once("!=") {
            let lv = self.get_string(lhs.trim());
            let rv = rhs.trim().trim_matches('"').trim_matches('\'');
            lv != rv
        } else {
            let v = self.get(s.trim_start_matches("this.").replace("::", ".").as_str());
            match v {
                Value::Null => false,
                Value::Bool(b) => b,
                Value::Number(n) => n.as_f64().unwrap_or(0.0) != 0.0,
                Value::String(st) => !st.is_empty(),
                Value::Array(arr) => !arr.is_empty(),
                Value::Object(map) => !map.is_empty(),
            }
        };
        if negated { !result } else { result }
    }

    pub fn set(&self, key: &str, val: AloftVal) {
        self.values.borrow_mut().insert(key.to_string(), val);
        *self.dirty.borrow_mut() = true;
    }

    pub fn take_dirty(&self) -> bool {
        let mut d = self.dirty.borrow_mut();
        let was = *d;
        *d = false;
        was
    }

    pub fn to_state_snapshot(&self) -> Value {
        let mut m = Map::new();
        for (k, v) in self.values.borrow().iter() {
            m.insert(k.clone(), v.clone());
        }
        Value::Object(m)
    }

    pub fn apply_state_patch(&self, patch: &Map<String, Value>) {
        let mut map = self.values.borrow_mut();
        for (k, v) in patch {
            map.insert(k.clone(), v.clone());
        }
        *self.dirty.borrow_mut() = true;
    }
}
