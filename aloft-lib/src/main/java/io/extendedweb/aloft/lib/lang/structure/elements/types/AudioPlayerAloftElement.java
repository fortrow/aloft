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

public class AudioPlayerAloftElement extends AloftElement {

    public AudioPlayerAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyVariantProps("variant");
        applyStyle("root", AudioPlayerAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object titleVal = var("title");
        if (titleVal != null && !String.valueOf(titleVal).isBlank()) {
            HtmlElement titleEl = createElement("div");
            applyStyle("time", AudioPlayerAloftElement.class, titleEl, theme);
            titleEl.addChild(new Content(String.valueOf(titleVal)));
            root.addChild("title", titleEl);
        }

        HtmlElement controls = createElement("div");
        applyStyle("controls", AudioPlayerAloftElement.class, controls, theme);

        HtmlElement audio = createElement("audio");
        applyStyle("audio", AudioPlayerAloftElement.class, audio, theme);

        Object srcVal = var("src");
        Object typeVal = var("type");
        if (srcVal != null && !String.valueOf(srcVal).isBlank()) {
            String src = String.valueOf(srcVal);
            if (typeVal != null && !String.valueOf(typeVal).isBlank()) {
                HtmlElement source = createElement("source");
                source.addAttribute("src", src, true);
                source.addAttribute("type", String.valueOf(typeVal), true);
                audio.addChild(source);
            } else {
                audio.addAttribute("src", src, true);
            }
        }
        if (flag("autoplay")) audio.addAttribute("autoplay", "autoplay", true);
        if (flag("loop")) audio.addAttribute("loop", "loop", true);
        if (flag("muted")) audio.addAttribute("muted", "muted", true);
        Object preloadVal = var("preload");
        if (preloadVal != null && !String.valueOf(preloadVal).isBlank()) {
            audio.addAttribute("preload", String.valueOf(preloadVal), true);
        }

        controls.addChild("audio", audio);
        root.addChild("controls", controls);
        applyListeners("audio", root);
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

    @Override protected String name() { return "__audio_player__"; }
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
        props.put("title", T.string());
        props.put("type", T.string());
        props.put("autoplay", T.bool());
        props.put("loop", T.bool());
        props.put("muted", T.bool());
        props.put("preload", T.string());
        props.put("variant", T.string());
        return props;
    }
}
