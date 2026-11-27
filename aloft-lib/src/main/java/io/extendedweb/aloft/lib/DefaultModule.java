package io.extendedweb.aloft.lib;

import io.extendedweb.aloft.lib.colors.Color;
import io.extendedweb.aloft.lib.colors.ColorUtils;
import io.extendedweb.aloft.lib.colors.Colors;

import java.util.Locale;

/**
 * Default Aloft {@link StyleModule} powered by **Aloft OS UI v1.0.0** — a zero-dependency custom
 * "Operating System" CSS framework combining Radix UI 12-step OKLCH color scales & variants,
 * Windows 11 desktop usability, and macOS/iOS visual aesthetics using flat Tailwind-style selectors.
 */
public class DefaultModule extends StyleModule {

    public static final String ALOFT_UI_VERSION = "1.0.0";
    public static final String DEFAULT_UI_CSS = "/default-ui/aloft-ui.css";
    public static final String DEFAULT_UI_THEMES_CSS = "/default-ui/aloft-themes.css";
    public static final String DEFAULT_UI_JS = "/default-ui/aloft-ui.js";
    public static final String DEFAULT_FONT_CSS = "/fonts/default.css";

    public DefaultModule() { super(); }

    @Override public String getCssResourcePath() { return DEFAULT_UI_CSS; }
    @Override public String getThemesCssResourcePath() { return DEFAULT_UI_THEMES_CSS; }
    @Override public String getJsResourcePath() { return DEFAULT_UI_JS; }
    @Override public String getFontCssResourcePath() { return DEFAULT_FONT_CSS; }

    @Override
    protected void registerFonts() {
        vars.put("al-font-sans", "'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI Variable', system-ui, sans-serif");
    }

    @Override
    protected void registerVariables() {
        vars.put("al-radius-1", "4px");
        vars.put("al-radius-2", "7px");
        vars.put("al-radius-3", "10px");
        vars.put("al-radius-4", "14px");
        vars.put("al-radius-5", "18px");
    }

    @Override
    public void registerColors(Colors colors) {
        if (colors == null) return;
        vars.put("primary", colors.get("primary").getHex());
        vars.put("secondary", colors.get("secondary").getHex());
        vars.put("accent", colors.get("azure").getHex());
        vars.put("success", colors.get("green").getHex());
        vars.put("info", colors.get("cyan").getHex());
        vars.put("warning", colors.get("yellow").getHex());
        vars.put("error", colors.get("red").getHex());

        // Radix 12-step OKLCH step-9 overrides (--al-*-9 & --color-primary)
        String pOklch = toOklchFunction(colors.get("primary"));
        String sOklch = toOklchFunction(colors.get("secondary"));
        vars.put("color-primary", pOklch);
        vars.put("color-secondary", sOklch);
        vars.put("al-accent-9", pOklch);
        vars.put("al-secondary-9", sOklch);
        vars.put("al-success-9", toOklchFunction(colors.get("green")));
        vars.put("al-info-9", toOklchFunction(colors.get("cyan")));
        vars.put("al-warning-9", toOklchFunction(colors.get("yellow")));
        vars.put("al-error-9", toOklchFunction(colors.get("red")));
    }

    @Override protected ModuleElement alertAloftElement(ModuleElement e) {
        e.addClasses("root", "dialog-backdrop");
        e.addClasses("dialog", "dialog");
        e.addClasses("content", "flex", "flex-col", "gap-3");
        e.addClasses("header", "flex", "items-center", "justify-between");
        e.addClasses("title", "font-bold", "text-lg");
        e.addClasses("body", "text-sm", "text-gray-11");
        e.addClasses("actions", "flex", "justify-end", "gap-2");
        e.addClasses("backdrop", "dialog-backdrop");
        e.addClasses("banner", "infobar");
        e.addAttributes("banner", "role", "alert");
        e.addSubclasses("banner", "info", "color-info", "success", "color-success", "warning", "color-warning",
                "error", "color-error", "primary", "color-accent", "solid", "infobar-solid", "soft", "infobar");
        return e;
    }

    @Override protected ModuleElement audioPlayerAloftElement(ModuleElement e) {
        e.addClasses("root", "card", "card-soft", "p-4");
        e.addClasses("controls", "flex", "items-center", "gap-3");
        e.addClasses("audio", "w-full");
        e.addAttributes("audio", "controls", "controls");
        e.addClasses("play-btn", "btn", "btn-solid", "color-accent", "btn-circle", "btn-sm");
        e.addClasses("progress", "slider", "flex-1");
        e.addClasses("time", "text-xs", "font-mono", "text-gray-11");
        return e;
    }

    @Override protected ModuleElement badgeAloftElement(ModuleElement e) {
        e.addClasses("root", "badge");
        e.addSubclasses("root",
                "primary", "color-accent", "accent", "color-accent", "secondary", "color-secondary",
                "info", "color-info", "success", "color-success", "warning", "color-warning", "error", "color-error",
                "solid", "badge-solid", "soft", "badge-soft", "outline", "badge-outline", "dot", "badge-dot",
                "xs", "text-xs", "sm", "text-xs", "md", "text-xs", "lg", "text-sm");
        return e;
    }

    @Override protected ModuleElement buttonAloftElement(ModuleElement e) {
        e.addClasses("button", "btn");
        e.addSubclasses("button",
                "primary", "btn-solid color-accent", "secondary", "btn-solid color-secondary", "accent", "btn-solid color-accent",
                "info", "btn-solid color-info", "success", "btn-solid color-success", "warning", "btn-solid color-warning", "error", "btn-solid color-error",
                "solid", "btn-solid", "soft", "btn-soft", "surface", "btn-surface", "outline", "btn-outline", "ghost", "btn-ghost",
                "xs", "btn-xs", "sm", "btn-sm", "md", "btn-md", "lg", "btn-lg",
                "1", "size-1", "2", "size-2", "3", "size-3", "4", "size-4",
                "full-width", "btn-block", "block", "btn-block", "circle", "btn-circle", "square", "btn-square", "disabled", "btn-disabled");
        return e;
    }

    @Override protected ModuleElement cardAloftElement(ModuleElement e) {
        e.addClasses("root", "card");
        e.addSubclasses("root", "soft", "card-soft", "interactive", "card-interactive", "acrylic", "material-acrylic", "mica", "material-mica", "border", "border");
        e.addClasses("body", "card-body");
        e.addClasses("title", "card-title");
        e.addClasses("text", "card-text");
        e.addClasses("actions", "card-actions");
        return e;
    }

    @Override protected ModuleElement centeredAloftElement(ModuleElement e) { e.addClasses("root", "flex", "items-center", "justify-center", "w-full"); return e; }

    @Override protected ModuleElement codeBlockAloftElement(ModuleElement e) {
        e.addClasses("root", "codeblock");
        e.addClasses("bar", "codeblock-bar");
        e.addClasses("body", "codeblock-body");
        e.addClasses("line", "code-line");
        e.addClasses("code", "font-mono", "text-sm");
        return e;
    }

    @Override protected ModuleElement codeLineAloftElement(ModuleElement e) {
        e.addClasses("root", "code-line");
        e.addClasses("pre", "code-line");
        e.addClasses("code", "font-mono", "text-sm");
        e.addClasses("prefix", "code-prefix");
        return e;
    }

    @Override protected ModuleElement columnAloftElement(ModuleElement e) {
        e.addClasses("col", "flex", "flex-col");
        e.addSubclasses("col",
                "gap-xs", "gap-1", "gap-sm", "gap-2", "gap-md", "gap-4", "gap-lg", "gap-6", "gap-xl", "gap-8",
                "xs", "gap-1", "sm", "gap-2", "md", "gap-4", "lg", "gap-6", "xl", "gap-8",
                "start", "items-start", "center", "items-center", "end", "items-end", "hero-lead", "gap-5");
        return e;
    }

    @Override protected ModuleElement containerAloftElement(ModuleElement e) {
        e.addClasses("root", "w-full");
        e.addSubclasses("root", "page", "min-h-screen bg-gray-1 flex flex-col", "mica", "material-mica", "acrylic", "material-acrylic",
                "sm", "max-w-md mx-auto px-4", "md", "max-w-2xl mx-auto px-4", "lg", "max-w-4xl mx-auto px-6", "xl", "max-w-6xl mx-auto px-6", "2xl", "max-w-7xl mx-auto px-6");
        return e;
    }

    @Override protected ModuleElement dropDownAloftElement(ModuleElement e) {
        e.addClasses("root", "field");
        e.addClasses("wrapper", "field");
        e.addClasses("label", "label");
        e.addClasses("select", "select");
        e.addSubclasses("select", "primary", "color-accent", "error", "input-error", "success", "input-success", "soft", "input-soft");
        e.addClasses("help-text", "field-help");
        e.addClasses("dropdown", "popover");
        e.addClasses("trigger", "btn", "btn-surface");
        e.addClasses("menu", "menu-panel", "hidden");
        return e;
    }

    @Override protected ModuleElement expandToAloftElement(ModuleElement e) { e.addClasses("root", "flex-1", "w-full"); return e; }
    @Override protected ModuleElement filledAloftElement(ModuleElement e) { e.addClasses("root", "w-full", "h-full"); return e; }

    @Override protected ModuleElement footerAloftElement(ModuleElement e) {
        e.addClasses("root", "footer");
        e.addSubclasses("root", "centered", "items-center text-center");
        e.addClasses("content", "flex", "flex-col", "gap-1");
        e.addClasses("text", "font-semibold", "text-sm", "text-gray-12");
        e.addClasses("subtext", "text-xs", "text-gray-11");
        return e;
    }

    @Override protected ModuleElement frontAloftElement(ModuleElement e) {
        e.addClasses("root", "dialog-backdrop");
        e.addClasses("overlay", "dialog");
        return e;
    }

    @Override protected ModuleElement gridAloftElement(ModuleElement e) {
        e.addClasses("root", "grid", "w-full");
        e.addSubclasses("root",
                "cols-1", "grid-cols-1", "cols-2", "grid-cols-2", "cols-3", "grid-cols-3", "cols-4", "grid-cols-4",
                "1", "grid-cols-1", "2", "grid-cols-2", "3", "grid-cols-3", "4", "grid-cols-4",
                "gap-xs", "gap-2", "gap-sm", "gap-3", "gap-md", "gap-5", "gap-lg", "gap-6", "gap-xl", "gap-8",
                "xs", "gap-2", "sm", "gap-3", "md", "gap-5", "lg", "gap-6", "xl", "gap-8");
        return e;
    }

    @Override protected ModuleElement headerAloftElement(ModuleElement e) {
        e.addClasses("root", "font-extrabold", "text-gray-12");
        e.addSubclasses("root", "h1", "text-4xl", "h2", "text-3xl", "h3", "text-xl", "h4", "text-lg", "center", "text-center");
        return e;
    }

    @Override protected ModuleElement heroAloftElement(ModuleElement e) {
        e.addClasses("root", "hero");
        e.addClasses("content", "hero-grid");
        e.addClasses("lead", "flex", "flex-col", "gap-4");
        e.addClasses("aside", "w-full");
        return e;
    }

    @Override protected ModuleElement iconAloftElement(ModuleElement e) { e.addClasses("root", "inline-flex", "items-center"); return e; }

    @Override protected ModuleElement iconButtonAloftElement(ModuleElement e) {
        e.addClasses("button", "btn", "btn-icon");
        e.addSubclasses("button", "primary", "btn-solid color-accent", "soft", "btn-soft color-accent", "ghost", "btn-ghost",
                "circle", "btn-circle", "square", "btn-square", "sm", "btn-sm", "lg", "btn-lg");
        return e;
    }

    @Override protected ModuleElement imageAloftElement(ModuleElement e) {
        e.addClasses("root", "rounded-lg", "w-full");
        e.addSubclasses("root", "rounded", "rounded-xl", "circle", "rounded-full", "shadow", "shadow-2");
        e.addClasses("avatar", "avatar");
        e.addClasses("img", "w-full", "rounded-lg");
        return e;
    }

    @Override protected ModuleElement inputAloftElement(ModuleElement e) {
        e.addClasses("root", "field");
        e.addClasses("wrapper", "field");
        e.addClasses("label", "label");
        e.addClasses("text-input", "input");
        e.addSubclasses("text-input", "soft", "input-soft", "error", "input-error", "success", "input-success");
        e.addClasses("password-input", "input");
        e.addSubclasses("password-input", "soft", "input-soft", "error", "input-error", "success", "input-success");
        e.addClasses("input", "input");
        e.addSubclasses("input", "soft", "input-soft", "error", "input-error", "success", "input-success");
        e.addClasses("help-text", "field-help");
        e.addClasses("help", "field-help");
        return e;
    }

    @Override protected ModuleElement linkAloftElement(ModuleElement e) {
        e.addClasses("root", "nav-link");
        e.addSubclasses("root", "nav", "nav-link", "primary", "text-accent-11 font-semibold");
        return e;
    }

    @Override protected ModuleElement navBarAloftElement(ModuleElement e) {
        e.addClasses("root", "navbar", "material-acrylic");
        e.addClasses("start", "navbar-start");
        e.addClasses("center", "navbar-center");
        e.addClasses("end", "navbar-end");
        e.addClasses("brand", "navbar-brand");
        return e;
    }

    @Override protected ModuleElement pageLoaderAloftElement(ModuleElement e) {
        e.addClasses("root", "flex", "items-center", "justify-center", "gap-3", "p-6");
        e.addClasses("spinner", "spinner");
        e.addClasses("text", "text-sm", "text-gray-11");
        return e;
    }

    @Override protected ModuleElement progressIndicatorAloftElement(ModuleElement e) {
        e.addClasses("root", "progress");
        e.addClasses("bar", "progress-bar");
        e.addSubclasses("root", "primary", "color-accent", "success", "color-success", "warning", "color-warning", "error", "color-error");
        return e;
    }

    @Override protected ModuleElement rowAloftElement(ModuleElement e) {
        e.addClasses("row", "flex", "flex-row", "items-center");
        e.addSubclasses("row",
                "gap-xs", "gap-1", "gap-sm", "gap-2", "gap-md", "gap-4", "gap-lg", "gap-6", "gap-xl", "gap-8",
                "xs", "gap-1", "sm", "gap-2", "md", "gap-4", "lg", "gap-6", "xl", "gap-8",
                "wrap", "flex-wrap", "start", "justify-start", "center", "justify-center", "between", "justify-between", "end", "justify-end", "hero-actions", "gap-3 mt-2");
        return e;
    }

    @Override protected ModuleElement scratchpadAloftElement(ModuleElement e) { e.addClasses("root", "card", "p-3"); e.addClasses("canvas", "w-full", "rounded-lg", "border"); return e; }

    @Override protected ModuleElement sectionAloftElement(ModuleElement e) {
        e.addClasses("root", "w-full", "max-w-6xl", "mx-auto", "px-6", "py-8", "flex", "flex-col", "gap-5");
        e.addClasses("header", "flex", "flex-col", "gap-1");
        e.addClasses("title", "text-3xl", "font-extrabold", "text-gray-12");
        e.addClasses("subtitle", "text-base", "text-gray-11");
        return e;
    }

    @Override protected ModuleElement statAloftElement(ModuleElement e) {
        e.addClasses("root", "stat");
        e.addClasses("label", "stat-label");
        e.addClasses("value", "stat-value");
        e.addSubclasses("value", "secondary", "text-secondary-11");
        e.addClasses("description", "stat-desc");
        return e;
    }

    @Override protected ModuleElement statGroupAloftElement(ModuleElement e) { e.addClasses("root", "statgroup"); return e; }

    @Override protected ModuleElement tableAloftElement(ModuleElement e) {
        e.addClasses("wrapper", "table-wrap");
        e.addClasses("table", "table");
        e.addClasses("head", "table-head");
        e.addClasses("th", "table-th");
        e.addClasses("td", "table-td");
        e.addClasses("cell", "table-td");
        e.addClasses("row", "table-row-zebra");
        e.addClasses("tr", "table-row-zebra");
        return e;
    }

    @Override protected ModuleElement textAloftElement(ModuleElement e) {
        e.addClasses("root", "text-base", "text-gray-12", "select-text");
        e.addSubclasses("root", "lead", "text-lg text-gray-11", "muted", "text-sm text-gray-11", "caption", "text-xs text-gray-11", "mono", "font-mono text-sm", "bold", "font-bold", "center", "text-center");
        e.addClasses("span", "text-gray-12", "select-text");
        e.addSubclasses("span", "lead", "text-lg text-gray-11", "muted", "text-sm text-gray-11", "caption", "text-xs text-gray-11", "mono", "font-mono text-sm", "bold", "font-bold", "center", "text-center");
        return e;
    }

    @Override protected ModuleElement textListAloftElement(ModuleElement e) {
        e.addClasses("root", "card", "p-3", "flex", "flex-col", "gap-1");
        e.addClasses("menu", "menu-panel");
        e.addClasses("title", "label");
        e.addClasses("item", "nav-link");
        return e;
    }

    @Override protected ModuleElement themeToggleAloftElement(ModuleElement e) {
        e.addClasses("wrapper", "switch-wrap", "select-none");
        e.addClasses("toggle", "switch");
        e.addClasses("label-light", "text-xs", "font-semibold", "text-gray-11");
        e.addClasses("label-dark", "text-xs", "font-semibold", "text-gray-11");
        e.addClasses("select", "select");
        e.addClasses("button", "btn", "btn-soft", "btn-sm");
        return e;
    }

    @Override protected ModuleElement vectorAloftElement(ModuleElement e) { e.addClasses("root", "inline-flex", "items-center"); return e; }
    @Override protected ModuleElement videoAloftElement(ModuleElement e) { e.addClasses("root", "w-full", "rounded-xl", "border", "shadow-2"); return e; }

    // === Phase 2 Aloft OS UI Elements (Radix + Win11 + macOS/iOS flat single-class selectors) ===
    @Override protected ModuleElement spacerAloftElement(ModuleElement e) { e.addClasses("root", "spacer"); return e; }
    @Override protected ModuleElement separatorAloftElement(ModuleElement e) {
        e.addClasses("root", "separator"); e.addSubclasses("root", "vertical", "separator-vertical");
        e.addClasses("labeled", "flex", "items-center", "gap-3", "w-full"); e.addClasses("label", "text-xs", "text-gray-11", "font-semibold");
        return e;
    }
    @Override protected ModuleElement scrollAreaAloftElement(ModuleElement e) { e.addClasses("root", "scrollarea", "w-full"); return e; }
    @Override protected ModuleElement aspectRatioAloftElement(ModuleElement e) { e.addClasses("root", "w-full", "rounded-xl"); return e; }
    @Override protected ModuleElement splitViewAloftElement(ModuleElement e) {
        e.addClasses("root", "splitview"); e.addClasses("pane", "navview-rail"); e.addClasses("content", "p-6", "bg-gray-1"); return e;
    }
    @Override protected ModuleElement titleBarAloftElement(ModuleElement e) {
        e.addClasses("root", "titlebar"); e.addClasses("start", "flex", "items-center", "gap-2");
        e.addClasses("title", "font-bold", "text-sm"); e.addClasses("subtitle", "text-xs", "text-gray-11");
        e.addClasses("end", "flex", "items-center", "gap-2"); return e;
    }
    @Override protected ModuleElement labelAloftElement(ModuleElement e) { e.addClasses("root", "label"); return e; }
    @Override protected ModuleElement quoteAloftElement(ModuleElement e) { e.addClasses("root", "quote"); return e; }
    @Override protected ModuleElement kbdAloftElement(ModuleElement e) { e.addClasses("root", "kbd"); return e; }
    @Override protected ModuleElement toggleButtonAloftElement(ModuleElement e) {
        e.addClasses("root", "btn", "btn-surface"); e.addSubclasses("root", "pressed", "btn-toggle-on", "sm", "btn-sm", "lg", "btn-lg"); return e;
    }
    @Override protected ModuleElement segmentedControlAloftElement(ModuleElement e) {
        e.addClasses("root", "segmented"); e.addClasses("item", "segmented-item"); e.addClasses("item-active", "segmented-item", "segmented-item-active"); return e;
    }
    @Override protected ModuleElement textAreaAloftElement(ModuleElement e) {
        e.addClasses("wrapper", "field"); e.addClasses("label", "label"); e.addClasses("root", "textarea");
        e.addSubclasses("root", "soft", "input-soft", "error", "input-error"); return e;
    }
    @Override protected ModuleElement numberBoxAloftElement(ModuleElement e) {
        e.addClasses("wrapper", "field"); e.addClasses("label", "label"); e.addClasses("root", "numberbox");
        e.addClasses("input", "numberbox-input"); e.addClasses("btn", "numberbox-btn"); return e;
    }
    @Override protected ModuleElement checkboxAloftElement(ModuleElement e) { e.addClasses("wrapper", "check-wrap"); e.addClasses("input", "checkbox"); return e; }
    @Override protected ModuleElement switchAloftElement(ModuleElement e) { e.addClasses("wrapper", "switch-wrap"); e.addClasses("input", "switch"); return e; }
    @Override protected ModuleElement radioGroupAloftElement(ModuleElement e) {
        e.addClasses("root", "flex", "flex-col", "gap-2"); e.addClasses("item", "check-wrap"); e.addClasses("input", "radio"); return e;
    }
    @Override protected ModuleElement sliderAloftElement(ModuleElement e) { e.addClasses("wrapper", "field"); e.addClasses("label", "label"); e.addClasses("root", "slider"); return e; }
    @Override protected ModuleElement ratingAloftElement(ModuleElement e) {
        e.addClasses("root", "rating"); e.addClasses("star", "rating-star"); e.addClasses("star-on", "rating-star", "rating-star-on"); return e;
    }
    @Override protected ModuleElement navigationViewAloftElement(ModuleElement e) {
        e.addClasses("root", "navview"); e.addClasses("rail", "navview-rail"); e.addClasses("brand", "font-extrabold", "text-base", "p-2");
        e.addClasses("item", "navview-item"); e.addClasses("item-active", "navview-item", "navview-item-active"); e.addClasses("content", "navview-content"); return e;
    }
    @Override protected ModuleElement tabBarAloftElement(ModuleElement e) {
        e.addClasses("root", "tabbar"); e.addClasses("item", "tabbar-item"); e.addClasses("item-active", "tabbar-item", "tabbar-item-active"); return e;
    }
    @Override protected ModuleElement tabsAloftElement(ModuleElement e) {
        e.addClasses("root", "tabs"); e.addClasses("list", "tabs-list"); e.addClasses("tab", "tab");
        e.addClasses("tab-active", "tab", "tab-active"); e.addClasses("panel", "tab-panel");
        e.addClasses("panel-hidden", "tab-panel", "hidden"); return e;
    }
    @Override protected ModuleElement breadcrumbBarAloftElement(ModuleElement e) {
        e.addClasses("root", "breadcrumb"); e.addClasses("sep", "breadcrumb-sep"); e.addClasses("item", "nav-link"); e.addClasses("current", "breadcrumb-current"); return e;
    }
    @Override protected ModuleElement commandBarAloftElement(ModuleElement e) { e.addClasses("root", "commandbar"); return e; }
    @Override protected ModuleElement menubarAloftElement(ModuleElement e) { e.addClasses("root", "menubar"); e.addClasses("item", "nav-link", "text-sm"); return e; }
    @Override protected ModuleElement pipsPagerAloftElement(ModuleElement e) { e.addClasses("root", "pips"); e.addClasses("pip", "pip"); e.addClasses("pip-active", "pip", "pip-active"); return e; }
    @Override protected ModuleElement dataListAloftElement(ModuleElement e) { e.addClasses("root", "datalist"); e.addClasses("key", "datalist-key"); e.addClasses("value", "datalist-val"); return e; }
    @Override protected ModuleElement treeViewAloftElement(ModuleElement e) { e.addClasses("root", "treeview"); e.addClasses("label", "tree-label"); return e; }
    @Override protected ModuleElement accordionAloftElement(ModuleElement e) {
        e.addClasses("root", "expander"); e.addClasses("summary", "expander-summary"); e.addClasses("body", "expander-body"); return e;
    }
    @Override protected ModuleElement avatarAloftElement(ModuleElement e) { e.addClasses("root", "avatar"); e.addClasses("img", "avatar-img"); return e; }
    @Override protected ModuleElement dialogAloftElement(ModuleElement e) {
        e.addClasses("backdrop", "dialog-backdrop"); e.addSubclasses("backdrop", "closed", "hidden");
        e.addClasses("root", "dialog"); e.addClasses("title", "card-title"); e.addClasses("text", "card-text"); return e;
    }
    @Override protected ModuleElement sheetAloftElement(ModuleElement e) {
        e.addClasses("root", "sheet"); e.addSubclasses("root", "closed", "hidden", "bottom", "sheet-bottom");
        e.addClasses("handle", "sheet-handle"); e.addClasses("title", "card-title"); return e;
    }
    @Override protected ModuleElement popoverAloftElement(ModuleElement e) {
        e.addClasses("root", "popover"); e.addClasses("trigger", "btn", "btn-surface"); e.addClasses("panel", "popover-panel", "hidden"); return e;
    }
    @Override protected ModuleElement menuAloftElement(ModuleElement e) {
        e.addClasses("root", "popover"); e.addClasses("trigger", "btn", "btn-surface"); e.addClasses("panel", "menu-panel", "hidden"); e.addClasses("item", "menu-item"); return e;
    }
    @Override protected ModuleElement tooltipAloftElement(ModuleElement e) { e.addClasses("root", "tooltip-wrap"); e.addClasses("bubble", "tooltip-bubble"); return e; }
    @Override protected ModuleElement gaugeAloftElement(ModuleElement e) {
        e.addClasses("root", "gauge", "card", "p-4"); e.addClasses("value", "text-2xl", "font-extrabold", "text-accent-11"); e.addClasses("label", "text-xs", "text-gray-11"); return e;
    }
    @Override protected ModuleElement skeletonAloftElement(ModuleElement e) {
        e.addClasses("root", "skeleton"); e.addSubclasses("root", "circle", "rounded-full", "rounded", "rounded-xl"); return e;
    }

    // === Phase 3 Composite OS Components ===
    @Override protected ModuleElement splitButtonAloftElement(ModuleElement e) {
        e.addClasses("root", "popover"); e.addClasses("group", "splitbtn");
        e.addClasses("primary", "btn", "btn-solid", "color-accent", "splitbtn-main");
        e.addSubclasses("primary", "secondary", "color-secondary", "soft", "btn-soft", "sm", "btn-sm", "lg", "btn-lg");
        e.addClasses("chevron", "btn", "btn-solid", "color-accent", "splitbtn-chevron");
        e.addClasses("panel", "menu-panel", "hidden"); e.addClasses("item", "menu-item"); return e;
    }
    @Override protected ModuleElement dropDownButtonAloftElement(ModuleElement e) {
        e.addClasses("root", "popover"); e.addClasses("trigger", "btn", "btn-surface");
        e.addSubclasses("trigger", "primary", "btn-solid color-accent", "soft", "btn-soft color-accent", "sm", "btn-sm");
        e.addClasses("panel", "menu-panel", "hidden"); e.addClasses("item", "menu-item"); return e;
    }
    @Override protected ModuleElement autoSuggestBoxAloftElement(ModuleElement e) {
        e.addClasses("root", "field", "popover"); e.addClasses("label", "label");
        e.addClasses("box", "autosuggest-box"); e.addClasses("input", "autosuggest-input");
        e.addClasses("kbd", "kbd"); e.addClasses("panel", "menu-panel", "hidden"); e.addClasses("item", "menu-item"); return e;
    }
    @Override protected ModuleElement datePickerAloftElement(ModuleElement e) {
        e.addClasses("wrapper", "field"); e.addClasses("popover-wrapper", "field", "popover");
        e.addClasses("label", "label"); e.addClasses("input", "input");
        e.addClasses("trigger", "datepicker-trigger"); e.addClasses("value", "datepicker-value");
        e.addClasses("placeholder", "datepicker-placeholder"); e.addClasses("icon", "datepicker-icon");
        e.addClasses("panel", "datepicker-panel", "popover-panel", "hidden"); return e;
    }
    @Override protected ModuleElement colorPickerAloftElement(ModuleElement e) {
        e.addClasses("wrapper", "field"); e.addClasses("label", "label");
        e.addClasses("row", "swatch-row"); e.addClasses("input", "color-input"); e.addClasses("swatch", "swatch"); return e;
    }
    @Override protected ModuleElement formAloftElement(ModuleElement e) {
        e.addClasses("root", "form-group"); e.addSubclasses("root", "inset", "form-inset");
        e.addClasses("title", "font-bold", "text-base", "text-gray-12"); e.addClasses("description", "text-xs", "text-gray-11");
        e.addClasses("body", "flex", "flex-col", "gap-3"); return e;
    }
    @Override protected ModuleElement alertDialogAloftElement(ModuleElement e) {
        e.addClasses("backdrop", "dialog-backdrop"); e.addSubclasses("backdrop", "closed", "hidden");
        e.addClasses("root", "dialog"); e.addClasses("title", "card-title"); e.addClasses("text", "card-text");
        e.addClasses("actions", "card-actions"); e.addClasses("cancel", "btn", "btn-surface");
        e.addClasses("confirm", "btn", "btn-solid", "color-accent");
        e.addClasses("confirm-destructive", "btn", "btn-solid", "color-error"); return e;
    }
    @Override protected ModuleElement teachingTipAloftElement(ModuleElement e) {
        e.addClasses("root", "teachingtip"); e.addSubclasses("root", "closed", "hidden");
        e.addClasses("header", "flex", "items-center", "justify-between"); e.addClasses("title", "font-bold", "text-sm", "text-gray-12");
        e.addClasses("close", "btn", "btn-ghost", "btn-xs"); e.addClasses("text", "text-sm", "text-gray-11");
        e.addClasses("actions", "flex", "justify-end", "gap-2"); e.addClasses("action", "btn", "btn-solid", "color-accent", "btn-sm"); return e;
    }
    @Override protected ModuleElement hoverCardAloftElement(ModuleElement e) {
        e.addClasses("root", "hovercard-wrap"); e.addClasses("trigger", "hovercard-trigger");
        e.addClasses("card", "hovercard-panel"); e.addClasses("title", "font-bold", "text-sm", "text-gray-12");
        e.addClasses("text", "text-xs", "text-gray-11"); return e;
    }
    @Override protected ModuleElement toastAloftElement(ModuleElement e) {
        e.addClasses("root", "toast"); e.addSubclasses("root", "closed", "hidden", "success", "color-success", "error", "color-error", "warning", "color-warning", "info", "color-info");
        e.addClasses("body", "toast-body"); e.addClasses("title", "font-bold", "text-sm", "text-gray-12");
        e.addClasses("text", "text-xs", "text-gray-11"); e.addClasses("actions", "flex", "items-center", "gap-2");
        e.addClasses("action", "btn", "btn-soft", "btn-xs"); e.addClasses("close", "btn", "btn-ghost", "btn-xs"); return e;
    }
    @Override protected ModuleElement richTextAreaAloftElement(ModuleElement e) {
        e.addClasses("wrapper", "field"); e.addClasses("label", "label");
        e.addClasses("root", "richtext"); e.addSubclasses("root", "soft", "input-soft", "error", "input-error");
        e.addClasses("toolbar", "richtext-toolbar"); e.addClasses("btn", "richtext-btn");
        e.addClasses("editor", "richtext-editor"); e.addClasses("help", "field-help"); return e;
    }

    public static String toOklchFunction(Color color) {
        return color == null ? "oklch(0.546 0.215 262)" : toOklchFunction(color.getHex());
    }

    public static String toOklchFunction(String hex) {
        if (hex == null || hex.isBlank()) return "oklch(0.546 0.215 262)";
        if (hex.trim().startsWith("oklch(")) return hex.trim();
        int[] rgb = ColorUtils.hexToRgb(hex);
        if (rgb.length < 3) return "oklch(0.546 0.215 262)";
        double r = linearize(rgb[0] / 255.0);
        double g = linearize(rgb[1] / 255.0);
        double b = linearize(rgb[2] / 255.0);
        double l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
        double m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
        double s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
        double okL = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s;
        double okA = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s;
        double okB = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s;
        double c = Math.sqrt(okA * okA + okB * okB);
        double h = Math.toDegrees(Math.atan2(okB, okA));
        if (h < 0) h += 360.0;
        return String.format(Locale.ROOT, "oklch(%.4f %.4f %.2f)", okL, c, h);
    }

    private static double linearize(double c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
