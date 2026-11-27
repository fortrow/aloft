package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/** Radix Toast / OS floating notification composite with semantic accent, action button, and dismiss. */
public class ToastAloftElement extends AloftElement {
    public ToastAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement toast = createElement("div");
        toast.addAttribute("role", "status"); toast.addAttribute("aria-live", "polite");
        if (var("open") instanceof Boolean b && !b) addSubclass("closed");
        applyVariantProps("variant");
        applyStyle("root", ToastAloftElement.class, toast, theme);
        applyIdPropIfPresent(toast);

        HtmlElement body = createElement("div");
        applyStyle("body", ToastAloftElement.class, body, theme);
        Object title = var("title");
        if (title != null && !String.valueOf(title).isBlank()) {
            HtmlElement h = createElement("strong"); applyStyle("title", ToastAloftElement.class, h, theme);
            h.addChild(new Content(String.valueOf(title))); body.addChild(h);
        }
        Object text = var("text");
        if (text != null && !String.valueOf(text).isBlank()) {
            HtmlElement p = createElement("span"); applyStyle("text", ToastAloftElement.class, p, theme);
            p.addChild(new Content(String.valueOf(text))); body.addChild(p);
        }
        toast.addChild(body);

        HtmlElement actions = createElement("div");
        applyStyle("actions", ToastAloftElement.class, actions, theme);
        Object actionText = var("actionText");
        if (actionText != null && !String.valueOf(actionText).isBlank()) {
            HtmlElement act = createElement("button");
            act.addAttribute("type", "button");
            applyStyle("action", ToastAloftElement.class, act, theme);
            act.addChild(new Content(String.valueOf(actionText)));
            actions.addChild(act);
        }
        HtmlElement close = createElement("button");
        close.addAttribute("type", "button"); close.addAttribute("data-aloft-action", "close-tip"); close.addAttribute("aria-label", "Close");
        applyStyle("close", ToastAloftElement.class, close, theme);
        close.addChild(new Content("×"));
        actions.addChild(close);
        toast.addChild(actions);
        return toast;
    }
    @Override protected String name() { return "__toast__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string()); p.put("text", T.string()); p.put("variant", T.string());
        p.put("actionText", T.string()); p.put("open", T.bool()); p.put("onAction", T.string()); p.put("id", T.string());
        return p;
    }
}
