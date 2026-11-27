//! Dynamic Aloft runtime value & operator semantics (1:1 parity with JS & Java `AloftRt`).

use serde_json::{Map, Value};

pub type AloftVal = Value;

pub struct AloftRt;

impl AloftRt {
    pub fn truthy(v: &AloftVal) -> bool {
        match v {
            Value::Null => false,
            Value::Bool(b) => *b,
            Value::Number(n) => n.as_f64().map(|x| x != 0.0 && !x.is_nan()).unwrap_or(false),
            Value::String(s) => !s.is_empty() && !s.eq_ignore_ascii_case("false"),
            Value::Array(a) => !a.is_empty(),
            Value::Object(m) => !m.is_empty(),
        }
    }

    pub fn to_string(v: &AloftVal) -> String {
        match v {
            Value::Null => String::new(),
            Value::Bool(b) => b.to_string(),
            Value::Number(n) => n.to_string(),
            Value::String(s) => s.clone(),
            other => other.to_string(),
        }
    }

    pub fn num(v: &AloftVal) -> f64 {
        match v {
            Value::Number(n) => n.as_f64().unwrap_or(0.0),
            Value::Bool(b) => if *b { 1.0 } else { 0.0 },
            Value::String(s) => s.trim().parse::<f64>().unwrap_or(0.0),
            _ => 0.0,
        }
    }

    pub fn eq(a: &AloftVal, b: &AloftVal) -> bool {
        if a == b {
            return true;
        }
        Self::to_string(a) == Self::to_string(b)
    }

    pub fn neq(a: &AloftVal, b: &AloftVal) -> bool {
        !Self::eq(a, b)
    }

    pub fn add(a: &AloftVal, b: &AloftVal) -> AloftVal {
        if a.is_string() || b.is_string() {
            return Value::String(format!("{}{}", Self::to_string(a), Self::to_string(b)));
        }
        serde_json::json!(Self::num(a) + Self::num(b))
    }

    pub fn sub(a: &AloftVal, b: &AloftVal) -> AloftVal {
        serde_json::json!(Self::num(a) - Self::num(b))
    }

    pub fn mul(a: &AloftVal, b: &AloftVal) -> AloftVal {
        serde_json::json!(Self::num(a) * Self::num(b))
    }

    pub fn div(a: &AloftVal, b: &AloftVal) -> AloftVal {
        let d = Self::num(b);
        if d == 0.0 { serde_json::json!(0.0) } else { serde_json::json!(Self::num(a) / d) }
    }

    pub fn rem(a: &AloftVal, b: &AloftVal) -> AloftVal {
        let d = Self::num(b);
        if d == 0.0 { serde_json::json!(0.0) } else { serde_json::json!(Self::num(a) % d) }
    }

    pub fn lt(a: &AloftVal, b: &AloftVal) -> bool { Self::num(a) < Self::num(b) }
    pub fn lte(a: &AloftVal, b: &AloftVal) -> bool { Self::num(a) <= Self::num(b) }
    pub fn gt(a: &AloftVal, b: &AloftVal) -> bool { Self::num(a) > Self::num(b) }
    pub fn gte(a: &AloftVal, b: &AloftVal) -> bool { Self::num(a) >= Self::num(b) }

    pub fn trim(v: &AloftVal) -> AloftVal {
        Value::String(Self::to_string(v).trim().to_string())
    }

    pub fn lower(v: &AloftVal) -> AloftVal {
        Value::String(Self::to_string(v).to_lowercase())
    }

    pub fn upper(v: &AloftVal) -> AloftVal {
        Value::String(Self::to_string(v).to_uppercase())
    }

    pub fn contains(target: &AloftVal, needle: &AloftVal) -> bool {
        match target {
            Value::Array(arr) => arr.iter().any(|x| Self::eq(x, needle)),
            Value::Object(map) => map.contains_key(&Self::to_string(needle)),
            _ => Self::to_string(target).contains(&Self::to_string(needle)),
        }
    }

    pub fn len(v: &AloftVal) -> i64 {
        match v {
            Value::Null => 0,
            Value::String(s) => s.chars().count() as i64,
            Value::Array(a) => a.len() as i64,
            Value::Object(m) => m.len() as i64,
            other => Self::to_string(other).chars().count() as i64,
        }
    }

    pub fn prop(target: &AloftVal, name: &str) -> AloftVal {
        if name == "length" || name == "size" {
            return serde_json::json!(Self::len(target));
        }
        if let Value::Object(map) = target {
            return map.get(name).cloned().unwrap_or(Value::Null);
        }
        Value::Null
    }

    pub fn obj(entries: Vec<(&str, AloftVal)>) -> AloftVal {
        let mut m = Map::new();
        for (k, v) in entries {
            m.insert(k.to_string(), v);
        }
        Value::Object(m)
    }
}
