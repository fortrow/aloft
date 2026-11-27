package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class FrontAloftElement extends AloftElement {

    public FrontAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyVariantProps("variant");
        applyStyle("root", FrontAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        if (flag("hidden")) {
            root.addAttribute("hidden", "hidden", true);
            root.addStyle("display", "none");
        }

        if (flag("backdrop")) {
            HtmlElement overlay = createElement("div");
            applyStyle("overlay", FrontAloftElement.class, overlay, theme);
            root.addChild("overlay", overlay);
        }

        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.SHOW, AloftElementActions.HIDE, AloftElementActions.TOGGLE};
    }

    @Override protected String name() { return "__front__"; }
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
        props.put("variant", T.string());
        props.put("backdrop", T.bool());
        props.put("hidden", T.bool());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }
}
