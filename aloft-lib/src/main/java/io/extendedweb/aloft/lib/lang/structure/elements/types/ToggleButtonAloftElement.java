package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class ToggleButtonAloftElement extends AloftElement {
    public ToggleButtonAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement el = createElement("button");
        el.addAttribute("type", "button");
        el.addAttribute("data-aloft-toggle", "true");
        boolean pressed = var("pressed") instanceof Boolean b && b;
        el.addAttribute("aria-pressed", String.valueOf(pressed));
        if (pressed) addSubclass("pressed");
        applyVariantProps("variant", "size");
        applyStyle("root", ToggleButtonAloftElement.class, el, theme);
        applyIdPropIfPresent(el);
        String text = var("text") != null ? String.valueOf((Object) var("text")) : "";
        el.addChild(new Content(text));
        return el;
    }
    @Override protected String name() { return "__toggle_button__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("text", T.string());
        p.put("icon", T.string());
        p.put("pressed", T.bool());
        p.put("variant", T.string());
        p.put("size", T.string());
        p.put("onChange", T.string());
        p.put("id", T.string());
        return p;
    }
}
