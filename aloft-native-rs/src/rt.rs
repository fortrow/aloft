//! Dynamic Aloft runtime value & operator semantics (1:1 parity with JS & Java `AloftRt`).

use serde_json::{Map, Value};
use std::sync::atomic::{AtomicU64, Ordering};

static RNG_STATE: AtomicU64 = AtomicU64::new(0);

fn next_rand_u64() -> u64 {
    let mut s = RNG_STATE.load(Ordering::Relaxed);
    if s == 0 {
        let seed = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_nanos() as u64)
            .unwrap_or(0x9E37_79B9_7F4A_7C15)
            ^ 0xBF58_476D_1CE4_E5B9;
        let _ = RNG_STATE.compare_exchange(0, seed | 1, Ordering::Relaxed, Ordering::Relaxed);
        s = RNG_STATE.load(Ordering::Relaxed);
    }
    let next = s.wrapping_add(0x9E37_79B9_7F4A_7C15);
    RNG_STATE.store(next, Ordering::Relaxed);
    let mut z = next;
    z = (z ^ (z >> 30)).wrapping_mul(0xBF58_476D_1CE4_E5B9);
    z = (z ^ (z >> 27)).wrapping_mul(0x94D0_49BB_1331_11EB);
    z ^ (z >> 31)
}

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

    // =========================================================================
    // Native Math Library (1:1 parity with Java & Web JS)
    // =========================================================================

    pub const PI: f64 = std::f64::consts::PI;
    pub const E: f64 = std::f64::consts::E;
    pub const TAU: f64 = std::f64::consts::TAU;

    pub fn math_abs(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).abs()) }
    pub fn math_floor(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).floor()) }
    pub fn math_ceil(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).ceil()) }
    pub fn math_round(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).round() as i64) }
    pub fn math_trunc(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).trunc()) }
    pub fn math_sign(x: &AloftVal) -> AloftVal {
        let n = Self::num(x);
        serde_json::json!(if n > 0.0 { 1.0 } else if n < 0.0 { -1.0 } else { 0.0 })
    }
    pub fn math_min(a: &AloftVal, b: &AloftVal) -> AloftVal { serde_json::json!(Self::num(a).min(Self::num(b))) }
    pub fn math_max(a: &AloftVal, b: &AloftVal) -> AloftVal { serde_json::json!(Self::num(a).max(Self::num(b))) }
    pub fn math_clamp(x: &AloftVal, lo: &AloftVal, hi: &AloftVal) -> AloftVal {
        serde_json::json!(Self::num(x).clamp(Self::num(lo), Self::num(hi)))
    }
    pub fn math_pow(base: &AloftVal, exp: &AloftVal) -> AloftVal { serde_json::json!(Self::num(base).powf(Self::num(exp))) }
    pub fn math_sqrt(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).sqrt()) }
    pub fn math_cbrt(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).cbrt()) }
    pub fn math_hypot(a: &AloftVal, b: &AloftVal) -> AloftVal { serde_json::json!(Self::num(a).hypot(Self::num(b))) }
    pub fn math_sin(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).sin()) }
    pub fn math_cos(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).cos()) }
    pub fn math_tan(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).tan()) }
    pub fn math_asin(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).asin()) }
    pub fn math_acos(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).acos()) }
    pub fn math_atan(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).atan()) }
    pub fn math_atan2(y: &AloftVal, x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(y).atan2(Self::num(x))) }
    pub fn math_log(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).ln()) }
    pub fn math_log10(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).log10()) }
    pub fn math_log2(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).log2()) }
    pub fn math_exp(x: &AloftVal) -> AloftVal { serde_json::json!(Self::num(x).exp()) }
    pub fn math_random() -> AloftVal {
        let f = (next_rand_u64() >> 11) as f64 * (1.0 / ((1u64 << 53) as f64));
        serde_json::json!(f)
    }
    pub fn math_random_int(min: &AloftVal, max: &AloftVal) -> AloftVal {
        let lo = Self::num(min).floor() as i64;
        let hi = Self::num(max).floor() as i64;
        if hi <= lo {
            serde_json::json!(lo)
        } else {
            let span = (hi as i128 - lo as i128 + 1) as u128;
            let v = lo as i128 + ((next_rand_u64() as u128) % span) as i128;
            serde_json::json!(v as i64)
        }
    }
    pub fn math_lerp(a: &AloftVal, b: &AloftVal, t: &AloftVal) -> AloftVal {
        let av = Self::num(a);
        let bv = Self::num(b);
        let tv = Self::num(t);
        serde_json::json!(av + (bv - av) * tv)
    }
    pub fn math_to_radians(deg: &AloftVal) -> AloftVal { serde_json::json!(Self::num(deg).to_radians()) }
    pub fn math_to_degrees(rad: &AloftVal) -> AloftVal { serde_json::json!(Self::num(rad).to_degrees()) }

    // =========================================================================
    // Native Parsing, String, Collection, JSON & Time Stdlib
    // =========================================================================

    pub fn parse_int(v: &AloftVal) -> AloftVal {
        serde_json::json!(Self::to_string(v).trim().parse::<i64>().unwrap_or_else(|_| Self::num(v) as i64))
    }

    pub fn parse_float(v: &AloftVal) -> AloftVal {
        serde_json::json!(Self::num(v))
    }

    pub fn to_fixed(v: &AloftVal, digits: &AloftVal) -> AloftVal {
        let d = (Self::num(digits) as i64).clamp(0, 20) as usize;
        Value::String(format!("{:.*}", d, Self::num(v)))
    }

    pub fn replace(s: &AloftVal, from: &AloftVal, to: &AloftVal) -> AloftVal {
        Value::String(Self::to_string(s).replace(&Self::to_string(from), &Self::to_string(to)))
    }

    pub fn split(s: &AloftVal, delim: &AloftVal) -> AloftVal {
        let text = Self::to_string(s);
        let d = Self::to_string(delim);
        let parts: Vec<Value> = if d.is_empty() {
            text.chars().map(|c| Value::String(c.to_string())).collect()
        } else {
            text.split(&d).map(|p| Value::String(p.to_string())).collect()
        };
        Value::Array(parts)
    }

    pub fn join(arr: &AloftVal, delim: &AloftVal) -> AloftVal {
        let d = Self::to_string(delim);
        match arr {
            Value::Array(items) => {
                let s: Vec<String> = items.iter().map(Self::to_string).collect();
                Value::String(s.join(&d))
            }
            other => Value::String(Self::to_string(other)),
        }
    }

    pub fn starts_with(s: &AloftVal, prefix: &AloftVal) -> AloftVal {
        Value::Bool(Self::to_string(s).starts_with(&Self::to_string(prefix)))
    }

    pub fn ends_with(s: &AloftVal, suffix: &AloftVal) -> AloftVal {
        Value::Bool(Self::to_string(s).ends_with(&Self::to_string(suffix)))
    }

    pub fn index_of(s: &AloftVal, sub: &AloftVal) -> AloftVal {
        let hay = Self::to_string(s);
        let ndl = Self::to_string(sub);
        serde_json::json!(hay.find(&ndl).map(|i| i as i64).unwrap_or(-1))
    }

    pub fn substr(s: &AloftVal, start: &AloftVal, len: Option<&AloftVal>) -> AloftVal {
        let chars: Vec<char> = Self::to_string(s).chars().collect();
        let st = (Self::num(start).max(0.0) as usize).min(chars.len());
        let out: String = match len {
            Some(l) => {
                let count = Self::num(l).max(0.0) as usize;
                chars[st..(st + count).min(chars.len())].iter().collect()
            }
            None => chars[st..].iter().collect(),
        };
        Value::String(out)
    }

    pub fn push(arr: &AloftVal, item: AloftVal) -> AloftVal {
        let mut out = match arr {
            Value::Array(v) => v.clone(),
            _ => Vec::new(),
        };
        out.push(item);
        Value::Array(out)
    }

    pub fn pop(arr: &AloftVal) -> AloftVal {
        match arr {
            Value::Array(v) => v.last().cloned().unwrap_or(Value::Null),
            _ => Value::Null,
        }
    }

    pub fn slice(arr: &AloftVal, start: &AloftVal, end: Option<&AloftVal>) -> AloftVal {
        let Value::Array(v) = arr else { return Value::Array(vec![]); };
        let s = (Self::num(start).max(0.0) as usize).min(v.len());
        let e = match end {
            Some(ev) => (Self::num(ev).max(0.0) as usize).clamp(s, v.len()),
            None => v.len(),
        };
        Value::Array(v[s..e].to_vec())
    }

    pub fn keys(obj: &AloftVal) -> AloftVal {
        match obj {
            Value::Object(m) => Value::Array(m.keys().map(|k| Value::String(k.clone())).collect()),
            _ => Value::Array(vec![]),
        }
    }

    pub fn values(obj: &AloftVal) -> AloftVal {
        match obj {
            Value::Object(m) => Value::Array(m.values().cloned().collect()),
            _ => Value::Array(vec![]),
        }
    }

    pub fn merge(a: &AloftVal, b: &AloftVal) -> AloftVal {
        let mut out = Map::new();
        if let Value::Object(ma) = a {
            for (k, v) in ma { out.insert(k.clone(), v.clone()); }
        }
        if let Value::Object(mb) = b {
            for (k, v) in mb { out.insert(k.clone(), v.clone()); }
        }
        Value::Object(out)
    }

    pub fn range(start: &AloftVal, end: &AloftVal) -> AloftVal {
        let s = Self::num(start) as i64;
        let e = Self::num(end) as i64;
        let mut out = Vec::new();
        let mut i = s;
        while i < e && out.len() < 100_000 {
            out.push(serde_json::json!(i));
            i += 1;
        }
        Value::Array(out)
    }

    pub fn reverse(arr: &AloftVal) -> AloftVal {
        match arr {
            Value::Array(v) => {
                let mut copy = v.clone();
                copy.reverse();
                Value::Array(copy)
            }
            _ => Value::Array(vec![]),
        }
    }

    pub fn sort(arr: &AloftVal) -> AloftVal {
        match arr {
            Value::Array(v) => {
                let mut copy = v.clone();
                copy.sort_by(|x, y| {
                    if let (Some(nx), Some(ny)) = (x.as_f64(), y.as_f64()) {
                        nx.partial_cmp(&ny).unwrap_or(std::cmp::Ordering::Equal)
                    } else {
                        Self::to_string(x).cmp(&Self::to_string(y))
                    }
                });
                Value::Array(copy)
            }
            _ => Value::Array(vec![]),
        }
    }

    pub fn json_encode(v: &AloftVal) -> AloftVal {
        Value::String(v.to_string())
    }

    pub fn json_decode(s: &AloftVal) -> AloftVal {
        serde_json::from_str(&Self::to_string(s)).unwrap_or(Value::Null)
    }

    pub fn now() -> AloftVal {
        let ms = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_millis() as i64)
            .unwrap_or(0);
        serde_json::json!(ms)
    }

    pub fn iso_now() -> AloftVal {
        let secs = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or(0);
        Value::String(format!("epoch:{secs}s"))
    }

    pub fn log(v: &AloftVal) -> AloftVal {
        println!("[Aloft] {}", Self::to_string(v));
        v.clone()
    }
}
