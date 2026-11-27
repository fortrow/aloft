package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class TooltipAloftElement extends AloftElement {
    public TooltipAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("span");
        applyStyle("root", TooltipAloftElement.class, wrap, theme);
        applyIdPropIfPresent(wrap);
        addChildPropIfPresent(wrap, "child", theme, mapper);
        addAll(wrap, theme, mapper);
        HtmlElement bubble = createElement("span");
        bubble.addAttribute("role", "tooltip");
        applyStyle("bubble", TooltipAloftElement.class, bubble, theme);
        bubble.addChild(new Content(var("text") != null ? String.valueOf((Object) var("text")) : ""));
        wrap.addChild(bubble);
        return wrap;
    }
    @Override protected String name() { return "__tooltip__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("text", T.string()); p.put("child", T.child()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
