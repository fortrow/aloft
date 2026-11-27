package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

public class TreeViewAloftElement extends AloftElement {
    public TreeViewAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        root.addAttribute("role", "tree");
        applyStyle("root", TreeViewAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        Object items = var("items");
        if (items instanceof Collection<?> col) { for (Object o : col) addNode(root, String.valueOf(o), theme); }
        else if (items != null && !String.valueOf(items).isBlank()) { for (String s : String.valueOf(items).split(",")) if (!s.trim().isEmpty()) addNode(root, s.trim(), theme); }
        addAll(root, theme, mapper);
        return root;
    }
    private void addNode(HtmlElement root, String label, AloftTheme theme) {
        HtmlElement item = createElement("div");
        item.addAttribute("role", "treeitem");
        applyStyle("label", TreeViewAloftElement.class, item, theme);
        item.addChild(new Content("▸ " + label));
        root.addChild(item);
    }
    @Override protected String name() { return "__tree_view__"; }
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
