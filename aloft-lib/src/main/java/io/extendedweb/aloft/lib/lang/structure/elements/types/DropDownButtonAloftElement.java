package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

/** WinUI 3 / SwiftUI DropDownButton composite: button with trailing chevron opening an Acrylic menu. */
public class DropDownButtonAloftElement extends AloftElement {
    public DropDownButtonAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("root", DropDownButtonAloftElement.class, wrap, theme);
        applyIdPropIfPresent(wrap);

        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button");
        btn.addAttribute("data-aloft-action", "toggle-popover");
        btn.addAttribute("aria-haspopup", "menu");
        btn.addAttribute("aria-expanded", "false");
        applyVariantProps("variant", "size");
        applyStyle("trigger", DropDownButtonAloftElement.class, btn, theme);
        Object lbl = var("text") != null ? var("text") : var("label");
        btn.addChild(new Content((lbl != null ? String.valueOf(lbl) : "Options") + " ▾"));
        wrap.addChild(btn);

        HtmlElement panel = createElement("div");
        panel.addAttribute("role", "menu");
        applyStyle("panel", DropDownButtonAloftElement.class, panel, theme);
        Object items = var("items");
        if (items instanceof Collection<?> col) {
            for (Object o : col) addItem(panel, String.valueOf(o), theme);
        } else if (items != null && !String.valueOf(items).isBlank()) {
            for (String s : String.valueOf(items).split(",")) if (!s.trim().isEmpty()) addItem(panel, s.trim(), theme);
        }
        wrap.addChild(panel);
        return wrap;
    }
    private void addItem(HtmlElement panel, String text, AloftTheme theme) {
        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button"); btn.addAttribute("role", "menuitem");
        btn.addAttribute("data-aloft-menu-item", text);
        applyStyle("item", DropDownButtonAloftElement.class, btn, theme);
        btn.addChild(new Content(text));
        panel.addChild(btn);
    }
    @Override protected String name() { return "__dropdown_button__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("text", T.string()); p.put("label", T.string()); p.put("variant", T.string());
        p.put("size", T.string()); p.put("items", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
