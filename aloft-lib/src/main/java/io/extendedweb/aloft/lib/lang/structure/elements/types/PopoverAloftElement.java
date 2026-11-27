package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class PopoverAloftElement extends AloftElement {
    public PopoverAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("root", PopoverAloftElement.class, wrap, theme);
        applyIdPropIfPresent(wrap);
        HtmlElement trig = createElement("button");
        trig.addAttribute("type", "button"); trig.addAttribute("data-aloft-action", "toggle-popover");
        applyStyle("trigger", PopoverAloftElement.class, trig, theme);
        trig.addChild(new Content(var("label") != null ? String.valueOf((Object) var("label")) : "Open"));
        wrap.addChild(trig);

        HtmlElement panel = createElement("div");
        applyStyle("panel", PopoverAloftElement.class, panel, theme);
        if (var("text") != null) panel.addChild(new Content(String.valueOf((Object) var("text"))));
        addChildPropIfPresent(panel, "child", theme, mapper);
        addAll(panel, theme, mapper);
        wrap.addChild(panel);
        return wrap;
    }
    @Override protected String name() { return "__popover__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("text", T.string()); p.put("child", T.child()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
