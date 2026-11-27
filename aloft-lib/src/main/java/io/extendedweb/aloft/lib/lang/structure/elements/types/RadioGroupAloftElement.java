package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

public class RadioGroupAloftElement extends AloftElement {
    public RadioGroupAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        root.addAttribute("role", "radiogroup");
        applyStyle("root", RadioGroupAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        String nameAttr = var("name") != null ? String.valueOf((Object) var("name")) : "aloft_radio";
        String selected = var("value") != null ? String.valueOf((Object) var("value")) : "";
        Object opts = var("options");
        if (opts instanceof Collection<?> col) {
            for (Object o : col) addOpt(root, nameAttr, String.valueOf(o), selected, theme);
        } else if (opts != null && !String.valueOf(opts).isBlank()) {
            for (String s : String.valueOf(opts).split(",")) {
                if (!s.trim().isEmpty()) addOpt(root, nameAttr, s.trim(), selected, theme);
            }
        }
        return root;
    }
    private void addOpt(HtmlElement root, String nameAttr, String label, String selected, AloftTheme theme) {
        HtmlElement wrap = createElement("label");
        applyStyle("item", RadioGroupAloftElement.class, wrap, theme);
        HtmlElement inp = createElement("input");
        inp.addAttribute("type", "radio"); inp.addAttribute("name", nameAttr); inp.addAttribute("value", label);
        if (label.equals(selected)) inp.addAttribute("checked", "checked");
        applyStyle("input", RadioGroupAloftElement.class, inp, theme);
        HtmlElement span = createElement("span"); span.addChild(new Content(label));
        wrap.addChild(inp); wrap.addChild(span);
        root.addChild(wrap);
    }
    @Override protected String name() { return "__radio_group__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("name", T.string()); p.put("options", T.dynamic()); p.put("value", T.string()); p.put("onChange", T.string()); p.put("id", T.string());
        return p;
    }
}
