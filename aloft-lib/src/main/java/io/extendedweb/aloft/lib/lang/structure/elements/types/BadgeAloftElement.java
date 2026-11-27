package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class BadgeAloftElement extends AloftElement {

    public BadgeAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("span");
        applyVariantProps("variant", "size");
        applyStyle("root", BadgeAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        Object bindVal = var("bind");
        if (bindVal != null && !String.valueOf(bindVal).isBlank()) {
            root.addAttribute("data-aloft-bind", String.valueOf(bindVal), true);
        }
        Object textVal = var("text");
        if (textVal != null) {
            root.addChild(new Content(String.valueOf(textVal)));
        }
        return root;
    }

    @Override
    protected String name() { return "__badge__"; }

    @Override
    protected boolean acceptsIterator() { return false; }

    @Override
    protected boolean acceptsBuilder() { return false; }

    @Override
    protected boolean requiresBuilder() { return false; }

    @Override
    protected boolean isExtensible() { return false; }

    @Override
    protected boolean acceptsChild() { return false; }

    @Override
    protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() {
        return properties();
    }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("text", T.string(), true);
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("id", T.string());
        props.put("bind", T.string());
        return props;
    }

}
