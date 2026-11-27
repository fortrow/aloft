package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class NavBarAloftElement extends AloftElement {

    public NavBarAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("header");
        if (flag("sticky")) {
            addSubclass("sticky");
        }
        applyVariantProps("variant");
        applyStyle("root", NavBarAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object brandVal = var("brand");
        boolean hasStartSlot = vars != null && vars.get("start") != null && var("start") != null;
        boolean hasBadgeSlot = vars != null && vars.get("badge") != null && var("badge") != null;
        if (brandVal != null || hasStartSlot || hasBadgeSlot) {
            HtmlElement start = createElement("div");
            applyStyle("start", NavBarAloftElement.class, start, theme);
            if (brandVal != null && !String.valueOf(brandVal).isBlank()) {
                Object brandHref = var("brandHref");
                String bHref = brandHref != null ? String.valueOf(brandHref).trim() : "/";
                HtmlElement brandLink = createElement("a");
                brandLink.addAttribute("href", bHref);
                if (bHref.startsWith("/") && !bHref.startsWith("//")) {
                    brandLink.addAttribute("data-aloft-link", "true");
                }
                applyStyle("brand", NavBarAloftElement.class, brandLink, theme);
                brandLink.addChild(new Content(String.valueOf(brandVal)));
                start.addChild(brandLink);
            }
            addChildPropIfPresent(start, "badge", theme, mapper);
            addChildPropIfPresent(start, "start", theme, mapper);
            root.addChild(start);
        }

        if (vars != null && vars.get("center") != null && var("center") != null) {
            HtmlElement center = createElement("div");
            applyStyle("center", NavBarAloftElement.class, center, theme);
            addChildPropIfPresent(center, "center", theme, mapper);
            root.addChild(center);
        }

        if (vars != null && vars.get("end") != null && var("end") != null) {
            HtmlElement end = createElement("div");
            applyStyle("end", NavBarAloftElement.class, end, theme);
            addChildPropIfPresent(end, "end", theme, mapper);
            root.addChild(end);
        }

        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        return root;
    }

    @Override
    protected String name() { return "__navbar__"; }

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
        props.put("brand", T.string());
        props.put("brandHref", T.string());
        props.put("sticky", T.bool());
        props.put("variant", T.string());
        props.put("badge", T.child());
        props.put("start", T.child());
        props.put("center", T.child());
        props.put("end", T.child());
        props.put("id", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }

}
