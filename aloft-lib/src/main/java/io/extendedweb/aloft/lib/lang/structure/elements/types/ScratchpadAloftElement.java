package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.AloftElementActions;
import io.extendedweb.aloft.lib.AloftElementListeners;
import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

public class ScratchpadAloftElement extends AloftElement {

    public ScratchpadAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyStyle("root", ScratchpadAloftElement.class, root, theme);
        applyIdPropIfPresent(root);
        root.addAttribute("data-aloft-scratchpad", "true", true);

        Object titleVal = var("title");
        if (titleVal != null && !String.valueOf(titleVal).isBlank()) {
            HtmlElement toolbar = createElement("div");
            applyStyle("toolbar", ScratchpadAloftElement.class, toolbar, theme);
            HtmlElement titleSpan = createElement("span");
            titleSpan.addChild(new Content(String.valueOf(titleVal)));
            toolbar.addChild(titleSpan);
            root.addChild("toolbar", toolbar);
        }

        HtmlElement canvas = createElement("canvas");
        applyStyle("canvas", ScratchpadAloftElement.class, canvas, theme);

        Object widthVal = var("width");
        canvas.addAttribute("width", (widthVal != null && !String.valueOf(widthVal).isBlank()) ? String.valueOf(widthVal) : "400", true);
        Object heightVal = var("height");
        canvas.addAttribute("height", (heightVal != null && !String.valueOf(heightVal).isBlank()) ? String.valueOf(heightVal) : "200", true);

        Object strokeColorVal = var("strokeColor");
        if (strokeColorVal != null && !String.valueOf(strokeColorVal).isBlank()) {
            canvas.addAttribute("data-stroke-color", String.valueOf(strokeColorVal), true);
        }
        Object strokeWidthVal = var("strokeWidth");
        if (strokeWidthVal != null && !String.valueOf(strokeWidthVal).isBlank()) {
            canvas.addAttribute("data-stroke-width", String.valueOf(strokeWidthVal), true);
        }
        Object bgVal = var("backgroundColor");
        if (bgVal != null && !String.valueOf(bgVal).isBlank()) {
            canvas.addStyle("background-color", String.valueOf(bgVal));
        }
        if (flag("disabled")) {
            canvas.addAttribute("data-disabled", "true", true);
        }
        Object onChangeVal = var("onChange");
        if (onChangeVal != null && !String.valueOf(onChangeVal).isBlank()) {
            canvas.addAttribute("data-aloft-change", String.valueOf(onChangeVal), true);
        }

        root.addChild("canvas", canvas);
        applyListeners("canvas", root);
        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.CLEAR, AloftElementActions.ENABLE, AloftElementActions.DISABLE};
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[]{AloftElementListeners.ON_CHANGE, AloftElementListeners.ON_CLICK};
    }

    @Override protected String name() { return "__scratchpad__"; }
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
        props.put("title", T.string());
        props.put("width", T.dynamic());
        props.put("height", T.dynamic());
        props.put("strokeColor", T.string());
        props.put("strokeWidth", T.dynamic());
        props.put("backgroundColor", T.string());
        props.put("disabled", T.bool());
        props.put("onChange", T.string());
        return props;
    }
}
