package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class FooterAloftElement extends AloftElement {

    public FooterAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("footer");
        if (flag("centered")) {
            addSubclass("centered");
        }
        applyVariantProps("variant");
        applyStyle("root", FooterAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object textVal = var("text");
        Object subtextVal = var("subtext");
        if (textVal != null || subtextVal != null) {
            HtmlElement content = createElement("div");
            applyStyle("content", FooterAloftElement.class, content, theme);
            if (textVal != null && !String.valueOf(textVal).isBlank()) {
                HtmlElement primary = createElement("p");
                applyStyle("text", FooterAloftElement.class, primary, theme);
                primary.addChild(new Content(String.valueOf(textVal)));
                content.addChild(primary);
            }
            if (subtextVal != null && !String.valueOf(subtextVal).isBlank()) {
                HtmlElement secondary = createElement("p");
                applyStyle("subtext", FooterAloftElement.class, secondary, theme);
                secondary.addChild(new Content(String.valueOf(subtextVal)));
                content.addChild(secondary);
            }
            root.addChild(content);
        }

        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        return root;
    }

    @Override
    protected String name() { return "__footer__"; }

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
        props.put("text", T.string());
        props.put("subtext", T.string());
        props.put("centered", T.bool());
        props.put("variant", T.string());
        props.put("id", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }

}
