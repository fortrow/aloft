package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class GaugeAloftElement extends AloftElement {
    public GaugeAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        double val = parseNum(var("value"), 72);
        double max = Math.max(1, parseNum(var("max"), 100));
        int pct = (int) Math.round(Math.max(0, Math.min(100, (val / max) * 100.0)));
        HtmlElement root = createElement("div");
        root.addAttribute("role", "meter"); root.addAttribute("aria-valuenow", String.valueOf(pct));
        applyStyle("root", GaugeAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        HtmlElement valSpan = createElement("span");
        applyStyle("value", GaugeAloftElement.class, valSpan, theme);
        valSpan.addChild(new Content(pct + "%"));
        root.addChild(valSpan);
        if (var("label") != null) {
            HtmlElement lbl = createElement("span"); applyStyle("label", GaugeAloftElement.class, lbl, theme);
            lbl.addChild(new Content(String.valueOf((Object) var("label")))); root.addChild(lbl);
        }
        return root;
    }
    private static double parseNum(Object v, double def) {
        try { return v == null ? def : Double.parseDouble(String.valueOf(v)); } catch (Exception e) { return def; }
    }
    @Override protected String name() { return "__gauge__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("value", T.dynamic()); p.put("max", T.dynamic()); p.put("label", T.string()); p.put("id", T.string());
        return p;
    }
}
