package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.util.Map;

public class DataListAloftElement extends AloftElement {
    public DataListAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement dl = createElement("dl");
        applyStyle("root", DataListAloftElement.class, dl, theme);
        applyIdPropIfPresent(dl);
        Object items = var("items");
        if (items instanceof Map<?, ?> m) {
            for (Map.Entry<?, ?> e : m.entrySet()) addPair(dl, String.valueOf(e.getKey()), String.valueOf(e.getValue()), theme);
        } else if (items != null && !String.valueOf(items).isBlank()) {
            for (String entry : String.valueOf(items).split(",")) {
                int sep = entry.indexOf(':');
                if (sep > 0) addPair(dl, entry.substring(0, sep).trim(), entry.substring(sep + 1).trim(), theme);
            }
        }
        return dl;
    }
    private void addPair(HtmlElement dl, String k, String v, AloftTheme theme) {
        HtmlElement dt = createElement("dt"); applyStyle("key", DataListAloftElement.class, dt, theme); dt.addChild(new Content(k));
        HtmlElement dd = createElement("dd"); applyStyle("value", DataListAloftElement.class, dd, theme); dd.addChild(new Content(v));
        dl.addChild(dt); dl.addChild(dd);
    }
    @Override protected String name() { return "__data_list__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("items", T.dynamic()); p.put("id", T.string());
        return p;
    }
}
