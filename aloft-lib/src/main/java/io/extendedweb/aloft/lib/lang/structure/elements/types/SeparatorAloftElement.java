package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class SeparatorAloftElement extends AloftElement {
    public SeparatorAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        String orientation = var("orientation") != null ? String.valueOf((Object) var("orientation")) : "horizontal";
        String label = var("label") != null ? String.valueOf((Object) var("label")) : "";
        if (!label.isBlank()) {
            HtmlElement wrap = createElement("div");
            wrap.addAttribute("role", "separator");
            applyStyle("labeled", SeparatorAloftElement.class, wrap, theme);
            HtmlElement l1 = createElement("hr"); applyStyle("root", SeparatorAloftElement.class, l1, theme);
            HtmlElement txt = createElement("span"); applyStyle("label", SeparatorAloftElement.class, txt, theme); txt.addChild(new Content(label));
            HtmlElement l2 = createElement("hr"); applyStyle("root", SeparatorAloftElement.class, l2, theme);
            wrap.addChild(l1); wrap.addChild(txt); wrap.addChild(l2);
            applyIdPropIfPresent(wrap);
            return wrap;
        }
        HtmlElement el = createElement("vertical".equalsIgnoreCase(orientation) ? "div" : "hr");
        el.addAttribute("role", "separator");
        el.addAttribute("aria-orientation", orientation);
        if ("vertical".equalsIgnoreCase(orientation)) addSubclass("vertical");
        applyStyle("root", SeparatorAloftElement.class, el, theme);
        applyIdPropIfPresent(el);
        return el;
    }
    @Override protected String name() { return "__separator__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("orientation", T.string());
        p.put("label", T.string());
        p.put("id", T.string());
        return p;
    }
}
