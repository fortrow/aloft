package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class StatAloftElement extends AloftElement {

    public StatAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyStyle("root", StatAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object labelVal = var("label");
        if (labelVal != null && !String.valueOf(labelVal).isBlank()) {
            HtmlElement title = createElement("div");
            applyStyle("label", StatAloftElement.class, title, theme);
            title.addChild(new Content(String.valueOf(labelVal)));
            root.addChild(title);
        }

        Object valueVal = var("value");
        if (valueVal != null && !String.valueOf(valueVal).isBlank()) {
            HtmlElement val = createElement("div");
            applyVariantProps("variant");
            applyStyle("value", StatAloftElement.class, val, theme);
            val.addChild(new Content(String.valueOf(valueVal)));
            root.addChild(val);
        }

        Object descVal = var("description");
        if (descVal != null && !String.valueOf(descVal).isBlank()) {
            HtmlElement desc = createElement("div");
            applyStyle("description", StatAloftElement.class, desc, theme);
            desc.addChild(new Content(String.valueOf(descVal)));
            root.addChild(desc);
        }

        return root;
    }

    @Override
    protected String name() { return "__stat__"; }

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
        props.put("label", T.string(), true);
        props.put("value", T.string(), true);
        props.put("description", T.string());
        props.put("variant", T.string());
        props.put("id", T.string());
        return props;
    }

}
