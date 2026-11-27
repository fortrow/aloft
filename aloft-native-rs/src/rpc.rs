//! Memory-safe TLS 1.3 (`rustls` via `ureq`) RPC client with built-in security enforcement:
//! HTTPS checks, host allowlisting, bounded request/response sizes, and timeouts.

use crate::dom::{AloftDomRegistry, AloftReactiveState};
use crate::rt::AloftVal;
use crate::security::AloftSecurityConfig;
use serde_json::{json, Value};
use std::io::Read;
use std::time::Duration;

#[derive(Clone)]
pub struct AloftRpcClient {
    api_base_url: String,
    security: AloftSecurityConfig,
}

impl AloftRpcClient {
    pub fn new(api_base_url: impl Into<String>, security: AloftSecurityConfig) -> Self {
        let base = api_base_url.into().trim_end_matches('/').to_string();
        Self { api_base_url: base, security }
    }

    pub fn api_base_url(&self) -> &str {
        &self.api_base_url
    }

    pub fn security(&self) -> &AloftSecurityConfig {
        &self.security
    }

    pub fn call(&self, target: &str, func: &str, args: Vec<AloftVal>) -> Result<AloftVal, String> {
        let url = format!("{}/__aloft/call/{}/{}", self.api_base_url, target, func);
        let parsed = self.post_json(&url, &Value::Array(args))?;
        Ok(parsed.get("result").cloned().unwrap_or(Value::Null))
    }

    pub fn invoke_backend_update(
        &self,
        owner: &str,
        func: &str,
        args: Vec<AloftVal>,
        dom: &AloftDomRegistry,
        state: &AloftReactiveState,
    ) -> Result<(), String> {
        let url = format!("{}/__aloft/update/{}/{}", self.api_base_url, owner, func);
        let payload = json!({
            "args": args,
            "dom": dom.to_dom_snapshot(),
            "state": state.to_state_snapshot(),
        });
        let parsed = self.post_json(&url, &payload)?;
        if let Some(st) = parsed.get("state").and_then(Value::as_object) {
            state.apply_state_patch(st);
        }
        if let Some(dm) = parsed.get("dom").and_then(Value::as_object) {
            dom.apply_dom_patch(dm);
        }
        Ok(())
    }

    fn post_json(&self, raw_url: &str, body: &Value) -> Result<Value, String> {
        let safe_url = self.security.validate_outbound_url(raw_url, &self.api_base_url)?;
        let bytes = serde_json::to_vec(body).map_err(|e| format!("JSON encode error: {e}"))?;
        if bytes.len() > self.security.max_request_bytes {
            return Err(format!("RPC request exceeds max_request_bytes ({})", self.security.max_request_bytes));
        }

        let agent = ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_millis(self.security.timeout_ms))
            .timeout_read(Duration::from_millis(self.security.timeout_ms))
            .timeout_write(Duration::from_millis(self.security.timeout_ms))
            .build();

        let mut req = agent
            .post(&safe_url)
            .set("Content-Type", "application/json")
            .set("X-Aloft-Client", "aloft-native-rs/1.0");
        if let Some(tok) = self.security.bearer_token() {
            req = req.set("Authorization", &format!("Bearer {tok}"));
        }

        let resp = req
            .send_bytes(&bytes)
            .map_err(|e| format!("RPC network error ({safe_url}): {e}"))?;

        let limit = self.security.max_response_bytes as u64;
        let mut buf = Vec::new();
        resp.into_reader()
            .take(limit + 1)
            .read_to_end(&mut buf)
            .map_err(|e| format!("RPC read error: {e}"))?;
        if buf.len() > self.security.max_response_bytes {
            return Err(format!("RPC response exceeds max_response_bytes ({})", self.security.max_response_bytes));
        }
        serde_json::from_slice(&buf).map_err(|e| format!("RPC JSON decode error: {e}"))
    }
}
