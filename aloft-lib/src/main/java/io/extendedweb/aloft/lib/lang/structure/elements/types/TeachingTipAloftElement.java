package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/** WinUI 3 TeachingTip / Apple TipKit contextual onboarding callout composite. */
public class TeachingTipAloftElement extends AloftElement {
    public TeachingTipAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement tip = createElement("div");
        tip.addAttribute("role", "status");
        if (var("open") instanceof Boolean b && !b) addSubclass("closed");
        applyStyle("root", TeachingTipAloftElement.class, tip, theme);
        applyIdPropIfPresent(tip);

        HtmlElement head = createElement("div");
        applyStyle("header", TeachingTipAloftElement.class, head, theme);
        Object title = var("title");
        HtmlElement h = createElement("strong");
        applyStyle("title", TeachingTipAloftElement.class, h, theme);
        h.addChild(new Content(title != null ? String.valueOf(title) : "Tip"));
        head.addChild(h);

        HtmlElement close = createElement("button");
        close.addAttribute("type", "button"); close.addAttribute("data-aloft-action", "close-tip"); close.addAttribute("aria-label", "Dismiss");
        applyStyle("close", TeachingTipAloftElement.class, close, theme);
        close.addChild(new Content("×"));
        head.addChild(close);
        tip.addChild(head);

        Object text = var("text");
        if (text != null && !String.valueOf(text).isBlank()) {
            HtmlElement body = createElement("p");
            applyStyle("text", TeachingTipAloftElement.class, body, theme);
            body.addChild(new Content(String.valueOf(text)));
            tip.addChild(body);
        }

        Object actionText = var("actionText");
        if (actionText != null && !String.valueOf(actionText).isBlank()) {
            HtmlElement footer = createElement("div");
            applyStyle("actions", TeachingTipAloftElement.class, footer, theme);
            HtmlElement act = createElement("button");
            act.addAttribute("type", "button");
            applyStyle("action", TeachingTipAloftElement.class, act, theme);
            act.addChild(new Content(String.valueOf(actionText)));
            footer.addChild(act);
            tip.addChild(footer);
        }
        return tip;
    }
    @Override protected String name() { return "__teaching_tip__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string()); p.put("text", T.string()); p.put("actionText", T.string());
        p.put("open", T.bool()); p.put("onAction", T.string()); p.put("id", T.string());
        return p;
    }
}
