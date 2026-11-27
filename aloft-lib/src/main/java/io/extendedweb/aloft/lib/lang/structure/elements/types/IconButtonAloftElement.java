package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.colors.ColorUtils;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftIconPlacement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class IconButtonAloftElement extends AloftElement {

    public IconButtonAloftElement() { super(); init(); }

    public void setText(String text) { this.vars.replace("text", text); }

    public void setIcon(IconAloftElement icon, AloftIconPlacement placement) {
        this.vars.replace("icon", icon);
        this.vars.replace("placement", placement);
    }

    public void setColors(String primary, String hover, String border) {
        this.vars.replace("color", primary);
        this.vars.replace("hover-color", hover);
        this.vars.replace("active-color", hover);
        this.vars.replace("border-color", "solid 2px " + border);
    }

    public void setColors(String primary, String hover, String border, String active) {
        this.vars.replace("color", primary);
        this.vars.replace("hover-color", hover);
        this.vars.replace("active-color", active);
        this.vars.replace("border-color", "solid 2px " + border);
    }

    public void setRing(String color) {
        int[] ringColor = ColorUtils.hexToRgb(color);
        this.vars.replace("ring-color", "0 0 0 0.25rem rgba(" + ringColor[0] + ", " + ringColor[1] + ", " + ringColor[2] + ", 0.45)");
    }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        Object hrefVal = var("href");
        boolean isAnchor = hrefVal != null && !String.valueOf(hrefVal).isBlank();
        HtmlElement root = createElement(isAnchor ? "a" : "button");

        if (isAnchor) {
            root.addAttribute("href", String.valueOf(hrefVal), true);
            root.addAttribute("role", "button", true);
            Object targetVal = var("target");
            if (targetVal != null && !String.valueOf(targetVal).isBlank()) {
                root.addAttribute("target", String.valueOf(targetVal), true);
            }
        } else {
            Object typeVal = var("type");
            String btnType = (typeVal != null && !String.valueOf(typeVal).isBlank()) ? String.valueOf(typeVal) : "button";
            root.addAttribute("type", btnType, true);
        }

        applyVariantProps("variant", "size", "shape");
        if (flag("disabled")) {
            addSubclass("disabled");
            if (!isAnchor) root.addAttribute("disabled", "disabled", true);
        }
        applyStyle("button", IconButtonAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        Object ariaVal = var("ariaLabel") != null ? var("ariaLabel") : var("label");
        if (ariaVal != null && !String.valueOf(ariaVal).isBlank()) {
            String aria = String.valueOf(ariaVal);
            root.addAttribute("aria-label", aria, true);
            root.addAttribute("title", aria, true);
        }

        Object onClickVal = var("onClick");
        if (onClickVal != null && !String.valueOf(onClickVal).isBlank()) {
            root.addAttribute("data-aloft-click", String.valueOf(onClickVal), true);
        }

        Object iconVal = var("icon");
        if (iconVal instanceof AloftComponent iconComp) {
            HtmlElement rendered = iconComp.html(theme, mapper);
            if (rendered != null) root.addChild("icon", rendered);
        } else if (iconVal != null && !String.valueOf(iconVal).isBlank()) {
            HtmlElement span = createElement("span");
            span.addAttribute("aria-hidden", "true", true);
            span.addChild(new Content(String.valueOf(iconVal)));
            root.addChild("icon", span);
        }

        Object textVal = var("text");
        if (textVal != null && !String.valueOf(textVal).isBlank()) {
            HtmlElement span = createElement("span");
            span.addChild(new Content(String.valueOf(textVal)));
            root.addChild("text", span);
        }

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

    @Override protected String name() { return "__icon_button__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return true; }
    @Override protected boolean acceptsChild() { return true; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() { return properties(); }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("id", T.string());
        props.put("icon", T.dynamic());
        props.put("text", T.string());
        props.put("label", T.string());
        props.put("ariaLabel", T.string());
        props.put("href", T.string());
        props.put("target", T.string());
        props.put("type", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("shape", T.string());
        props.put("color", T.string());
        props.put("disabled", T.bool());
        props.put("onClick", T.string());
        props.put("child", T.child());
        return props;
    }
}
