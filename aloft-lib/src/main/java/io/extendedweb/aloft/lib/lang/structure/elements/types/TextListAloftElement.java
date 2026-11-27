package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class TextListAloftElement extends AloftElement {

    public TextListAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        boolean ordered = flag("ordered");
        HtmlElement root = createElement(ordered ? "ol" : "ul");

        Object variantVal = var("variant");
        String variantStr = variantVal != null ? String.valueOf(variantVal).trim().toLowerCase() : "";
        boolean isMenu = variantStr.contains("menu") || variantStr.contains("horizontal") || variantStr.contains("vertical");

        applyVariantProps("variant", "size");
        applyStyle(isMenu ? "menu" : "root", TextListAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object titleVal = var("title");
        if (titleVal != null && !String.valueOf(titleVal).isBlank()) {
            HtmlElement titleLi = createElement("li");
            applyStyle("title", TextListAloftElement.class, titleLi, theme);
            titleLi.addChild(new Content(String.valueOf(titleVal)));
            root.addChild("title", titleLi);
        }

        for (Object item : extractItems(var("items"))) {
            HtmlElement li = createElement("li");
            if (!isMenu) applyStyle("item", TextListAloftElement.class, li, theme);
            if (item instanceof AloftComponent comp) {
                HtmlElement rendered = comp.html(theme, mapper);
                if (rendered != null) li.addChild(rendered);
            } else {
                li.addChild(new Content(String.valueOf(item)));
            }
            root.addChild(li);
        }

        for (AloftComponent child : children) {
            HtmlElement li = createElement("li");
            if (!isMenu) applyStyle("item", TextListAloftElement.class, li, theme);
            HtmlElement rendered = child.html(theme, mapper);
            if (rendered != null) li.addChild(rendered);
            root.addChild(li);
        }

        return root;
    }

    private static List<Object> extractItems(Object raw) {
        List<Object> items = new ArrayList<>();
        while (raw instanceof V v) raw = v.get();
        if (raw == null) return items;
        if (raw instanceof Collection<?> col) {
            for (Object o : col) {
                Object unwrapped = o;
                while (unwrapped instanceof V v) unwrapped = v.get();
                if (unwrapped != null) items.add(unwrapped);
            }
        } else if (raw instanceof Object[] arr) {
            for (Object o : arr) {
                Object unwrapped = o;
                while (unwrapped instanceof V v) unwrapped = v.get();
                if (unwrapped != null) items.add(unwrapped);
            }
        } else {
            String s = String.valueOf(raw).trim();
            if (!s.isEmpty()) {
                for (String part : s.split(",")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) items.add(trimmed);
                }
            }
        }
        return items;
    }

    @Override protected String name() { return "__text_list__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() { return properties(); }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("id", T.string());
        props.put("title", T.string());
        props.put("items", T.dynamic());
        props.put("ordered", T.bool());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("children", T.dynamic());
        return props;
    }
}
