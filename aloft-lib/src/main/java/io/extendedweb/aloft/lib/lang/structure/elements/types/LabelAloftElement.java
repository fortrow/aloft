package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class LabelAloftElement extends AloftElement {
    public LabelAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement el = createElement("label");
        if (var("for") != null) el.addAttribute("for", String.valueOf((Object) var("for")));
        applyStyle("root", LabelAloftElement.class, el, theme);
        applyIdPropIfPresent(el);
        if (var("text") != null) el.addChild(new Content(String.valueOf((Object) var("text"))));
        addAll(el, theme, mapper);
        return el;
    }
    @Override protected String name() { return "__label__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("text", T.string());
        p.put("icon", T.string());
        p.put("for", T.string());
        p.put("id", T.string());
        p.put("children", T.dynamic());
        return p;
    }
}
