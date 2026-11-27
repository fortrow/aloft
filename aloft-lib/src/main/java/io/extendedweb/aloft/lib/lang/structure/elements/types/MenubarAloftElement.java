package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

public class MenubarAloftElement extends AloftElement {
    public MenubarAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement el = createElement("div");
        el.addAttribute("role", "menubar");
        applyStyle("root", MenubarAloftElement.class, el, theme);
        applyIdPropIfPresent(el);
        Object items = var("items");
        if (items instanceof Collection<?> col) { for (Object o : col) addMenuBtn(el, String.valueOf(o), theme); }
        else if (items != null && !String.valueOf(items).isBlank()) { for (String s : String.valueOf(items).split(",")) if (!s.trim().isEmpty()) addMenuBtn(el, s.trim(), theme); }
        addAll(el, theme, mapper);
        return el;
    }
    private void addMenuBtn(HtmlElement root, String label, AloftTheme theme) {
        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button"); btn.addAttribute("role", "menuitem");
        applyStyle("item", MenubarAloftElement.class, btn, theme);
        btn.addChild(new Content(label));
        root.addChild(btn);
    }
    @Override protected String name() { return "__menubar__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("items", T.dynamic()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
