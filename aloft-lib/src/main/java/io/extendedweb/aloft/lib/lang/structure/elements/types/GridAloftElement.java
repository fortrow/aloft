package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class GridAloftElement extends AloftElement {

    public GridAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        Object colsVal = var("columns");
        if (colsVal != null && !String.valueOf(colsVal).isBlank()) {
            addSubclass("cols-" + String.valueOf(colsVal).trim());
        } else {
            addSubclass("cols-3");
        }
        Object gapVal = var("gap");
        if (gapVal != null && !String.valueOf(gapVal).isBlank()) {
            addSubclass("gap-" + String.valueOf(gapVal).trim());
        } else {
            addSubclass("gap-md");
        }
        applyVariantProps("variant");
        applyStyle("root", GridAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        return root;
    }

    @Override
    protected String name() { return "__grid__"; }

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
        props.put("columns", T.string());
        props.put("gap", T.string());
        props.put("variant", T.string());
        props.put("id", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }

}
