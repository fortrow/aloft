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

public class ImageAloftElement extends AloftElement {

    public ImageAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        Object captionVal = var("caption");
        boolean hasCaption = captionVal != null && !String.valueOf(captionVal).isBlank();
        HtmlElement root = createElement(hasCaption ? "figure" : "div");

        Object variantVal = var("variant");
        String variantStr = variantVal != null ? String.valueOf(variantVal).trim().toLowerCase() : "";
        boolean isAvatar = variantStr.contains("avatar");

        applyVariantProps("variant");
        applyStyle(isAvatar ? "avatar" : "root", ImageAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        HtmlElement img = createElement("img");
        applyStyle("img", ImageAloftElement.class, img, theme);

        Object srcVal = var("src");
        if (srcVal != null && !String.valueOf(srcVal).isBlank()) {
            img.addAttribute("src", String.valueOf(srcVal), true);
        }
        Object altVal = var("alt");
        img.addAttribute("alt", altVal != null ? String.valueOf(altVal) : "", true);

        Object widthVal = var("width");
        if (widthVal != null && !String.valueOf(widthVal).isBlank()) {
            img.addAttribute("width", String.valueOf(widthVal), true);
        }
        Object heightVal = var("height");
        if (heightVal != null && !String.valueOf(heightVal).isBlank()) {
            img.addAttribute("height", String.valueOf(heightVal), true);
        }
        Object loadingVal = var("loading");
        if (loadingVal != null && !String.valueOf(loadingVal).isBlank()) {
            img.addAttribute("loading", String.valueOf(loadingVal), true);
        }

        root.addChild("img", img);

        if (hasCaption) {
            HtmlElement cap = createElement("figcaption");
            cap.addChild(new Content(String.valueOf(captionVal)));
            root.addChild("caption", cap);
        }

        applyListeners("img", root);
        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.SHOW, AloftElementActions.HIDE, AloftElementActions.CLICK};
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[]{AloftElementListeners.ON_LOAD, AloftElementListeners.ON_ERROR, AloftElementListeners.ON_CLICK};
    }

    @Override protected String name() { return "__image__"; }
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
        props.put("src", T.string());
        props.put("alt", T.string());
        props.put("width", T.dynamic());
        props.put("height", T.dynamic());
        props.put("variant", T.string());
        props.put("loading", T.string());
        props.put("caption", T.string());
        return props;
    }
}
