package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class CardAloftElement extends AloftElement {

    public CardAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        Object borderedVal = var("bordered");
        if (borderedVal == null || (borderedVal instanceof Boolean b && b)) {
            addSubclass("border");
        }
        applyVariantProps("variant", "size");
        applyStyle("root", CardAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        HtmlElement body = createElement("div");
        applyStyle("body", CardAloftElement.class, body, theme);

        Object badgeVal = var("badge");
        if (badgeVal != null && !String.valueOf(badgeVal).isBlank()) {
            BadgeAloftElement badgeEl = new BadgeAloftElement();
            badgeEl.getProperties();
            badgeEl.resetProperties(buildBadgeMap(String.valueOf(badgeVal), var("badgeVariant")));
            body.addChild(badgeEl.html(theme, mapper));
        }

        Object titleVal = var("title");
        if (titleVal != null && !String.valueOf(titleVal).isBlank()) {
            HtmlElement title = createElement("h3");
            applyStyle("title", CardAloftElement.class, title, theme);
            title.addChild(new Content(String.valueOf(titleVal)));
            body.addChild(title);
        }

        Object textVal = var("text");
        if (textVal != null && !String.valueOf(textVal).isBlank()) {
            HtmlElement desc = createElement("p");
            applyStyle("text", CardAloftElement.class, desc, theme);
            desc.addChild(new Content(String.valueOf(textVal)));
            body.addChild(desc);
        }

        addChildPropIfPresent(body, "child", theme, mapper);
        addAll(body, theme, mapper);

        if (vars != null && vars.get("actions") != null && var("actions") != null) {
            HtmlElement actions = createElement("div");
            applyStyle("actions", CardAloftElement.class, actions, theme);
            addChildPropIfPresent(actions, "actions", theme, mapper);
            body.addChild(actions);
        }

        root.addChild(body);
        return root;
    }

    private static java.util.HashMap<String, Object> buildBadgeMap(String text, Object variant) {
        java.util.HashMap<String, Object> map = new java.util.HashMap<>();
        map.put("text", text);
        map.put("variant", variant != null ? "soft " + variant : "soft primary");
        return map;
    }

    @Override
    protected String name() { return "__card__"; }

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
        props.put("title", T.string());
        props.put("text", T.string());
        props.put("badge", T.string());
        props.put("badgeVariant", T.string());
        props.put("bordered", T.bool());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("actions", T.child());
        props.put("id", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }

}
