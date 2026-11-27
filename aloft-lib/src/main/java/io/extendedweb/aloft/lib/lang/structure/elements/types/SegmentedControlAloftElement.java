package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

public class SegmentedControlAloftElement extends AloftElement {
    public SegmentedControlAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        root.addAttribute("role", "tablist");
        applyStyle("root", SegmentedControlAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        String selected = var("value") != null ? String.valueOf((Object) var("value")) : "";
        Object opts = var("options");
        int idx = 0;
        if (opts instanceof Collection<?> col) {
            for (Object o : col) {
                String label = String.valueOf(o);
                addItem(root, label, idx == 0 && selected.isBlank() || label.equals(selected), theme);
                idx++;
            }
        } else if (opts != null && !String.valueOf(opts).isBlank()) {
            for (String s : String.valueOf(opts).split(",")) {
                String label = s.trim();
                if (!label.isEmpty()) {
                    addItem(root, label, idx == 0 && selected.isBlank() || label.equals(selected), theme);
                    idx++;
                }
            }
        }
        return root;
    }
    private void addItem(HtmlElement root, String label, boolean active, AloftTheme theme) {
        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button");
        btn.addAttribute("role", "tab");
        btn.addAttribute("aria-selected", String.valueOf(active));
        btn.addAttribute("data-aloft-seg", label);
        applyStyle(active ? "item-active" : "item", SegmentedControlAloftElement.class, btn, theme);
        btn.addChild(new Content(label));
        root.addChild(btn);
    }
    @Override protected String name() { return "__segmented_control__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("options", T.dynamic());
        p.put("value", T.string());
        p.put("size", T.string());
        p.put("onChange", T.string());
        p.put("id", T.string());
        return p;
    }
}
