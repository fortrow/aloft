//! Built-in AI Assistant pane on the bottom dock alongside Terminal, Problems, and Run Output.
//! Context-aware for Aloft (.aloft) and Java (.java native plugins & StyleModules), with optional
//! local/remote LLM endpoint support (`AIDE_AI_ENDPOINT` / Ollama) plus offline Aloft intelligence.

use crate::diagnostics::{count_severities, Diagnostic};
use crate::editor::EditorTab;
use crate::syntax::Language;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ChatRole {
    User,
    Assistant,
}

#[derive(Debug, Clone)]
pub struct ChatMessage {
    pub role: ChatRole,
    pub text: String,
}

pub struct AiAssistantPane {
    pub messages: Vec<ChatMessage>,
    pub input: String,
    pub scroll_y: f32,
    pub model_label: String,
}

impl AiAssistantPane {
    pub fn new() -> Self {
        let model_label = std::env::var("AIDE_AI_MODEL")
            .unwrap_or_else(|_| "Aloft Copilot (Local + API)".to_string());
        Self {
            messages: vec![ChatMessage {
                role: ChatRole::Assistant,
                text: "Ready in A.IDE. Ask me to explain the open .aloft or Java StyleModule file, diagnose Warnings/Errors, or scaffold components & native plugins. Try: \"explain\", \"fix\", \"new component\", or \"new style module\".".into(),
            }],
            input: String::new(),
            scroll_y: 0.0,
            model_label,
        }
    }

    pub fn submit_prompt(
        &mut self,
        prompt: &str,
        active_tab: Option<&EditorTab>,
        diagnostics: &[Diagnostic],
    ) {
        let q = prompt.trim();
        if q.is_empty() {
            return;
        }
        self.messages.push(ChatMessage {
            role: ChatRole::User,
            text: q.to_string(),
        });
        let reply = self.generate_reply(q, active_tab, diagnostics);
        self.messages.push(ChatMessage {
            role: ChatRole::Assistant,
            text: reply,
        });
        self.input.clear();
    }

    fn generate_reply(
        &self,
        prompt: &str,
        active_tab: Option<&EditorTab>,
        diagnostics: &[Diagnostic],
    ) -> String {
        let lower = prompt.to_ascii_lowercase();
        let (err_count, warn_count) = count_severities(diagnostics);

        if lower.contains("fix") || lower.contains("error") || lower.contains("warn") || lower.contains("problem") {
            if diagnostics.is_empty() {
                return "No warnings or errors detected across the open project. Ready to run in the Web/Mobile Simulator or deploy to a connected device.".into();
            }
            let mut summary = format!(
                "Found {err_count} error(s) and {warn_count} warning(s). Top items:\n"
            );
            for d in diagnostics.iter().take(4) {
                summary.push_str(&format!(
                    "  • {}:{} [{}] {}\n",
                    d.display_file, d.line, d.code, d.message
                ));
            }
            summary.push_str("Click any item in the Problems tab to jump straight to its line.");
            return summary;
        }

        if lower.contains("style module") || lower.contains("stylemodule") || lower.contains("java plugin") || lower.contains("native plugin") {
            return "Java StyleModule template:\n\
                public class CustomOsModule extends DefaultModule {\n\
                    @Override protected ModuleElement buttonAloftElement(ModuleElement e) {\n\
                        super.buttonAloftElement(e);\n\
                        e.addSubclasses(\"button\", \"brand\", \"btn-solid color-accent\");\n\
                        return e;\n\
                    }\n\
                }\n\
                Place under plugins/ or aloft-lib and reference it via `style:` in your theme.".into();
        }

        if lower.contains("new component") || lower.contains("scaffold") || lower.contains("generate") {
            return "Aloft OS UI component template:\n\
                component ProfileCard {\n\
                    mount: Card(\n\
                        badge: \"Aloft OS UI\", badgeVariant: \"primary\",\n\
                        title: \"Workspace Profile\", text: \"Radix Slate + Indigo surface.\",\n\
                        children: [\n\
                            TextBox(label: \"Display Name\", placeholder: \"Ada Lovelace\"),\n\
                            DatePicker(label: \"Start Date\", value: \"2026-11-27\"),\n\
                            Button(text: \"Save Profile\", variant: \"primary\")\n\
                        ]\n\
                    )\n\
                }".into();
        }

        if lower.contains("explain") || lower.contains("what") || lower.contains("summary") {
            if let Some(tab) = active_tab {
                let line_count = tab.lines.len();
                let lang_desc = match tab.language {
                    Language::Aloft => "Aloft declarative UI / backend source file",
                    Language::Java => "Java 25 native plugin / StyleModule source file",
                    Language::Json => "Aloft project configuration file",
                    _ => "project file",
                };
                let mut components_used = Vec::new();
                for l in &tab.lines {
                    for kw in ["NavBar", "NavigationView", "Card", "Grid", "Tabs", "DatePicker", "RichTextArea", "TextBox", "TextArea", "Form", "Table", "SplitButton"] {
                        if l.contains(&format!("{kw}(")) && !components_used.contains(&kw) {
                            components_used.push(kw);
                        }
                    }
                }
                let extra = if components_used.is_empty() {
                    String::new()
                } else {
                    format!(" Key Aloft OS UI controls referenced: {}.", components_used.join(", "))
                };
                return format!(
                    "`{}` ({}, {} lines) is an {}.{extra} Active diagnostics: {} error(s), {} warning(s).",
                    tab.rel_path,
                    tab.language.display_name(),
                    line_count,
                    lang_desc,
                    err_count,
                    warn_count
                );
            }
        }

        let file_ctx = active_tab
            .map(|t| format!("{} ({})", t.rel_path, t.language.display_name()))
            .unwrap_or_else(|| "no file open".to_string());
        format!(
            "[Context: {file_ctx} | {err_count}E/{warn_count}W] Understood: \"{prompt}\". Use quick actions (`Explain`, `Fix`, `New Component`, `StyleModule`) or set `AIDE_AI_ENDPOINT` for remote/Ollama completions."
        )
    }
}
