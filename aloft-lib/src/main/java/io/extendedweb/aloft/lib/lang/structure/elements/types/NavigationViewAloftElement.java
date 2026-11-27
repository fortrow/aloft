package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

public class NavigationViewAloftElement extends AloftElement {
    public NavigationViewAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyStyle("root", NavigationViewAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        HtmlElement rail = createElement("aside");
        rail.addAttribute("role", "navigation");
        applyStyle("rail", NavigationViewAloftElement.class, rail, theme);
        if (var("title") != null && !String.valueOf((Object) var("title")).isBlank()) {
            HtmlElement brand = createElement("div");
            applyStyle("brand", NavigationViewAloftElement.class, brand, theme);
            brand.addChild(new Content(String.valueOf((Object) var("title"))));
            rail.addChild(brand);
        }
        String active = var("active") != null ? String.valueOf((Object) var("active")) : "";
        Object items = var("items");
        if (items instanceof Collection<?> col) {
            for (Object o : col) addNavItem(rail, String.valueOf(o), active, theme);
        } else if (items != null && !String.valueOf(items).isBlank()) {
            for (String s : String.valueOf(items).split(",")) {
                if (!s.trim().isEmpty()) addNavItem(rail, s.trim(), active, theme);
            }
        }
        addChildPropIfPresent(rail, "pane", theme, mapper);

        HtmlElement content = createElement("main");
        applyStyle("content", NavigationViewAloftElement.class, content, theme);
        addChildPropIfPresent(content, "content", theme, mapper);
        addChildPropIfPresent(content, "child", theme, mapper);
        addAll(content, theme, mapper);

        root.addChild(rail);
        root.addChild(content);
        return root;
    }
    private void addNavItem(HtmlElement rail, String label, String active, AloftTheme theme) {
        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button");
        btn.addAttribute("data-aloft-nav", label);
        boolean isAct = label.equalsIgnoreCase(active);
        if (isAct) btn.addAttribute("aria-current", "page");
        applyStyle(isAct ? "item-active" : "item", NavigationViewAloftElement.class, btn, theme);
        btn.addChild(new Content(label));
        rail.addChild(btn);
    }
    @Override protected String name() { return "__navigation_view__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string()); p.put("items", T.dynamic()); p.put("active", T.string());
        p.put("pane", T.child()); p.put("content", T.child()); p.put("child", T.child()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
