package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class RatingAloftElement extends AloftElement {
    public RatingAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        int max = parseInt(var("max"), 5);
        int val = parseInt(var("value"), 4);
        HtmlElement root = createElement("div");
        root.addAttribute("role", "radiogroup");
        root.addAttribute("data-value", String.valueOf(val));
        applyStyle("root", RatingAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        for (int i = 1; i <= max; i++) {
            HtmlElement star = createElement("button");
            star.addAttribute("type", "button");
            star.addAttribute("data-aloft-star", String.valueOf(i));
            star.addAttribute("aria-label", i + " stars");
            applyStyle(i <= val ? "star-on" : "star", RatingAloftElement.class, star, theme);
            star.addChild(new Content("★"));
            root.addChild(star);
        }
        return root;
    }
    private static int parseInt(Object v, int def) {
        try { return v == null ? def : (int) Math.round(Double.parseDouble(String.valueOf(v))); } catch (Exception e) { return def; }
    }
    @Override protected String name() { return "__rating__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("value", T.dynamic()); p.put("max", T.dynamic()); p.put("readonly", T.bool()); p.put("id", T.string());
        return p;
    }
}
