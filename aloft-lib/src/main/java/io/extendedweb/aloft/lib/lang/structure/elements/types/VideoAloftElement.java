package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class VideoAloftElement extends AloftElement {

    public VideoAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyVariantProps("variant");
        applyStyle("root", VideoAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        HtmlElement video = createElement("video");
        applyStyle("video", VideoAloftElement.class, video, theme);

        Object srcVal = var("src");
        Object typeVal = var("type");
        if (srcVal != null && !String.valueOf(srcVal).isBlank()) {
            String src = String.valueOf(srcVal);
            if (typeVal != null && !String.valueOf(typeVal).isBlank()) {
                HtmlElement source = createElement("source");
                source.addAttribute("src", src, true);
                source.addAttribute("type", String.valueOf(typeVal), true);
                video.addChild(source);
            } else {
                video.addAttribute("src", src, true);
            }
        }

        Object posterVal = var("poster");
        if (posterVal != null && !String.valueOf(posterVal).isBlank()) {
            video.addAttribute("poster", String.valueOf(posterVal), true);
        }
        Object widthVal = var("width");
        if (widthVal != null && !String.valueOf(widthVal).isBlank()) {
            video.addAttribute("width", String.valueOf(widthVal), true);
        }
        Object heightVal = var("height");
        if (heightVal != null && !String.valueOf(heightVal).isBlank()) {
            video.addAttribute("height", String.valueOf(heightVal), true);
        }
        if (flag("autoplay")) video.addAttribute("autoplay", "autoplay", true);
        if (flag("loop")) video.addAttribute("loop", "loop", true);
        if (flag("muted")) video.addAttribute("muted", "muted", true);
        if (flag("playsInline")) video.addAttribute("playsinline", "playsinline", true);

        Object preloadVal = var("preload");
        if (preloadVal != null && !String.valueOf(preloadVal).isBlank()) {
            video.addAttribute("preload", String.valueOf(preloadVal), true);
        }

        root.addChild("video", video);
        applyListeners("video", root);
        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.SHOW, AloftElementActions.HIDE};
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[]{AloftElementListeners.ON_LOAD, AloftElementListeners.ON_ERROR};
    }

    @Override protected String name() { return "__video__"; }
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
        props.put("poster", T.string());
        props.put("width", T.dynamic());
        props.put("height", T.dynamic());
        props.put("type", T.string());
        props.put("autoplay", T.bool());
        props.put("loop", T.bool());
        props.put("muted", T.bool());
        props.put("playsInline", T.bool());
        props.put("preload", T.string());
        props.put("variant", T.string());
        return props;
    }
}
