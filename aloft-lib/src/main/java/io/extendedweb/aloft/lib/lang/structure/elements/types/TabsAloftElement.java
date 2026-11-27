package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class TabsAloftElement extends AloftElement {
    public TabsAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyStyle("root", TabsAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        List<String> tabNames = new ArrayList<>();
        Object tabs = var("tabs");
        if (tabs instanceof Collection<?> col) {
            for (Object o : col) tabNames.add(String.valueOf(o));
        } else if (tabs != null && !String.valueOf(tabs).isBlank()) {
            for (String s : String.valueOf(tabs).split(",")) if (!s.trim().isEmpty()) tabNames.add(s.trim());
        }
        String active = var("active") != null ? String.valueOf((Object) var("active")) : (tabNames.isEmpty() ? "" : tabNames.get(0));

        int activeIdx = 0;
        HtmlElement list = createElement("div");
        list.addAttribute("role", "tablist");
        applyStyle("list", TabsAloftElement.class, list, theme);
        for (int i = 0; i < tabNames.size(); i++) {
            String label = tabNames.get(i);
            boolean isAct = label.equalsIgnoreCase(active) || (active.isBlank() && i == 0);
            if (isAct) activeIdx = i;
            HtmlElement btn = createElement("button");
            btn.addAttribute("type", "button"); btn.addAttribute("role", "tab");
            btn.addAttribute("aria-selected", String.valueOf(isAct));
            btn.addAttribute("data-aloft-tab", String.valueOf(i));
            applyStyle(isAct ? "tab-active" : "tab", TabsAloftElement.class, btn, theme);
            btn.addChild(new Content(label));
            list.addChild(btn);
        }
        root.addChild(list);

        if (!children.isEmpty()) {
            for (int i = 0; i < children.size(); i++) {
                HtmlElement panel = createElement("div");
                panel.addAttribute("role", "tabpanel");
                panel.addAttribute("data-aloft-panel", String.valueOf(i));
                applyStyle(i == activeIdx ? "panel" : "panel-hidden", TabsAloftElement.class, panel, theme);
                HtmlElement rendered = children.get(i).html(theme, mapper);
                if (rendered != null) panel.addChild(rendered);
                root.addChild(panel);
            }
        } else {
            HtmlElement panel = createElement("div");
            panel.addAttribute("role", "tabpanel");
            panel.addAttribute("data-aloft-panel", "0");
            applyStyle("panel", TabsAloftElement.class, panel, theme);
            addChildPropIfPresent(panel, "child", theme, mapper);
            root.addChild(panel);
        }
        return root;
    }
    @Override protected String name() { return "__tabs__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("tabs", T.dynamic()); p.put("active", T.string()); p.put("child", T.child()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
