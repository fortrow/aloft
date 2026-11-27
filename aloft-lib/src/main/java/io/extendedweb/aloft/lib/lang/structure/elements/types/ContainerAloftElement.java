package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class ContainerAloftElement extends AloftElement {

    public ContainerAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyVariantProps("variant", "size");
        applyStyle("root", ContainerAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        return root;
    }

    @Override
    protected String name() { return "__container__"; }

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
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("id", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }

}
