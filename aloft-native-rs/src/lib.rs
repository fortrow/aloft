#![forbid(unsafe_code)]
//! Unified Aloft Native UI Runtime (`aloft-runtime`):
//! Hand-built HTML/CSS/JS-grade display controls on `taffy` (W3C Flexbox & Grid) +
//! `cosmic-text` (HarfBuzz/Swash subpixel fonts & selectable text) +
//! `tiny-skia` (anti-aliased vector graphics, shadows & SVG icons) +
//! `winit`/`softbuffer` (Windows, Linux, macOS, Android, iOS) + built-in memory/TLS security.

pub mod capabilities;
pub mod dom;
pub mod engine;
pub mod layout;
pub mod node;
pub mod painter;
pub mod rpc;
pub mod rt;
pub mod security;
pub mod style;
pub mod svg;

pub use capabilities::{AloftCapabilityRegistry, CapabilityEventListener, CapabilityHandler};
pub use dom::{AloftDomRegistry, AloftElementRef, AloftReactiveState, SharedElementRef};
pub use engine::{AloftScene, AloftSceneContext};
pub use node::{EventCallback, Rect, UiNode};
pub use rpc::AloftRpcClient;
pub use rt::{AloftRt, AloftVal};
pub use security::{sanitize_route, AloftSecurityConfig, SecretText};
pub use style::{AloftComputedStyle, AloftStyleResolver, AloftThemeTokens, Rgba};

use std::collections::BTreeMap;

/// Ergonomic builder helper used by generated Rust UI code (`RustUiTreeEmitter`).
pub fn ui_el(
    ctx: &AloftSceneContext,
    element_type: &str,
    id: &str,
    props: &[(&str, &str)],
    events: Vec<(&str, EventCallback)>,
    children: Vec<UiNode>,
) -> UiNode {
    let mut pmap = BTreeMap::new();
    for (k, v) in props {
        pmap.insert((*k).to_string(), (*v).to_string());
    }
    let mut emap = BTreeMap::new();
    for (k, cb) in events {
        emap.insert((*k).to_string(), cb);
    }
    UiNode::new(
        ctx.next_uid(),
        element_type,
        id,
        pmap,
        emap,
        children,
        &ctx.dom,
        &ctx.theme,
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn security_blocks_dangerous_schemes_and_insecure_http_in_strict_mode() {
        let mut sec = AloftSecurityConfig::default();
        sec.require_https = true;
        assert!(sec.validate_outbound_url("https://api.aloft.dev/__aloft/status", "https://api.aloft.dev").is_ok());
        assert!(sec.validate_outbound_url("http://127.0.0.1:8080/__aloft/status", "http://127.0.0.1:8080").is_ok());
        assert!(sec.validate_outbound_url("http://evil.example.com/steal", "https://api.aloft.dev").is_err());
        assert!(sec.validate_outbound_url("file:///etc/passwd", "https://api.aloft.dev").is_err());
        assert!(sanitize_route("javascript:alert(1)").is_none());
        assert!(sanitize_route("../etc/passwd").is_none());
        assert_eq!(sanitize_route("/login").as_deref(), Some("/login"));
    }

    #[test]
    fn dom_element_selectable_by_default_and_secret_zeroize() {
        let dom = AloftDomRegistry::new();
        let el = dom.register("status", "div");
        assert!(el.borrow().text_selectable);
        el.borrow_mut().class_add("alert-success select-none");
        assert!(!el.borrow().text_selectable);
        el.borrow_mut().class_remove("select-none");
        assert!(el.borrow().text_selectable);

        let pw = dom.register("pw", "input");
        pw.borrow_mut().is_secret = true;
        pw.borrow_mut().set_value("super-secret");
        assert_eq!(pw.borrow().value(), "super-secret");
    }

    #[test]
    fn svg_icons_and_headless_render_work() {
        assert!(svg::resolve_icon_path("sun").is_some());
        assert!(svg::resolve_icon_path("moon").is_some());
        assert!(svg::parse_svg_d(svg::resolve_icon_path("check-circle").unwrap()).is_some());

        let theme = AloftThemeTokens::default();
        let rpc = AloftRpcClient::new("http://127.0.0.1:8080", AloftSecurityConfig::default());
        let mut scene = AloftScene::new("Test App", theme, rpc);
        scene.register_route("/", Box::new(|ctx| {
            ui_el(ctx, "Container", "", &[("variant", "page")], vec![], vec![
                ui_el(ctx, "Header", "h1", &[("text", "Hello Aloft Rust"), ("level", "h1")], vec![], vec![]),
                ui_el(ctx, "Button", "btn1", &[("text", "Click Me"), ("variant", "primary")], vec![], vec![]),
            ])
        }));
        scene.navigate("/");
        let pix = scene.render_to_pixmap(640, 480, 1.0);
        assert_eq!(pix.width(), 640);
        assert_eq!(pix.height(), 480);
    }

    #[test]
    fn reactive_interpolation_and_conditional_visibility_work() {
        let state = AloftReactiveState::new();
        state.set("User.name", serde_json::json!("Alex Rivera"));
        state.set("role", serde_json::json!("admin"));
        state.set("hasError", serde_json::json!(false));

        assert_eq!(state.interpolate("Hello, ${User::name}!"), "Hello, Alex Rivera!");
        assert_eq!(state.interpolate("Role: ${this.role}"), "Role: admin");
        assert!(state.eval_condition("User.name"));
        assert!(state.eval_condition("role == 'admin'"));
        assert!(!state.eval_condition("hasError"));
        assert!(state.eval_condition("!hasError"));
    }

    #[test]
    fn dynamic_capabilities_deep_links_and_custom_registration_work() {
        let caps = AloftCapabilityRegistry::with_builtins();
        assert!(caps.has("camera"));
        assert!(caps.has("bluetooth"));
        assert!(caps.has("applinks"));
        assert!(caps.has("clipboard"));

        // Clipboard round-trip
        caps.invoke("clipboard", "writeText", serde_json::json!({"text": "aloft-rocks"})).unwrap();
        let read = caps.invoke("clipboard", "readText", serde_json::json!({})).unwrap();
        assert_eq!(read["text"], "aloft-rocks");

        // Deep link parsing + event listener + route extraction
        let received = std::rc::Rc::new(std::cell::RefCell::new(String::new()));
        let rec_clone = received.clone();
        caps.on("applinks", "deepLink", std::rc::Rc::new(move |_ev, payload| {
            *rec_clone.borrow_mut() = payload["route"].as_str().unwrap_or("").to_string();
        }));
        let route = caps.handle_incoming_deep_link("https://app.extendedweb.io/invite/abc?ref=ws");
        assert_eq!(route.as_deref(), Some("/invite/abc"));
        assert_eq!(*received.borrow(), "/invite/abc");

        // Dynamic custom module capability override
        caps.register("nfc", "NFC reader", true, std::rc::Rc::new(|action, _| {
            Ok(serde_json::json!({"action": action, "tag": "04:AA:BB"}))
        }));
        let nfc_res = caps.invoke("nfc", "readTag", serde_json::json!({})).unwrap();
        assert_eq!(nfc_res["tag"], "04:AA:BB");
    }

    #[test]
    fn native_math_stdlib_and_mount_slot_helpers_work() {
        // Math constants & functions
        assert!((AloftRt::PI - std::f64::consts::PI).abs() < 1e-12);
        assert!((AloftRt::TAU - std::f64::consts::TAU).abs() < 1e-12);
        assert_eq!(AloftRt::math_clamp(&serde_json::json!(150), &serde_json::json!(0), &serde_json::json!(100)), serde_json::json!(100.0));
        assert_eq!(AloftRt::math_lerp(&serde_json::json!(10), &serde_json::json!(20), &serde_json::json!(0.5)), serde_json::json!(15.0));
        assert_eq!(AloftRt::math_hypot(&serde_json::json!(3), &serde_json::json!(4)), serde_json::json!(5.0));
        assert_eq!(AloftRt::math_round(&serde_json::json!(3.6)), serde_json::json!(4));
        let rnd = AloftRt::math_random().as_f64().unwrap();
        assert!((0.0..1.0).contains(&rnd));
        let rint = AloftRt::math_random_int(&serde_json::json!(5), &serde_json::json!(10)).as_i64().unwrap();
        assert!((5..=10).contains(&rint));

        // Stdlib functions
        assert_eq!(AloftRt::to_fixed(&serde_json::json!(3.14159), &serde_json::json!(2)), serde_json::json!("3.14"));
        let parts = AloftRt::split(&serde_json::json!("a,b,c"), &serde_json::json!(","));
        assert_eq!(AloftRt::join(&parts, &serde_json::json!("-")), serde_json::json!("a-b-c"));
        assert_eq!(AloftRt::replace(&serde_json::json!("hello world"), &serde_json::json!("world"), &serde_json::json!("aloft")), serde_json::json!("hello aloft"));
        assert_eq!(AloftRt::range(&serde_json::json!(1), &serde_json::json!(4)), serde_json::json!([1, 2, 3]));
        assert_eq!(AloftRt::sort(&serde_json::json!([3, 1, 2])), serde_json::json!([1, 2, 3]));
        let encoded = AloftRt::json_encode(&serde_json::json!({"ok": true}));
        assert_eq!(AloftRt::json_decode(&encoded)["ok"], serde_json::json!(true));

        // Dynamic mount, unmount, slots, visibility, title & toasts on AloftSceneContext
        let theme = AloftThemeTokens::default();
        let rpc = AloftRpcClient::new("http://127.0.0.1:8080", AloftSecurityConfig::default());
        let scene = AloftScene::new("Native Test", theme, rpc);
        let ctx = &scene.ctx;

        ctx.set_slot("sidebar", "NavPanel");
        assert_eq!(ctx.get_slot("sidebar").as_deref(), Some("NavPanel"));
        ctx.clear_slot("sidebar");
        assert!(ctx.get_slot("sidebar").is_none());

        ctx.mount("#modal-root", "ConfirmDialog");
        assert_eq!(ctx.pending_mounts.borrow().len(), 1);
        let modal = ctx.dom.register("modal-root", "div");
        modal.borrow_mut().text_content = "Open".to_string();
        ctx.unmount("#modal-root");
        assert!(modal.borrow().hidden);
        assert!(modal.borrow().text_content.is_empty());

        let panel = ctx.dom.register("panel", "div");
        ctx.hide("panel");
        assert!(panel.borrow().hidden);
        ctx.show("panel");
        assert!(!panel.borrow().hidden);
        ctx.toggle("panel");
        assert!(panel.borrow().hidden);

        ctx.set_title("Dashboard — Aloft");
        assert_eq!(ctx.window_title.borrow().as_deref(), Some("Dashboard — Aloft"));
        ctx.toast("Saved", "Changes written.", "success");
        assert_eq!(ctx.toasts.borrow().len(), 1);
    }
}
