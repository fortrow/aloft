package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Collection;

/** WinUI 3 AutoSuggestBox / macOS SearchField composite with live filtered suggestions and shortcut badge. */
public class AutoSuggestBoxAloftElement extends AloftElement {
    public AutoSuggestBoxAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("root", AutoSuggestBoxAloftElement.class, wrap, theme);

        Object lbl = var("label");
        if (lbl != null && !String.valueOf(lbl).isBlank()) {
            HtmlElement l = createElement("label");
            applyStyle("label", AutoSuggestBoxAloftElement.class, l, theme);
            l.addChild(new Content(String.valueOf(lbl)));
            wrap.addChild(l);
        }

        HtmlElement box = createElement("div");
        applyStyle("box", AutoSuggestBoxAloftElement.class, box, theme);

        HtmlElement inp = createElement("input");
        inp.addAttribute("type", "search");
        inp.addAttribute("data-aloft-autosuggest", "true");
        Object ph = var("placeholder");
        inp.addAttribute("placeholder", ph != null ? String.valueOf(ph) : "Search...");
        Object val = var("value");
        if (val != null) inp.addAttribute("value", String.valueOf(val));
        applyStyle("input", AutoSuggestBoxAloftElement.class, inp, theme);
        applyIdPropIfPresent(inp);
        box.addChild(inp);

        Object shortcut = var("shortcut");
        if (shortcut != null && !String.valueOf(shortcut).isBlank()) {
            HtmlElement kbd = createElement("kbd");
            applyStyle("kbd", AutoSuggestBoxAloftElement.class, kbd, theme);
            kbd.addChild(new Content(String.valueOf(shortcut)));
            box.addChild(kbd);
        }
        wrap.addChild(box);

        HtmlElement list = createElement("div");
        list.addAttribute("role", "listbox");
        applyStyle("panel", AutoSuggestBoxAloftElement.class, list, theme);
        Object sugg = var("suggestions");
        if (sugg instanceof Collection<?> col) {
            for (Object o : col) addOpt(list, String.valueOf(o), theme);
        } else if (sugg != null && !String.valueOf(sugg).isBlank()) {
            for (String s : String.valueOf(sugg).split(",")) if (!s.trim().isEmpty()) addOpt(list, s.trim(), theme);
        }
        wrap.addChild(list);
        return wrap;
    }
    private void addOpt(HtmlElement list, String text, AloftTheme theme) {
        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button"); btn.addAttribute("role", "option");
        btn.addAttribute("data-aloft-suggest-item", text);
        applyStyle("item", AutoSuggestBoxAloftElement.class, btn, theme);
        btn.addChild(new Content(text));
        list.addChild(btn);
    }
    @Override protected String name() { return "__auto_suggest_box__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("placeholder", T.string()); p.put("value", T.string());
        p.put("suggestions", T.dynamic()); p.put("shortcut", T.string()); p.put("onInput", T.string()); p.put("id", T.string());
        return p;
    }
}
