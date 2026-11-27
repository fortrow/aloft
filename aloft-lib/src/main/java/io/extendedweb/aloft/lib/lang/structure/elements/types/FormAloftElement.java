package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/** SwiftUI Form / Apple Inset-Grouped Settings Section composite. */
public class FormAloftElement extends AloftElement {
    public FormAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement form = createElement("form");
        if (var("inset") instanceof Boolean b && b) addSubclass("inset");
        applyStyle("root", FormAloftElement.class, form, theme);
        applyIdPropIfPresent(form);
        Object title = var("title");
        if (title != null && !String.valueOf(title).isBlank()) {
            HtmlElement h = createElement("h4");
            applyStyle("title", FormAloftElement.class, h, theme);
            h.addChild(new Content(String.valueOf(title)));
            form.addChild(h);
        }
        Object desc = var("description");
        if (desc != null && !String.valueOf(desc).isBlank()) {
            HtmlElement p = createElement("p");
            applyStyle("description", FormAloftElement.class, p, theme);
            p.addChild(new Content(String.valueOf(desc)));
            form.addChild(p);
        }
        HtmlElement body = createElement("div");
        applyStyle("body", FormAloftElement.class, body, theme);
        addChildPropIfPresent(body, "child", theme, mapper);
        addAll(body, theme, mapper);
        form.addChild(body);
        return form;
    }
    @Override protected String name() { return "__form__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string()); p.put("description", T.string()); p.put("inset", T.bool());
        p.put("onSubmit", T.string()); p.put("child", T.child()); p.put("children", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
