package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class TitleBarAloftElement extends AloftElement {
    public TitleBarAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("header");
        applyStyle("root", TitleBarAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        HtmlElement left = createElement("div");
        applyStyle("start", TitleBarAloftElement.class, left, theme);
        String title = var("title") != null ? String.valueOf((Object) var("title")) : "";
        if (!title.isBlank()) {
            HtmlElement span = createElement("span");
            applyStyle("title", TitleBarAloftElement.class, span, theme);
            span.addChild(new Content(title));
            left.addChild(span);
        }
        String subtitle = var("subtitle") != null ? String.valueOf((Object) var("subtitle")) : "";
        if (!subtitle.isBlank()) {
            HtmlElement sub = createElement("span");
            applyStyle("subtitle", TitleBarAloftElement.class, sub, theme);
            sub.addChild(new Content(subtitle));
            left.addChild(sub);
        }
        root.addChild(left);
        HtmlElement end = createElement("div");
        applyStyle("end", TitleBarAloftElement.class, end, theme);
        addChildPropIfPresent(end, "actions", theme, mapper);
        addChildPropIfPresent(end, "end", theme, mapper);
        addAll(end, theme, mapper);
        root.addChild(end);
        return root;
    }
    @Override protected String name() { return "__title_bar__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string());
        p.put("subtitle", T.string());
        p.put("icon", T.string());
        p.put("actions", T.child());
        p.put("end", T.child());
        p.put("children", T.dynamic());
        p.put("id", T.string());
        return p;
    }
}
