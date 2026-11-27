package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/** WinUI 3 / SwiftUI ColorPicker composite with Radix accent swatches + live hex preview. */
public class ColorPickerAloftElement extends AloftElement {
    public ColorPickerAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("wrapper", ColorPickerAloftElement.class, wrap, theme);
        Object lbl = var("label");
        if (lbl != null && !String.valueOf(lbl).isBlank()) {
            HtmlElement l = createElement("label");
            applyStyle("label", ColorPickerAloftElement.class, l, theme);
            l.addChild(new Content(String.valueOf(lbl)));
            wrap.addChild(l);
        }
        String current = var("value") != null ? String.valueOf((Object) var("value")) : "#2563eb";
        HtmlElement row = createElement("div");
        applyStyle("row", ColorPickerAloftElement.class, row, theme);

        HtmlElement inp = createElement("input");
        inp.addAttribute("type", "color");
        inp.addAttribute("value", current);
        applyStyle("input", ColorPickerAloftElement.class, inp, theme);
        applyIdPropIfPresent(inp);
        row.addChild(inp);

        String swatches = var("swatches") != null ? String.valueOf((Object) var("swatches")) : "#2563eb,#7c3aed,#0ea5e9,#16a34a,#d97706,#dc2626";
        for (String hex : swatches.split(",")) {
            String h = hex.trim();
            if (h.isEmpty()) continue;
            HtmlElement sw = createElement("button");
            sw.addAttribute("type", "button");
            sw.addAttribute("data-aloft-swatch", h);
            sw.addAttribute("aria-label", h);
            sw.addAttribute("style", "background:" + h);
            applyStyle("swatch", ColorPickerAloftElement.class, sw, theme);
            row.addChild(sw);
        }
        wrap.addChild(row);
        return wrap;
    }
    @Override protected String name() { return "__color_picker__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("value", T.string()); p.put("swatches", T.string());
        p.put("onChange", T.string()); p.put("id", T.string());
        return p;
    }
}
