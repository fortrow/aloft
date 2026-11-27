package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class SkeletonAloftElement extends AloftElement {
    public SkeletonAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement el = createElement("div");
        el.addAttribute("aria-busy", "true");
        String w = var("width") != null ? String.valueOf((Object) var("width")) : "100%";
        String h = var("height") != null ? String.valueOf((Object) var("height")) : "1rem";
        el.addAttribute("style", "width:" + w + ";height:" + h);
        applyVariantProps("variant");
        applyStyle("root", SkeletonAloftElement.class, el, theme);
        applyIdPropIfPresent(el);
        return el;
    }
    @Override protected String name() { return "__skeleton__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("width", T.string()); p.put("height", T.string()); p.put("variant", T.string()); p.put("id", T.string());
        return p;
    }
}
