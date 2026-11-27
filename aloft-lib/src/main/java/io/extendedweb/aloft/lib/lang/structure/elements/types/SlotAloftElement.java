package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/**
 * Structural placeholder element used inside {@code component X is layout { ... }}
 * to mark where a {@code ::page}'s {@code child} content should be injected when wrapped.
 */
public class SlotAloftElement extends AloftElement {

    public static final String SLOT_ATTR = "data-aloft-slot";

    public SlotAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        Object nameVal = var("name");
        String slotName = (nameVal != null && !String.valueOf(nameVal).isBlank())
                ? String.valueOf(nameVal).trim()
                : "content";
        root.addAttribute(SLOT_ATTR, slotName, true);
        applyIdPropIfPresent(root);
        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        return root;
    }

    @Override protected String name() { return "__slot__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() { return properties(); }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("id", T.string());
        props.put("name", T.string());
        props.put("child", T.child());
        props.put("children", T.dynamic());
        return props;
    }
}
