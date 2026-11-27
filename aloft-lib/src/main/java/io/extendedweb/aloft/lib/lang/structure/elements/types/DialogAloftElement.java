package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class DialogAloftElement extends AloftElement {
    public DialogAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement backdrop = createElement("div");
        backdrop.addAttribute("role", "dialog"); backdrop.addAttribute("aria-modal", "true");
        boolean open = var("open") instanceof Boolean b && b;
        if (!open) addSubclass("closed");
        applyStyle("backdrop", DialogAloftElement.class, backdrop, theme);
        applyIdPropIfPresent(backdrop);

        HtmlElement box = createElement("div");
        applyStyle("root", DialogAloftElement.class, box, theme);
        if (var("title") != null && !String.valueOf((Object) var("title")).isBlank()) {
            HtmlElement h = createElement("h3"); applyStyle("title", DialogAloftElement.class, h, theme);
            h.addChild(new Content(String.valueOf((Object) var("title")))); box.addChild(h);
        }
        if (var("text") != null && !String.valueOf((Object) var("text")).isBlank()) {
            HtmlElement p = createElement("p"); applyStyle("text", DialogAloftElement.class, p, theme);
            p.addChild(new Content(String.valueOf((Object) var("text")))); box.addChild(p);
        }
        addChildPropIfPresent(box, "child", theme, mapper);
        addAll(box, theme, mapper);
        backdrop.addChild(box);
        return backdrop;
    }
    @Override protected String name() { return "__dialog__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string()); p.put("text", T.string()); p.put("open", T.bool());
        p.put("child", T.child()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
