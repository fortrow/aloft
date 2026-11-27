package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class SplitViewAloftElement extends AloftElement {
    public SplitViewAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyStyle("root", SplitViewAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        HtmlElement pane = createElement("aside");
        applyStyle("pane", SplitViewAloftElement.class, pane, theme);
        addChildPropIfPresent(pane, "pane", theme, mapper);
        addChildPropIfPresent(pane, "sidebar", theme, mapper);
        HtmlElement content = createElement("div");
        applyStyle("content", SplitViewAloftElement.class, content, theme);
        addChildPropIfPresent(content, "content", theme, mapper);
        addChildPropIfPresent(content, "child", theme, mapper);
        addAll(content, theme, mapper);
        root.addChild(pane);
        root.addChild(content);
        return root;
    }
    @Override protected String name() { return "__split_view__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("pane", T.child());
        p.put("sidebar", T.child());
        p.put("content", T.child());
        p.put("child", T.child());
        p.put("children", T.dynamic());
        p.put("id", T.string());
        return p;
    }
}
