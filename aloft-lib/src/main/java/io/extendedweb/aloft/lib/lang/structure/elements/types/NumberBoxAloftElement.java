package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class NumberBoxAloftElement extends AloftElement {
    public NumberBoxAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("wrapper", NumberBoxAloftElement.class, wrap, theme);
        if (var("label") != null && !String.valueOf((Object) var("label")).isBlank()) {
            HtmlElement lbl = createElement("label");
            applyStyle("label", NumberBoxAloftElement.class, lbl, theme);
            lbl.addChild(new Content(String.valueOf((Object) var("label"))));
            wrap.addChild(lbl);
        }
        HtmlElement box = createElement("div");
        applyStyle("root", NumberBoxAloftElement.class, box, theme);
        HtmlElement inp = createElement("input");
        inp.addAttribute("type", "number");
        inp.addAttribute("value", var("value") != null ? String.valueOf((Object) var("value")) : "0");
        if (var("min") != null) inp.addAttribute("min", String.valueOf((Object) var("min")));
        if (var("max") != null) inp.addAttribute("max", String.valueOf((Object) var("max")));
        inp.addAttribute("step", var("step") != null ? String.valueOf((Object) var("step")) : "1");
        applyStyle("input", NumberBoxAloftElement.class, inp, theme);
        applyIdPropIfPresent(inp);

        HtmlElement dec = createElement("button");
        dec.addAttribute("type", "button"); dec.addAttribute("data-aloft-action", "step-dec"); dec.addAttribute("aria-label", "Decrease");
        applyStyle("btn", NumberBoxAloftElement.class, dec, theme); dec.addChild(new Content("−"));

        HtmlElement inc = createElement("button");
        inc.addAttribute("type", "button"); inc.addAttribute("data-aloft-action", "step-inc"); inc.addAttribute("aria-label", "Increase");
        applyStyle("btn", NumberBoxAloftElement.class, inc, theme); inc.addChild(new Content("+"));

        box.addChild(inp); box.addChild(dec); box.addChild(inc);
        wrap.addChild(box);
        return wrap;
    }
    @Override protected String name() { return "__number_box__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("value", T.dynamic()); p.put("min", T.dynamic());
        p.put("max", T.dynamic()); p.put("step", T.dynamic()); p.put("onInput", T.string()); p.put("id", T.string());
        return p;
    }
}
