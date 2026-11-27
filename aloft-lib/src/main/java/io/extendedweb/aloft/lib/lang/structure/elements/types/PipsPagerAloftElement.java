package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class PipsPagerAloftElement extends AloftElement {
    public PipsPagerAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        int count = parseInt(var("count") != null ? var("count") : var("pages"), 5);
        int active = parseInt(var("active"), 0);
        HtmlElement root = createElement("div");
        root.addAttribute("role", "tablist");
        applyStyle("root", PipsPagerAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        for (int i = 0; i < count; i++) {
            HtmlElement pip = createElement("button");
            pip.addAttribute("type", "button"); pip.addAttribute("aria-label", "Page " + (i + 1));
            pip.addAttribute("data-aloft-pip", String.valueOf(i));
            applyStyle(i == active ? "pip-active" : "pip", PipsPagerAloftElement.class, pip, theme);
            root.addChild(pip);
        }
        return root;
    }
    private static int parseInt(Object v, int def) {
        try { return v == null ? def : (int) Math.round(Double.parseDouble(String.valueOf(v))); } catch (Exception e) { return def; }
    }
    @Override protected String name() { return "__pips_pager__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("count", T.dynamic()); p.put("pages", T.dynamic()); p.put("active", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
