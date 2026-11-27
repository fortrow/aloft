package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class TextAreaAloftElement extends AloftElement {
    public TextAreaAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("wrapper", TextAreaAloftElement.class, wrap, theme);
        if (var("label") != null && !String.valueOf((Object) var("label")).isBlank()) {
            HtmlElement lbl = createElement("label");
            applyStyle("label", TextAreaAloftElement.class, lbl, theme);
            lbl.addChild(new Content(String.valueOf((Object) var("label"))));
            wrap.addChild(lbl);
        }
        HtmlElement ta = createElement("textarea");
        if (var("placeholder") != null) ta.addAttribute("placeholder", String.valueOf((Object) var("placeholder")));
        if (var("rows") != null) ta.addAttribute("rows", String.valueOf((Object) var("rows")));
        applyVariantProps("variant");
        applyStyle("root", TextAreaAloftElement.class, ta, theme);
        applyIdPropIfPresent(ta);
        if (var("value") != null) ta.addChild(new Content(String.valueOf((Object) var("value"))));
        wrap.addChild(ta);
        return wrap;
    }
    @Override protected String name() { return "__text_area__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("placeholder", T.string()); p.put("value", T.string());
        p.put("rows", T.number()); p.put("variant", T.string()); p.put("onInput", T.string()); p.put("id", T.string());
        return p;
    }
}
