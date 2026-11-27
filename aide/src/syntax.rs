//! First-class syntax highlighters for Aloft (`.aloft` matching `Aloft.g4`), Java (`.java` for
//! native plugins, modules, and `StyleModule` subclasses), JSON, CSS, and Rust.

use crate::theme::IdeTheme;
use aloft_runtime::style::Rgba;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Language {
    Aloft,
    Java,
    Json,
    Css,
    Rust,
    Plain,
}

impl Language {
    pub fn from_path(path: &str) -> Self {
        let lower = path.to_ascii_lowercase();
        if lower.ends_with(".aloft") {
            Self::Aloft
        } else if lower.ends_with(".java") {
            Self::Java
        } else if lower.ends_with(".json") {
            Self::Json
        } else if lower.ends_with(".css") {
            Self::Css
        } else if lower.ends_with(".rs") {
            Self::Rust
        } else {
            Self::Plain
        }
    }

    pub fn badge(self) -> &'static str {
        match self {
            Self::Aloft => "ALOFT",
            Self::Java => "JAVA",
            Self::Json => "JSON",
            Self::Css => "CSS",
            Self::Rust => "RUST",
            Self::Plain => "TEXT",
        }
    }

    pub fn display_name(self) -> &'static str {
        match self {
            Self::Aloft => "Aloft",
            Self::Java => "Java 25",
            Self::Json => "JSON",
            Self::Css => "CSS",
            Self::Rust => "Rust",
            Self::Plain => "Plain Text",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TokenKind {
    Plain,
    Keyword,
    AloftDirective,
    Type,
    Component,
    Function,
    Property,
    String,
    Number,
    Comment,
    Annotation,
    Selector,
    Operator,
}

impl TokenKind {
    pub fn color(self, theme: &IdeTheme) -> Rgba {
        match self {
            Self::Plain => theme.text_primary,
            Self::Keyword => theme.syn_keyword,
            Self::AloftDirective => theme.syn_aloft_directive,
            Self::Type => theme.syn_type,
            Self::Component => theme.syn_component,
            Self::Function => theme.syn_function,
            Self::Property => theme.syn_property,
            Self::String => theme.syn_string,
            Self::Number => theme.syn_number,
            Self::Comment => theme.syn_comment,
            Self::Annotation => theme.syn_annotation,
            Self::Selector => theme.syn_selector,
            Self::Operator => theme.syn_operator,
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct TokenSpan {
    pub start: usize,
    pub end: usize,
    pub kind: TokenKind,
}

const ALOFT_KEYWORDS: &[&str] = &[
    "source", "module", "theme", "element", "component", "model", "class", "extends",
    "callable", "query", "create", "update", "slot", "through", "is", "layout", "new",
    "if", "elseif", "else", "repeat", "while", "until", "from", "as", "switch", "case",
    "default", "return", "goto", "break", "continue", "isset", "empty", "get", "set",
    "none", "true", "false", "null", "mount", "vars", "dark", "light",
];

const ALOFT_TYPES: &[&str] = &[
    "void", "string", "integer", "int", "decimal", "float", "number", "boolean", "bool",
    "dynamic", "function", "time", "list", "map",
];

const ALOFT_BUILTIN_COMPONENTS: &[&str] = &[
    "Container", "Row", "Column", "Grid", "Section", "Centered", "ExpandTo", "Filled",
    "Spacer", "Separator", "ScrollArea", "AspectRatio", "SplitView", "TitleBar",
    "NavBar", "NavigationView", "TabBar", "Tabs", "BreadcrumbBar", "CommandBar", "Menubar",
    "PipsPager", "Hero", "Card", "StatGroup", "Stat", "Footer", "Header", "Text", "Label",
    "Quote", "Kbd", "Link", "CodeBlock", "CodeLine", "Badge", "Alert", "InfoBar",
    "Button", "IconButton", "ToggleButton", "SegmentedControl", "SplitButton", "DropDownButton",
    "Input", "InputBox", "TextBox", "TextField", "TextArea", "RichTextArea", "RichEditBox",
    "NumberBox", "Stepper", "Checkbox", "Switch", "RadioGroup", "Slider", "Rating",
    "DropDown", "Select", "ComboBox", "AutoSuggestBox", "DatePicker", "ColorPicker", "Form",
    "ThemeToggle", "ThemeSelector", "Image", "Avatar", "Table", "DataGrid", "DataList",
    "TreeView", "Accordion", "Expander", "TextList", "ProgressIndicator", "PageLoader",
    "Gauge", "Skeleton", "AudioPlayer", "Video", "Scratchpad", "Vector", "Icon",
    "Front", "Dialog", "AlertDialog", "Sheet", "Popover", "Menu", "Tooltip", "TeachingTip",
    "HoverCard", "Toast",
];

const JAVA_KEYWORDS: &[&str] = &[
    "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
    "const", "continue", "default", "do", "double", "else", "enum", "extends", "final",
    "finally", "float", "for", "goto", "if", "implements", "import", "instanceof", "int",
    "interface", "long", "native", "new", "non-sealed", "package", "permits", "private",
    "protected", "public", "record", "return", "sealed", "short", "static", "strictfp",
    "super", "switch", "synchronized", "this", "throw", "throws", "transient", "try",
    "var", "void", "volatile", "while", "yield", "true", "false", "null",
];

const JAVA_ALOFT_SDK_TYPES: &[&str] = &[
    "StyleModule", "DefaultModule", "ModuleElement", "IconsModule", "AloftElement",
    "AloftComponent", "AloftTheme", "AloftObjectProperties", "ElementMapper", "HtmlElement",
    "Content", "Color", "Colors", "ColorUtils", "T", "V", "AloftElementActions",
    "AloftElementListeners", "AloftBridge", "AloftPlugin", "String", "Object", "Integer",
    "Boolean", "List", "ArrayList", "Map", "HashMap", "Set", "Collection", "Optional",
];

const RUST_KEYWORDS: &[&str] = &[
    "as", "async", "await", "break", "const", "continue", "crate", "dyn", "else", "enum",
    "extern", "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod",
    "move", "mut", "pub", "ref", "return", "self", "Self", "static", "struct", "super",
    "trait", "true", "type", "unsafe", "use", "where", "while",
];

pub fn tokenize_line(line: &str, lang: Language, in_block_comment: &mut bool) -> Vec<TokenSpan> {
    let bytes = line.as_bytes();
    let n = bytes.len();
    let mut i = 0;
    let mut out = Vec::new();

    if lang == Language::Plain {
        if n > 0 {
            out.push(TokenSpan { start: 0, end: n, kind: TokenKind::Plain });
        }
        return out;
    }

    while i < n {
        if *in_block_comment {
            let start = i;
            while i + 1 < n && !(bytes[i] == b'*' && bytes[i + 1] == b'/') {
                i += 1;
            }
            if i + 1 < n && bytes[i] == b'*' && bytes[i + 1] == b'/' {
                i += 2;
                *in_block_comment = false;
            } else {
                i = n;
            }
            out.push(TokenSpan { start, end: i, kind: TokenKind::Comment });
            continue;
        }

        let b = bytes[i];
        // Whitespace
        if b.is_ascii_whitespace() {
            let start = i;
            while i < n && bytes[i].is_ascii_whitespace() {
                i += 1;
            }
            out.push(TokenSpan { start, end: i, kind: TokenKind::Plain });
            continue;
        }

        // Comments: // and /* */
        if b == b'/' && i + 1 < n && bytes[i + 1] == b'/' && lang != Language::Json {
            out.push(TokenSpan { start: i, end: n, kind: TokenKind::Comment });
            break;
        }
        if b == b'/' && i + 1 < n && bytes[i + 1] == b'*' && lang != Language::Json {
            let start = i;
            i += 2;
            let mut closed = false;
            while i + 1 < n {
                if bytes[i] == b'*' && bytes[i + 1] == b'/' {
                    i += 2;
                    closed = true;
                    break;
                }
                i += 1;
            }
            if !closed {
                i = n;
                *in_block_comment = true;
            }
            out.push(TokenSpan { start, end: i, kind: TokenKind::Comment });
            continue;
        }

        // Strings: "..." or '...'
        if b == b'"' || (b == b'\'' && lang != Language::Json) {
            let quote = b;
            let start = i;
            i += 1;
            while i < n {
                if bytes[i] == b'\\' && i + 1 < n {
                    i += 2;
                    continue;
                }
                if bytes[i] == quote {
                    i += 1;
                    break;
                }
                i += 1;
            }
            let mut kind = TokenKind::String;
            if lang == Language::Json {
                let mut k = i;
                while k < n && bytes[k].is_ascii_whitespace() {
                    k += 1;
                }
                if k < n && bytes[k] == b':' {
                    kind = TokenKind::Property;
                }
            }
            out.push(TokenSpan { start, end: i, kind });
            continue;
        }

        // Aloft ::project / ::routes / ::page / ::callable directives
        if lang == Language::Aloft && b == b':' && i + 1 < n && bytes[i + 1] == b':' {
            let start = i;
            i += 2;
            let word_start = i;
            while i < n && (bytes[i].is_ascii_alphanumeric() || bytes[i] == b'_') {
                i += 1;
            }
            let word = &line[word_start..i];
            let kind = if matches!(word, "project" | "routes" | "page" | "callable") {
                TokenKind::AloftDirective
            } else if i > word_start {
                TokenKind::Function
            } else {
                TokenKind::Operator
            };
            out.push(TokenSpan { start, end: i, kind });
            continue;
        }

        // Aloft #elementId selector
        if lang == Language::Aloft && b == b'#' {
            let start = i;
            i += 1;
            while i < n && (bytes[i].is_ascii_alphanumeric() || bytes[i] == b'_' || bytes[i] == b'-') {
                i += 1;
            }
            out.push(TokenSpan { start, end: i, kind: TokenKind::Selector });
            continue;
        }

        // Java / Rust annotations (@Override, #[...])
        if (lang == Language::Java || lang == Language::Css) && b == b'@' {
            let start = i;
            i += 1;
            while i < n && (bytes[i].is_ascii_alphanumeric() || bytes[i] == b'_' || bytes[i] == b'-') {
                i += 1;
            }
            out.push(TokenSpan { start, end: i, kind: TokenKind::Annotation });
            continue;
        }

        // Numbers
        if b.is_ascii_digit() {
            let start = i;
            while i < n && (bytes[i].is_ascii_alphanumeric() || bytes[i] == b'.' || bytes[i] == b'_') {
                i += 1;
            }
            out.push(TokenSpan { start, end: i, kind: TokenKind::Number });
            continue;
        }

        // Identifiers & Keywords
        if b.is_ascii_alphabetic() || b == b'_' {
            let start = i;
            while i < n && (bytes[i].is_ascii_alphanumeric() || bytes[i] == b'_' || (lang == Language::Css && bytes[i] == b'-')) {
                i += 1;
            }
            let ident = &line[start..i];
            let mut k = i;
            while k < n && bytes[k].is_ascii_whitespace() {
                k += 1;
            }
            let next_ch = if k < n { Some(bytes[k]) } else { None };
            let next_is_double_colon = k + 1 < n && bytes[k] == b':' && bytes[k + 1] == b':';

            let kind = match lang {
                Language::Aloft => {
                    if ALOFT_BUILTIN_COMPONENTS.contains(&ident) {
                        TokenKind::Component
                    } else if ALOFT_TYPES.contains(&ident) {
                        TokenKind::Type
                    } else if ALOFT_KEYWORDS.contains(&ident) {
                        TokenKind::Keyword
                    } else if next_ch == Some(b':') && !next_is_double_colon {
                        TokenKind::Property
                    } else if next_ch == Some(b'(') {
                        if ident.chars().next().map(|c| c.is_ascii_uppercase()).unwrap_or(false) {
                            TokenKind::Component
                        } else {
                            TokenKind::Function
                        }
                    } else if ident.chars().next().map(|c| c.is_ascii_uppercase()).unwrap_or(false) {
                        TokenKind::Type
                    } else {
                        TokenKind::Plain
                    }
                }
                Language::Java => {
                    if JAVA_KEYWORDS.contains(&ident) {
                        TokenKind::Keyword
                    } else if JAVA_ALOFT_SDK_TYPES.contains(&ident) {
                        TokenKind::Component
                    } else if next_ch == Some(b'(') {
                        TokenKind::Function
                    } else if ident.chars().next().map(|c| c.is_ascii_uppercase()).unwrap_or(false) {
                        TokenKind::Type
                    } else {
                        TokenKind::Plain
                    }
                }
                Language::Rust => {
                    if RUST_KEYWORDS.contains(&ident) {
                        TokenKind::Keyword
                    } else if next_ch == Some(b'(') {
                        TokenKind::Function
                    } else if ident.chars().next().map(|c| c.is_ascii_uppercase()).unwrap_or(false) {
                        TokenKind::Type
                    } else {
                        TokenKind::Plain
                    }
                }
                Language::Json => {
                    if matches!(ident, "true" | "false" | "null") {
                        TokenKind::Keyword
                    } else {
                        TokenKind::Plain
                    }
                }
                Language::Css => {
                    if next_ch == Some(b':') {
                        TokenKind::Property
                    } else {
                        TokenKind::Plain
                    }
                }
                Language::Plain => TokenKind::Plain,
            };
            out.push(TokenSpan { start, end: i, kind });
            continue;
        }

        // Operators & Punctuation
        let start = i;
        i += 1;
        out.push(TokenSpan { start, end: i, kind: TokenKind::Operator });
    }

    out
}
