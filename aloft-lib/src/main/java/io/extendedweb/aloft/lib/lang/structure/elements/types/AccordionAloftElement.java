package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class AccordionAloftElement extends AloftElement {
    public AccordionAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement details = createElement("details");
        if (var("open") instanceof Boolean b && b) details.addAttribute("open", "open");
        applyStyle("root", AccordionAloftElement.class, details, theme);
        applyIdPropIfPresent(details);
        HtmlElement summary = createElement("summary");
        applyStyle("summary", AccordionAloftElement.class, summary, theme);
        String title = var("title") != null ? String.valueOf((Object) var("title")) : (var("header") != null ? String.valueOf((Object) var("header")) : "Details");
        summary.addChild(new Content(title));
        details.addChild(summary);
        HtmlElement body = createElement("div");
        applyStyle("body", AccordionAloftElement.class, body, theme);
        if (var("text") != null) body.addChild(new Content(String.valueOf((Object) var("text"))));
        addChildPropIfPresent(body, "child", theme, mapper);
        addAll(body, theme, mapper);
        details.addChild(body);
        return details;
    }
    @Override protected String name() { return "__accordion__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string()); p.put("header", T.string()); p.put("text", T.string());
        p.put("open", T.bool()); p.put("child", T.child()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
