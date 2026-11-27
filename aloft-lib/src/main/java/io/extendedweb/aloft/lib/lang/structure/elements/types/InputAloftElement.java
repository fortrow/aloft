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

public class InputAloftElement extends AloftElement {

    public InputAloftElement() { super(); init(); }

    public void setPlaceholder(String placeholder) { this.vars.replace("placeholder", placeholder); }
    public void setLabel(String label) { this.vars.replace("label", label); }
    public void setHelpText(String helpText) { this.vars.replace("helpText", helpText); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("fieldset");
        applyStyle("root", InputAloftElement.class, root, theme);

        Object labelVal = var("label");
        if (labelVal != null && !String.valueOf(labelVal).isBlank()) {
            HtmlElement label = createElement("legend");
            label.addChild(new Content(String.valueOf(labelVal)));
            applyStyle("label", InputAloftElement.class, label, theme);
            root.addChild("label", label);
        }

        Object typeVal = var("type");
        String inputType = typeVal != null ? String.valueOf(typeVal).trim().toLowerCase() : "text";
        String styleKey = "password".equals(inputType) ? "password-input" : "text-input";

        HtmlElement input = createElement("input");
        applyVariantProps("variant", "size");
        applyStyle(styleKey, InputAloftElement.class, input, theme);
        input.addAttribute("type", inputType, true);

        Object idVal = var("id");
        if (idVal != null && !String.valueOf(idVal).isBlank()) {
            input.addAttribute("id", String.valueOf(idVal), true);
        }
        Object nameVal = var("name");
        if (nameVal != null && !String.valueOf(nameVal).isBlank()) {
            input.addAttribute("name", String.valueOf(nameVal), true);
        } else if (idVal != null && !String.valueOf(idVal).isBlank()) {
            input.addAttribute("name", String.valueOf(idVal), true);
        }
        Object placeholderVal = var("placeholder");
        if (placeholderVal != null) {
            input.addAttribute("placeholder", String.valueOf(placeholderVal), true);
        }
        Object valueVal = var("value");
        if (valueVal != null) {
            input.addAttribute("value", String.valueOf(valueVal), true);
        }
        Object autocompleteVal = var("autocomplete");
        if (autocompleteVal != null && !String.valueOf(autocompleteVal).isBlank()) {
            input.addAttribute("autocomplete", String.valueOf(autocompleteVal), true);
        }
        if (flag("required")) {
            input.addAttribute("required", "required", true);
        }
        if (flag("disabled")) {
            input.addAttribute("disabled", "disabled", true);
        }
        Object onInputVal = var("onInput");
        if (onInputVal != null && !String.valueOf(onInputVal).isBlank()) {
            input.addAttribute("data-aloft-input", String.valueOf(onInputVal), true);
        }
        Object onChangeVal = var("onChange");
        if (onChangeVal != null && !String.valueOf(onChangeVal).isBlank()) {
            input.addAttribute("data-aloft-change", String.valueOf(onChangeVal), true);
        }
        Object bindVal = var("bind");
        if (bindVal != null && !String.valueOf(bindVal).isBlank()) {
            input.addAttribute("data-aloft-model", String.valueOf(bindVal), true);
        }

        root.addChild("input", input);

        Object helpVal = var("helpText") != null ? var("helpText") : var("help-text");
        if (helpVal != null && !String.valueOf(helpVal).isBlank()) {
            HtmlElement help = createElement("p");
            help.addChild(new Content(String.valueOf(helpVal)));
            applyStyle("help-text", InputAloftElement.class, help, theme);
            root.addChild("help-text", help);
        }

        applyListeners("input", root);
        return root;
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.FOCUS, AloftElementActions.BLUR, AloftElementActions.CLEAR, AloftElementActions.ENABLE, AloftElementActions.DISABLE};
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[]{AloftElementListeners.ON_INPUT, AloftElementListeners.ON_CHANGE, AloftElementListeners.ON_FOCUS, AloftElementListeners.ON_BLUR};
    }

    @Override protected String name() { return "__input__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return true; }
    @Override protected boolean acceptsChild() { return false; }

    @Override
    protected void setupProperties(AloftObjectProperties vars) { }

    @Override
    public AloftObjectProperties getProperties() {
        return properties();
    }

    public static AloftObjectProperties properties() {
        AloftObjectProperties props = new AloftObjectProperties();
        props.put("id", T.string());
        props.put("name", T.string());
        props.put("type", T.string());
        props.put("label", T.string());
        props.put("placeholder", T.string());
        props.put("value", T.string());
        props.put("helpText", T.string());
        props.put("help-text", T.string());
        props.put("autocomplete", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("required", T.bool());
        props.put("disabled", T.bool());
        props.put("bind", T.string());
        props.put("onInput", T.string());
        props.put("onChange", T.string());
        return props;
    }
}
