package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

public class TabBarAloftElement extends AloftElement {
    public TabBarAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("nav");
        root.addAttribute("role", "tablist");
        applyStyle("root", TabBarAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        String active = var("active") != null ? String.valueOf((Object) var("active")) : "";
        Object items = var("items");
        int idx = 0;
        if (items instanceof Collection<?> col) {
            for (Object o : col) { addItem(root, String.valueOf(o), idx++ == 0 && active.isBlank() || String.valueOf(o).equalsIgnoreCase(active), theme); }
        } else if (items != null && !String.valueOf(items).isBlank()) {
            for (String s : String.valueOf(items).split(",")) {
                if (!s.trim().isEmpty()) addItem(root, s.trim(), idx++ == 0 && active.isBlank() || s.trim().equalsIgnoreCase(active), theme);
            }
        }
        addAll(root, theme, mapper);
        return root;
    }
    private void addItem(HtmlElement root, String label, boolean active, AloftTheme theme) {
        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button"); btn.addAttribute("role", "tab");
        btn.addAttribute("aria-selected", String.valueOf(active));
        btn.addAttribute("data-aloft-tabbar", label);
        applyStyle(active ? "item-active" : "item", TabBarAloftElement.class, btn, theme);
        btn.addChild(new Content(label));
        root.addChild(btn);
    }
    @Override protected String name() { return "__tab_bar__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("items", T.dynamic()); p.put("active", T.string()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
