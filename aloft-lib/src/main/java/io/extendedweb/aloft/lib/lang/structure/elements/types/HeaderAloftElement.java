package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.structure.elements.base.styles.AloftHeaderInstance;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class HeaderAloftElement extends AloftElement {

    public HeaderAloftElement() { super(); init(); }

    public HeaderAloftElement(String text) {
        super();
        init();
        vars.replace("text", text);
    }

    public HeaderAloftElement(String text, String constant) {
        super();
        init();
        vars.replace("text", text);
        vars.replace("constant", new AloftHeaderInstance());
    }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        Object levelVal = var("level");
        Object tagVal = var("tag");
        String tag = "h1";
        if (levelVal != null && !String.valueOf(levelVal).isBlank()) {
            String lvl = String.valueOf(levelVal).trim().toLowerCase();
            tag = lvl.startsWith("h") ? lvl : "h" + lvl;
        } else if (tagVal != null && !String.valueOf(tagVal).isBlank()) {
            tag = String.valueOf(tagVal).trim().toLowerCase();
        }
        HtmlElement root = createElement(tag, this.uniqueId, this.getName());
        addSubclass(tag);
        applyVariantProps("variant", "size", "align");
        Object textVal = var("text");
        if (textVal != null) {
            root.addChild(new Content(String.valueOf(textVal)));
        }
        this.addAll(root, theme, mapper);
        this.applyStyle("root", HeaderAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        this.applyListeners("text", root);
        return root;
    }

    @Override
    protected String name() { return "__header__"; }

    @Override
    protected boolean acceptsIterator() { return false; }

    @Override
    protected boolean acceptsBuilder() { return false; }

    @Override
    protected boolean requiresBuilder() { return false; }

    @Override
    protected boolean isExtensible() { return true; }

    @Override
    protected boolean acceptsChild() { return true; }

    @Override
    protected void setupProperties(AloftObjectProperties vars) {
        vars.replace("tag", "h1");
    }

    @Override
    public AloftObjectProperties getProperties() {
        return properties();
    }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("text", T.string(), true);
        props.put("level", T.string());
        props.put("tag", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("align", T.string());
        props.put("id", T.string());
        props.put("style", T.style());
        return props;
    }

}
