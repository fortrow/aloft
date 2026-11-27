package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class LinkAloftElement extends AloftElement {

    public LinkAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("a");
        Object hrefVal = var("href");
        String hrefStr = hrefVal != null ? String.valueOf(hrefVal).trim() : "#";
        root.addAttribute("href", hrefStr);
        Object targetVal = var("target");
        String targetStr = targetVal != null ? String.valueOf(targetVal).trim() : "";
        if (!targetStr.isBlank()) {
            root.addAttribute("target", targetStr);
            if ("_blank".equals(targetStr)) {
                root.addAttribute("rel", "noopener noreferrer");
            }
        }
        if (flag("reload")) {
            root.addAttribute("data-aloft-reload", "true");
        } else if (hrefStr.startsWith("/") && !hrefStr.startsWith("//") && !"_blank".equals(targetStr)) {
            root.addAttribute("data-aloft-link", "true");
        }
        applyVariantProps("variant", "size");
        applyStyle("root", LinkAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        Object textVal = var("text");
        if (textVal != null) {
            root.addChild(new Content(String.valueOf(textVal)));
        }
        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        applyListeners("link", root);
        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.CLICK, AloftElementActions.FOCUS, AloftElementActions.BLUR};
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[]{AloftElementListeners.ON_CLICK, AloftElementListeners.ON_FOCUS, AloftElementListeners.ON_BLUR};
    }

    @Override
    protected String name() { return "__link__"; }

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
        props.put("text", T.string(), true);
        props.put("href", T.string(), true);
        props.put("target", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("id", T.string());
        props.put("reload", T.bool());
        props.put("child", T.child());
        return props;
    }

}
