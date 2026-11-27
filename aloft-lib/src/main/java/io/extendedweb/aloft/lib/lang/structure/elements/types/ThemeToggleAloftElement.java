package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/**
 * Built-in theme mode selector ({@code ThemeToggle} / {@code ThemeSelector}) supporting
 * {@code "toggle"} (switch), {@code "select"} (Light/Dark/System dropdown), and {@code "button"}
 * variants. Persists the selected mode to a browser cookie (default {@code aloft_theme}).
 */
public class ThemeToggleAloftElement extends AloftElement {

    public ThemeToggleAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        String cookieName = stringOr(var("cookie"), theme != null ? theme.getCookieName() : "aloft_theme");
        String lightTheme = stringOr(var("lightTheme"), "light");
        String darkTheme = stringOr(var("darkTheme"), "dark");
        String variant = stringOr(var("variant"), "toggle").toLowerCase();
        String label = stringOr(var("label"), "Toggle dark mode");

        if ("select".equals(variant)) {
            HtmlElement select = createElement("select");
            select.addAttribute("aria-label", label);
            select.addAttribute("data-aloft-theme-control", "select");
            select.addAttribute("data-aloft-theme-cookie", cookieName);
            select.addAttribute("data-aloft-light", lightTheme);
            select.addAttribute("data-aloft-dark", darkTheme);
            applyVariantProps("size");
            applyStyle("select", ThemeToggleAloftElement.class, select, theme);
            applyIdPropIfPresent(select);

            select.addChild(buildOption(lightTheme, "Light"));
            select.addChild(buildOption(darkTheme, "Dark"));
            select.addChild(buildOption("system", "System"));
            return select;
        }

        if ("button".equals(variant)) {
            HtmlElement btn = createElement("button");
            btn.addAttribute("type", "button");
            btn.addAttribute("aria-label", label);
            btn.addAttribute("data-aloft-theme-control", "button");
            btn.addAttribute("data-aloft-theme-cookie", cookieName);
            btn.addAttribute("data-aloft-light", lightTheme);
            btn.addAttribute("data-aloft-dark", darkTheme);
            applyVariantProps("size");
            applyStyle("button", ThemeToggleAloftElement.class, btn, theme);
            applyIdPropIfPresent(btn);
            btn.addChild(new Content(label));
            return btn;
        }

        // Default: labeled toggle switch
        HtmlElement wrapper = createElement("label");
        wrapper.addAttribute("aria-label", label);
        applyStyle("wrapper", ThemeToggleAloftElement.class, wrapper, theme);
        applyIdPropIfPresent(wrapper);

        HtmlElement sunLabel = createElement("span");
        applyStyle("label-light", ThemeToggleAloftElement.class, sunLabel, theme);
        sunLabel.addChild(new Content(stringOr(var("lightLabel"), "Light")));
        wrapper.addChild(sunLabel);

        HtmlElement input = createElement("input");
        input.addAttribute("type", "checkbox");
        input.addAttribute("value", darkTheme);
        input.addAttribute("aria-label", label);
        input.addAttribute("data-aloft-theme-control", "toggle");
        input.addAttribute("data-aloft-theme-cookie", cookieName);
        input.addAttribute("data-aloft-light", lightTheme);
        input.addAttribute("data-aloft-dark", darkTheme);
        applyVariantProps("size");
        applyStyle("toggle", ThemeToggleAloftElement.class, input, theme);
        wrapper.addChild(input);

        HtmlElement moonLabel = createElement("span");
        applyStyle("label-dark", ThemeToggleAloftElement.class, moonLabel, theme);
        moonLabel.addChild(new Content(stringOr(var("darkLabel"), "Dark")));
        wrapper.addChild(moonLabel);

        return wrapper;
    }

    private HtmlElement buildOption(String value, String label) {
        HtmlElement opt = createElement("option");
        opt.addAttribute("value", value);
        opt.addChild(new Content(label));
        return opt;
    }

    private static String stringOr(Object val, String fallback) {
        if (val == null) return fallback;
        String s = String.valueOf(val).trim();
        return s.isEmpty() ? fallback : s;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.TOGGLE, AloftElementActions.SET_VALUE, AloftElementActions.CLICK};
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[]{AloftElementListeners.ON_CHANGE, AloftElementListeners.ON_CLICK};
    }

    @Override
    protected String name() { return "__theme_toggle__"; }

    @Override
    protected boolean acceptsIterator() { return false; }

    @Override
    protected boolean acceptsBuilder() { return false; }

    @Override
    protected boolean requiresBuilder() { return false; }

    @Override
    protected boolean isExtensible() { return false; }

    @Override
    protected boolean acceptsChild() { return false; }

    @Override
    protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() {
        return properties();
    }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("variant", T.string());
        props.put("cookie", T.string());
        props.put("lightTheme", T.string());
        props.put("darkTheme", T.string());
        props.put("lightLabel", T.string());
        props.put("darkLabel", T.string());
        props.put("label", T.string());
        props.put("size", T.string());
        props.put("id", T.string());
        return props;
    }

}
