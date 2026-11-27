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

public class BreadcrumbBarAloftElement extends AloftElement {
    public BreadcrumbBarAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement nav = createElement("nav");
        nav.addAttribute("aria-label", "Breadcrumb");
        applyStyle("root", BreadcrumbBarAloftElement.class, nav, theme);
        applyIdPropIfPresent(nav);
        List<String> items = new ArrayList<>();
        Object raw = var("items");
        if (raw instanceof Collection<?> col) { for (Object o : col) items.add(String.valueOf(o)); }
        else if (raw != null && !String.valueOf(raw).isBlank()) { for (String s : String.valueOf(raw).split(",")) if (!s.trim().isEmpty()) items.add(s.trim()); }
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                HtmlElement sep = createElement("span");
                applyStyle("sep", BreadcrumbBarAloftElement.class, sep, theme);
                sep.addChild(new Content("›"));
                nav.addChild(sep);
            }
            HtmlElement item = createElement("span");
            applyStyle(i == items.size() - 1 ? "current" : "item", BreadcrumbBarAloftElement.class, item, theme);
            item.addChild(new Content(items.get(i)));
            nav.addChild(item);
        }
        return nav;
    }
    @Override protected String name() { return "__breadcrumb_bar__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("items", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
