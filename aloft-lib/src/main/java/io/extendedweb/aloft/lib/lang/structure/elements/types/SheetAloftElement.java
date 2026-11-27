package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class SheetAloftElement extends AloftElement {
    public SheetAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement sheet = createElement("aside");
        sheet.addAttribute("role", "dialog");
        boolean open = var("open") instanceof Boolean b && b;
        if (!open) addSubclass("closed");
        applyVariantProps("side");
        applyStyle("root", SheetAloftElement.class, sheet, theme);
        applyIdPropIfPresent(sheet);
        HtmlElement handle = createElement("div"); applyStyle("handle", SheetAloftElement.class, handle, theme);
        sheet.addChild(handle);
        if (var("title") != null && !String.valueOf((Object) var("title")).isBlank()) {
            HtmlElement h = createElement("h3"); applyStyle("title", SheetAloftElement.class, h, theme);
            h.addChild(new Content(String.valueOf((Object) var("title")))); sheet.addChild(h);
        }
        addChildPropIfPresent(sheet, "child", theme, mapper);
        addAll(sheet, theme, mapper);
        return sheet;
    }
    @Override protected String name() { return "__sheet__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string()); p.put("side", T.string()); p.put("open", T.bool());
        p.put("child", T.child()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
