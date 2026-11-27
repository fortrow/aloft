package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

/** WinUI 3 SplitButton composite: primary action button fused with a chevron dropdown menu. */
public class SplitButtonAloftElement extends AloftElement {
    public SplitButtonAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("root", SplitButtonAloftElement.class, wrap, theme);
        applyIdPropIfPresent(wrap);

        HtmlElement group = createElement("div");
        applyStyle("group", SplitButtonAloftElement.class, group, theme);

        HtmlElement primary = createElement("button");
        primary.addAttribute("type", "button");
        applyVariantProps("variant", "size");
        applyStyle("primary", SplitButtonAloftElement.class, primary, theme);
        Object lbl = var("text") != null ? var("text") : var("label");
        primary.addChild(new Content(lbl != null ? String.valueOf(lbl) : "Action"));

        HtmlElement chevron = createElement("button");
        chevron.addAttribute("type", "button");
        chevron.addAttribute("data-aloft-action", "toggle-popover");
        chevron.addAttribute("aria-haspopup", "menu");
        chevron.addAttribute("aria-expanded", "false");
        chevron.addAttribute("aria-label", "More options");
        applyStyle("chevron", SplitButtonAloftElement.class, chevron, theme);
        chevron.addChild(new Content("▾"));

        group.addChild(primary);
        group.addChild(chevron);
        wrap.addChild(group);

        HtmlElement panel = createElement("div");
        panel.addAttribute("role", "menu");
        applyStyle("panel", SplitButtonAloftElement.class, panel, theme);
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
        applyStyle("item", SplitButtonAloftElement.class, btn, theme);
        btn.addChild(new Content(text));
        panel.addChild(btn);
    }
    @Override protected String name() { return "__split_button__"; }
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
        p.put("size", T.string()); p.put("items", T.dynamic()); p.put("onClick", T.string()); p.put("id", T.string());
        return p;
    }
}
