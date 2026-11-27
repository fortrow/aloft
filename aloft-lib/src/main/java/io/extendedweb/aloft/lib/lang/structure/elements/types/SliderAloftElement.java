package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class SliderAloftElement extends AloftElement {
    public SliderAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("wrapper", SliderAloftElement.class, wrap, theme);
        if (var("label") != null && !String.valueOf((Object) var("label")).isBlank()) {
            HtmlElement lbl = createElement("label");
            applyStyle("label", SliderAloftElement.class, lbl, theme);
            lbl.addChild(new Content(String.valueOf((Object) var("label"))));
            wrap.addChild(lbl);
        }
        HtmlElement inp = createElement("input");
        inp.addAttribute("type", "range");
        inp.addAttribute("min", var("min") != null ? String.valueOf((Object) var("min")) : "0");
        inp.addAttribute("max", var("max") != null ? String.valueOf((Object) var("max")) : "100");
        inp.addAttribute("value", var("value") != null ? String.valueOf((Object) var("value")) : "50");
        if (var("step") != null) inp.addAttribute("step", String.valueOf((Object) var("step")));
        applyStyle("root", SliderAloftElement.class, inp, theme);
        applyIdPropIfPresent(inp);
        wrap.addChild(inp);
        return wrap;
    }
    @Override protected String name() { return "__slider__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("min", T.dynamic()); p.put("max", T.dynamic());
        p.put("value", T.dynamic()); p.put("step", T.dynamic()); p.put("onInput", T.string()); p.put("id", T.string());
        return p;
    }
}
