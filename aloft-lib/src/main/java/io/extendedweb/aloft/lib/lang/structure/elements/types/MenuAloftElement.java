package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

public class MenuAloftElement extends AloftElement {
    public MenuAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("root", MenuAloftElement.class, wrap, theme);
        applyIdPropIfPresent(wrap);
        HtmlElement trig = createElement("button");
        trig.addAttribute("type", "button"); trig.addAttribute("data-aloft-action", "toggle-popover");
        trig.addAttribute("aria-haspopup", "menu"); trig.addAttribute("aria-expanded", "false");
        applyStyle("trigger", MenuAloftElement.class, trig, theme);
        trig.addChild(new Content((var("label") != null ? String.valueOf((Object) var("label")) : "Menu") + " ▾"));
        wrap.addChild(trig);

        HtmlElement panel = createElement("div");
        panel.addAttribute("role", "menu");
        applyStyle("panel", MenuAloftElement.class, panel, theme);
        Object items = var("items");
        if (items instanceof Collection<?> col) { for (Object o : col) addItem(panel, String.valueOf(o), theme); }
        else if (items != null && !String.valueOf(items).isBlank()) { for (String s : String.valueOf(items).split(",")) if (!s.trim().isEmpty()) addItem(panel, s.trim(), theme); }
        wrap.addChild(panel);
        return wrap;
    }
    private void addItem(HtmlElement panel, String label, AloftTheme theme) {
        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button"); btn.addAttribute("role", "menuitem");
        btn.addAttribute("data-aloft-menu-item", label);
        applyStyle("item", MenuAloftElement.class, btn, theme);
        btn.addChild(new Content(label));
        panel.addChild(btn);
    }
    @Override protected String name() { return "__menu__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("items", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
