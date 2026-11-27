package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class CodeLineAloftElement extends AloftElement {

    public CodeLineAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement pre = createElement("pre");
        Object prefixVal = var("prefix");
        if (prefixVal != null && !String.valueOf(prefixVal).isBlank()) {
            pre.addAttribute("data-prefix", String.valueOf(prefixVal));
        }
        applyVariantProps("variant");
        applyStyle("pre", CodeLineAloftElement.class, pre, theme);
        applyIdPropIfPresent(pre);

        HtmlElement code = createElement("code");
        applyStyle("code", CodeLineAloftElement.class, code, theme);
        Object textVal = var("text");
        if (textVal != null) {
            code.addChild(new Content(String.valueOf(textVal)));
        }
        pre.addChild(code);
        return pre;
    }

    @Override
    protected String name() { return "__code_line__"; }

    @Override
    protected boolean acceptsIterator() { return false; }

    @Override
    protected boolean acceptsBuilder() { return false; }

    @Override
    protected boolean requiresBuilder() { return false; }

    @Override
    protected boolean isExtensible() { return false; }

    @Override
    protected boolean acceptsChild() { return false; }

    @Override
    protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() {
        return properties();
    }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("text", T.string(), true);
        props.put("prefix", T.string());
        props.put("variant", T.string());
        props.put("id", T.string());
        return props;
    }

}
