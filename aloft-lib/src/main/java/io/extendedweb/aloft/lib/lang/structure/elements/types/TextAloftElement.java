package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class TextAloftElement extends AloftElement {

    public TextAloftElement() { super(); init(); }

    public void setText(String text) {
        this.vars.replace("text", text);
    }

    public void addSpan(TextAloftElement element) {
        addChild(element);
    }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        boolean inline = flag("inline");
        HtmlElement root = createElement(inline ? "span" : "p", this.uniqueId, this.getName());
        applyVariantProps("variant", "size", "weight", "align");
        Object textVal = var("text");
        if (textVal != null) {
            root.addChild(new Content(String.valueOf(textVal)));
        }
        this.addAll(root, theme, mapper);
        this.applyStyle(inline ? "span" : "root", TextAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        Object bindVal = var("bind");
        if (bindVal != null && !String.valueOf(bindVal).isBlank()) {
            root.addAttribute("data-aloft-bind", String.valueOf(bindVal), true);
        }
        this.applyListeners("text", root);
        return root;
    }

    @Override
    protected String name() { return "__text__"; }

    @Override
    protected boolean acceptsIterator() { return false; }

    @Override
    protected boolean acceptsBuilder() { return false; }

    @Override
    protected boolean requiresBuilder() { return false; }

    @Override
    protected boolean isExtensible() { return false; }

    @Override
    protected boolean acceptsChild() { return true; }

    @Override
    protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() {
        return properties();
    }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("text", T.string(), true);
        props.put("inline", T.bool());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("weight", T.string());
        props.put("align", T.string());
        props.put("id", T.string());
        props.put("bind", T.string());
        props.put("style", T.style());
        return props;
    }

}
