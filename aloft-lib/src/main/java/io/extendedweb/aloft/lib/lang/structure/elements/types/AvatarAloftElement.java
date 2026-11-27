package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class AvatarAloftElement extends AloftElement {
    public AvatarAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("span");
        applyStyle("root", AvatarAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        String src = var("src") != null ? String.valueOf((Object) var("src")) : "";
        String name = var("name") != null ? String.valueOf((Object) var("name")) : (var("fallback") != null ? String.valueOf((Object) var("fallback")) : "A");
        if (!src.isBlank()) {
            HtmlElement img = createElement("img");
            img.addAttribute("src", src); img.addAttribute("alt", name);
            applyStyle("img", AvatarAloftElement.class, img, theme);
            root.addChild(img);
        } else {
            root.addChild(new Content(initials(name)));
        }
        return root;
    }
    private static String initials(String name) {
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) return "A";
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }
    @Override protected String name() { return "__avatar__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("src", T.string()); p.put("name", T.string()); p.put("fallback", T.string()); p.put("size", T.string()); p.put("id", T.string());
        return p;
    }
}
