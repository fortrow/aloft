package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class SectionAloftElement extends AloftElement {

    public SectionAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("section");
        applyVariantProps("variant", "size");
        applyStyle("root", SectionAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object titleVal = var("title");
        Object subtitleVal = var("subtitle");
        if (titleVal != null || subtitleVal != null) {
            HtmlElement header = createElement("div");
            applyStyle("header", SectionAloftElement.class, header, theme);
            if (titleVal != null && !String.valueOf(titleVal).isBlank()) {
                HtmlElement h2 = createElement("h2");
                applyStyle("title", SectionAloftElement.class, h2, theme);
                h2.addChild(new Content(String.valueOf(titleVal)));
                header.addChild(h2);
            }
            if (subtitleVal != null && !String.valueOf(subtitleVal).isBlank()) {
                HtmlElement sub = createElement("p");
                applyStyle("subtitle", SectionAloftElement.class, sub, theme);
                sub.addChild(new Content(String.valueOf(subtitleVal)));
                header.addChild(sub);
            }
            root.addChild(header);
        }

        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        return root;
    }

    @Override
    protected String name() { return "__section__"; }

    @Override
    protected boolean acceptsIterator() { return false; }

    @Override
    protected boolean acceptsBuilder() { return false; }

    @Override
    protected boolean requiresBuilder() { return false; }

    @Override
    protected boolean isExtensible() { return false; }

    @Override
    protected boolean acceptsChild() { return true; }

    @Override
    protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() {
        return properties();
    }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("id", T.string());
        props.put("title", T.string());
        props.put("subtitle", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }

}
