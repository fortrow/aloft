package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class ProgressIndicatorAloftElement extends AloftElement {

    public ProgressIndicatorAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("progress");
        applyVariantProps("variant");
        applyStyle("root", ProgressIndicatorAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object maxVal = var("max");
        String maxStr = (maxVal != null && !String.valueOf(maxVal).isBlank()) ? String.valueOf(maxVal) : "100";
        root.addAttribute("max", maxStr, true);

        if (!flag("indeterminate")) {
            Object valueVal = var("value");
            if (valueVal != null && !String.valueOf(valueVal).isBlank()) {
                root.addAttribute("value", String.valueOf(valueVal), true);
            }
        }

        Object labelVal = var("label");
        if (labelVal != null && !String.valueOf(labelVal).isBlank()) {
            root.addAttribute("aria-label", String.valueOf(labelVal), true);
        }

        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.SET_VALUE, AloftElementActions.SHOW, AloftElementActions.HIDE};
    }

    @Override protected String name() { return "__progress_indicator__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() { return properties(); }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("id", T.string());
        props.put("value", T.dynamic());
        props.put("max", T.dynamic());
        props.put("label", T.string());
        props.put("variant", T.string());
        props.put("indeterminate", T.bool());
        return props;
    }
}
