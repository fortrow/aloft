package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/** Radix HoverCard rich preview popover composite. */
public class HoverCardAloftElement extends AloftElement {
    public HoverCardAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("span");
        applyStyle("root", HoverCardAloftElement.class, wrap, theme);
        applyIdPropIfPresent(wrap);

        HtmlElement trigger = createElement("span");
        applyStyle("trigger", HoverCardAloftElement.class, trigger, theme);
        Object trigTxt = var("triggerText") != null ? var("triggerText") : (var("trigger") != null ? var("trigger") : var("label"));
        trigger.addChild(new Content(trigTxt != null ? String.valueOf(trigTxt) : "@aloft"));
        wrap.addChild(trigger);

        HtmlElement card = createElement("div");
        applyStyle("card", HoverCardAloftElement.class, card, theme);
        Object title = var("title");
        if (title != null && !String.valueOf(title).isBlank()) {
            HtmlElement h = createElement("strong"); applyStyle("title", HoverCardAloftElement.class, h, theme);
            h.addChild(new Content(String.valueOf(title))); card.addChild(h);
        }
        Object text = var("text");
        if (text != null && !String.valueOf(text).isBlank()) {
            HtmlElement p = createElement("p"); applyStyle("text", HoverCardAloftElement.class, p, theme);
            p.addChild(new Content(String.valueOf(text))); card.addChild(p);
        }
        addAll(card, theme, mapper);
        wrap.addChild(card);
        return wrap;
    }
    @Override protected String name() { return "__hover_card__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("triggerText", T.string()); p.put("trigger", T.string()); p.put("label", T.string()); p.put("title", T.string());
        p.put("text", T.string()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
