package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.ModuleElement;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftBuilder;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class AlertAloftElement extends AloftElement {

    public AlertAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        // Legacy dialog builder mode if builder was explicitly populated
        if (builder != null && builder.get("title") != null) {
            ModuleElement m = theme.getStyleModule().get(this.getClass());
            HtmlElement root = createElement("dialog", m.fromKey("root"));
            HtmlElement dialog = createElement("div", m.fromKey("dialog"));
            root.addChild(dialog);
            HtmlElement content = createElement("div", m.fromKey("content"));
            dialog.addChild(content);
            HtmlElement header = createElement("div", m.fromKey("header"));
            header.addChild(builder.get("title").html(theme, mapper));
            content.addChild(header);
            applyIdPropIfPresent(root);
            return root;
        }

        // Standard inline banner alert styled via StyleModule ("banner")
        HtmlElement banner = createElement("div");
        applyVariantProps("variant");
        applyStyle("banner", AlertAloftElement.class, banner, theme);
        applyIdPropIfPresent(banner);

        Object bindVal = var("bind");
        if (bindVal != null && !String.valueOf(bindVal).isBlank()) {
            banner.addAttribute("data-aloft-bind", String.valueOf(bindVal), true);
        }
        if (flag("hidden")) {
            banner.addStyle("display", "none");
        }

        Object titleVal = var("title");
        Object msgVal = var("text") != null ? var("text") : var("message");
        if (titleVal != null && !String.valueOf(titleVal).isBlank()) {
            HtmlElement strong = createElement("strong");
            strong.addChild(new Content(String.valueOf(titleVal)));
            banner.addChild(strong);
        }
        if (msgVal != null && !String.valueOf(msgVal).isBlank()) {
            HtmlElement span = createElement("span");
            span.addChild(new Content(String.valueOf(msgVal)));
            banner.addChild(span);
        }
        addChildPropIfPresent(banner, "child", theme, mapper);
        addAll(banner, theme, mapper);
        return banner;
    }

    @Override
    protected void registerBuilder(AloftBuilder builder) {
        builder.addRequirement("title", TextAloftElement.class, "text");
        builder.addRequirement("body", TextAloftElement.class, "text");
        builder.addArrayRequirement("actions", ButtonAloftElement.class);
    }

    @Override protected String name() { return "__alert__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return true; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return true; }
    @Override protected boolean acceptsChild() { return true; }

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
        props.put("text", T.string());
        props.put("message", T.string());
        props.put("variant", T.string());
        props.put("bind", T.string());
        props.put("hidden", T.bool());
        props.put("child", T.child());
        return props;
    }
}
