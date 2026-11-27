package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class SwitchAloftElement extends AloftElement {
    public SwitchAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("label");
        applyStyle("wrapper", SwitchAloftElement.class, wrap, theme);
        HtmlElement inp = createElement("input");
        inp.addAttribute("type", "checkbox");
        inp.addAttribute("role", "switch");
        if (var("checked") instanceof Boolean b && b) inp.addAttribute("checked", "checked");
        applyStyle("input", SwitchAloftElement.class, inp, theme);
        applyIdPropIfPresent(inp);
        wrap.addChild(inp);
        if (var("label") != null) {
            HtmlElement span = createElement("span");
            span.addChild(new Content(String.valueOf((Object) var("label"))));
            wrap.addChild(span);
        }
        return wrap;
    }
    @Override protected String name() { return "__switch__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("checked", T.bool()); p.put("disabled", T.bool()); p.put("onChange", T.string()); p.put("id", T.string());
        return p;
    }
}
