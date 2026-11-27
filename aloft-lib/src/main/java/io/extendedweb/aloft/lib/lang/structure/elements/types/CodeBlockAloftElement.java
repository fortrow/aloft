package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class CodeBlockAloftElement extends AloftElement {

    public CodeBlockAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyVariantProps("variant");
        applyStyle("root", CodeBlockAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object codeVal = var("code");
        if (codeVal != null && !String.valueOf(codeVal).isBlank()) {
            String[] lines = String.valueOf(codeVal).split("\\r?\\n");
            for (String line : lines) {
                HtmlElement pre = createElement("pre");
                applyStyle("line", CodeBlockAloftElement.class, pre, theme);
                HtmlElement code = createElement("code");
                applyStyle("code", CodeBlockAloftElement.class, code, theme);
                code.addChild(new Content(line));
                pre.addChild(code);
                root.addChild(pre);
            }
        }
        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        return root;
    }

    @Override
    protected String name() { return "__code_block__"; }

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
        props.put("code", T.string());
        props.put("language", T.string());
        props.put("variant", T.string());
        props.put("id", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }

}
