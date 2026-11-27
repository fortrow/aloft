package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class HeroAloftElement extends AloftElement {

    public HeroAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("section");
        applyVariantProps("variant");
        applyStyle("root", HeroAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        HtmlElement content = createElement("div");
        if (flag("split")) {
            addSubclass("split");
        }
        applyStyle("content", HeroAloftElement.class, content, theme);

        boolean hasLead = vars != null && vars.get("lead") != null && var("lead") != null;
        boolean hasAside = vars != null && vars.get("aside") != null && var("aside") != null;
        if (hasLead) {
            HtmlElement lead = createElement("div");
            applyStyle("lead", HeroAloftElement.class, lead, theme);
            addChildPropIfPresent(lead, "lead", theme, mapper);
            content.addChild(lead);
        }
        if (hasAside) {
            HtmlElement aside = createElement("div");
            applyStyle("aside", HeroAloftElement.class, aside, theme);
            addChildPropIfPresent(aside, "aside", theme, mapper);
            content.addChild(aside);
        }

        addChildPropIfPresent(content, "child", theme, mapper);
        addAll(content, theme, mapper);
        root.addChild(content);
        return root;
    }

    @Override
    protected String name() { return "__hero__"; }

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
        props.put("split", T.bool());
        props.put("variant", T.string());
        props.put("lead", T.child());
        props.put("aside", T.child());
        props.put("id", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }

}
