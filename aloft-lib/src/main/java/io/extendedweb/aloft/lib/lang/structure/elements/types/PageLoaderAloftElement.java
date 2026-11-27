package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class PageLoaderAloftElement extends AloftElement {

    public PageLoaderAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        if (!flag("inline")) {
            applyStyle("root", PageLoaderAloftElement.class, root, theme);
        }
        applyIdPropIfPresent(root);
        root.addAttribute("role", "status", true);
        root.addAttribute("aria-busy", "true", true);
        if (flag("hidden")) {
            root.addAttribute("hidden", "hidden", true);
            root.addStyle("display", "none");
        }

        HtmlElement spinner = createElement("span");
        applyVariantProps("variant", "size");
        applyStyle("spinner", PageLoaderAloftElement.class, spinner, theme);
        spinner.addAttribute("aria-hidden", "true", true);
        root.addChild("spinner", spinner);

        Object textVal = var("text");
        if (textVal != null && !String.valueOf(textVal).isBlank()) {
            HtmlElement label = createElement("span");
            label.addChild(new Content(String.valueOf(textVal)));
            root.addChild("text", label);
        }

        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.SHOW, AloftElementActions.HIDE, AloftElementActions.TOGGLE};
    }

    @Override protected String name() { return "__page_loader__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() { return properties(); }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("id", T.string());
        props.put("text", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("hidden", T.bool());
        props.put("inline", T.bool());
        return props;
    }
}
