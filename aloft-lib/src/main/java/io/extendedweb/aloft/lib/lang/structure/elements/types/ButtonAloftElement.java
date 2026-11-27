package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.colors.ColorUtils;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftIconPlacement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class ButtonAloftElement extends AloftElement {

    public enum Size {
        LG,
        MD,
        SM
    }

    public ButtonAloftElement() { super(); init(); }

    public ButtonAloftElement(Size size) { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        Object hrefVal = var("href");
        boolean isAnchor = hrefVal != null && !String.valueOf(hrefVal).isBlank();
        HtmlElement root = createElement(isAnchor ? "a" : "button");
        if (isAnchor) {
            root.addAttribute("href", String.valueOf(hrefVal));
            Object targetVal = var("target");
            if (targetVal != null && !String.valueOf(targetVal).isBlank()) {
                root.addAttribute("target", String.valueOf(targetVal));
            }
        }
        applyVariantProps("variant", "size", "shape");
        if (flag("fullWidth") || flag("block")) {
            addSubclass("block");
        }
        if (flag("disabled")) {
            addSubclass("disabled");
            if (!isAnchor) root.addAttribute("disabled", "disabled");
        }
        applyStyle("button", ButtonAloftElement.class, root, theme);
        if (isAnchor) {
            // Anchors do not use type="button"
            root.addAttribute("role", "button");
        } else {
            Object typeVal = var("type");
            root.addAttribute("type", typeVal != null && !String.valueOf(typeVal).isBlank() ? String.valueOf(typeVal) : "button", true);
        }
        Object onClickVal = var("onClick");
        if (onClickVal != null && !String.valueOf(onClickVal).isBlank()) {
            root.addAttribute("data-aloft-click", String.valueOf(onClickVal), true);
        }
        Object textVal = var("text");
        if (textVal != null) {
            root.addChild(new Content(String.valueOf(textVal)));
        }
        applyIdPropIfPresent(root);
        addChildPropIfPresent(root, "child", theme, mapper);
        addAll(root, theme, mapper);
        applyListeners("button", root);
        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.CLICK, AloftElementActions.FOCUS, AloftElementActions.BLUR, AloftElementActions.ENABLE, AloftElementActions.DISABLE};
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[]{AloftElementListeners.ON_CLICK, AloftElementListeners.ON_FOCUS, AloftElementListeners.ON_BLUR};
    }

    public void setText(String text) { this.vars.replace("text", text); }

    public void setIcon(IconAloftElement icon, AloftIconPlacement placement) {
        this.vars.replace("icon", icon);
        this.vars.replace("placement", placement);
    }

    public void setColors(String primary, String hover, String border) {
        this.vars.replace("color", primary);
        this.vars.replace("hover-color", hover);
        this.vars.replace("active-color", hover);
        this.vars.replace("pulse-shadow", "0 0 10px 20px " + primary);
        this.vars.replace("pulse-shadow-active", "0 0 0 0 " + primary);
        this.vars.replace("border-color", "solid 2px " + border);
    }

    public void setColors(String primary, String hover, String border, String active) {
        this.vars.replace("color", primary);
        this.vars.replace("hover-color", hover);
        this.vars.replace("active-color", active);
        this.vars.replace("pulse-color", primary);
        this.vars.replace("border-color", "solid 2px " + border);
    }

    public void setRing(String color) {
        int[] ringColor = ColorUtils.hexToRgb(color);
        this.vars.replace("ring-color", "0 0 0 0.25rem rgba(" + ringColor[0] + ", " + ringColor[1] + ", " + ringColor[2] + ", 0.45)");
    }

    @Override
    protected String name() { return "__button__"; }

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
    protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() {
        return properties();
    }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("text", T.string(), true);
        props.put("href", T.string());
        props.put("target", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("shape", T.string());
        props.put("disabled", T.bool());
        props.put("fullWidth", T.bool());
        props.put("block", T.bool());
        props.put("type", T.string());
        props.put("onClick", T.string());
        props.put("color", T.string());
        props.put("icon", T.dynamic());
        props.put("id", T.string());
        props.put("child", T.child());
        return props;
    }
}
