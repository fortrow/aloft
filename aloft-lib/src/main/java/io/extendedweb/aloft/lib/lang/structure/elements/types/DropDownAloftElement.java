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
import io.extendedweb.aloft.lib.lang.types.base.V;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class DropDownAloftElement extends AloftElement {

    public DropDownAloftElement() { super(); init(); }

    public void setPlaceholder(String placeholder) { this.vars.replace("placeholder", placeholder); }
    public void setLabel(String label) { this.vars.replace("label", label); }
    public void setHelpText(String helpText) { this.vars.replace("helpText", helpText); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        Object modeVal = var("mode");
        String mode = modeVal != null ? String.valueOf(modeVal).trim().toLowerCase() : "select";
        if ("menu".equals(mode)) {
            return createMenuDropdown(theme, mapper);
        }
        return createSelectDropdown(theme, mapper);
    }

    private HtmlElement createSelectDropdown(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("fieldset");
        applyStyle("root", DropDownAloftElement.class, root, theme);

        Object labelVal = var("label");
        if (labelVal != null && !String.valueOf(labelVal).isBlank()) {
            HtmlElement label = createElement("legend");
            label.addChild(new Content(String.valueOf(labelVal)));
            applyStyle("label", DropDownAloftElement.class, label, theme);
            root.addChild("label", label);
        }

        HtmlElement select = createElement("select");
        applyVariantProps("variant", "size");
        applyStyle("select", DropDownAloftElement.class, select, theme);

        Object idVal = var("id");
        if (idVal != null && !String.valueOf(idVal).isBlank()) {
            select.addAttribute("id", String.valueOf(idVal).trim(), true);
        }
        Object nameVal = var("name");
        if (nameVal != null && !String.valueOf(nameVal).isBlank()) {
            select.addAttribute("name", String.valueOf(nameVal).trim(), true);
        } else if (idVal != null && !String.valueOf(idVal).isBlank()) {
            select.addAttribute("name", String.valueOf(idVal).trim(), true);
        }
        if (flag("required")) {
            select.addAttribute("required", "required", true);
        }
        if (flag("disabled")) {
            select.addAttribute("disabled", "disabled", true);
        }
        Object onChangeVal = var("onChange");
        if (onChangeVal != null && !String.valueOf(onChangeVal).isBlank()) {
            select.addAttribute("data-aloft-change", String.valueOf(onChangeVal), true);
        }
        Object bindVal = var("bind");
        if (bindVal != null && !String.valueOf(bindVal).isBlank()) {
            select.addAttribute("data-aloft-model", String.valueOf(bindVal), true);
        }

        Object selectedVal = var("value");
        String selectedStr = selectedVal != null ? String.valueOf(selectedVal) : null;

        Object placeholderVal = var("placeholder");
        if (placeholderVal != null && !String.valueOf(placeholderVal).isBlank()) {
            HtmlElement placeholderOpt = createElement("option");
            placeholderOpt.addAttribute("value", "", true);
            placeholderOpt.addAttribute("disabled", "disabled", true);
            if (selectedStr == null || selectedStr.isEmpty()) {
                placeholderOpt.addAttribute("selected", "selected", true);
            }
            placeholderOpt.addChild(new Content(String.valueOf(placeholderVal)));
            select.addChild(placeholderOpt);
        }

        for (String[] opt : extractOptions(var("options"))) {
            HtmlElement optionEl = createElement("option");
            optionEl.addAttribute("value", opt[0], true);
            if (selectedStr != null && (selectedStr.equals(opt[0]) || selectedStr.equals(opt[1]))) {
                optionEl.addAttribute("selected", "selected", true);
            }
            optionEl.addChild(new Content(opt[1]));
            select.addChild(optionEl);
        }

        addAll(select, theme, mapper);
        root.addChild("select", select);

        Object helpVal = var("helpText") != null ? var("helpText") : var("help-text");
        if (helpVal != null && !String.valueOf(helpVal).isBlank()) {
            HtmlElement help = createElement("p");
            help.addChild(new Content(String.valueOf(helpVal)));
            applyStyle("help-text", DropDownAloftElement.class, help, theme);
            root.addChild("help-text", help);
        }

        applyListeners("select", root);
        return root;
    }

    private HtmlElement createMenuDropdown(AloftTheme theme, ElementMapper mapper) {
        HtmlElement root = createElement("div");
        applyVariantProps("variant", "align", "position");
        applyStyle("dropdown", DropDownAloftElement.class, root, theme);
        applyIdPropIfPresent(root);

        HtmlElement trigger = createElement("div");
        trigger.addAttribute("tabindex", "0", true);
        trigger.addAttribute("role", "button", true);
        applyStyle("trigger", DropDownAloftElement.class, trigger, theme);
        Object labelVal = var("label") != null ? var("label") : var("placeholder");
        trigger.addChild(new Content(labelVal != null ? String.valueOf(labelVal) : "Menu"));
        root.addChild("trigger", trigger);

        HtmlElement menu = createElement("ul");
        menu.addAttribute("tabindex", "0", true);
        applyStyle("menu", DropDownAloftElement.class, menu, theme);
        for (String[] opt : extractOptions(var("options"))) {
            HtmlElement li = createElement("li");
            HtmlElement a = createElement("a");
            a.addAttribute("data-value", opt[0], true);
            a.addChild(new Content(opt[1]));
            li.addChild(a);
            menu.addChild(li);
        }
        addAll(menu, theme, mapper);
        root.addChild("menu", menu);

        applyListeners("dropdown", root);
        return root;
    }

    private static List<String[]> extractOptions(Object raw) {
        List<String[]> result = new ArrayList<>();
        while (raw instanceof V v) raw = v.get();
        if (raw == null) return result;
        if (raw instanceof Collection<?> col) {
            for (Object item : col) {
                addOptionItem(result, item);
            }
        } else if (raw instanceof Object[] arr) {
            for (Object item : arr) {
                addOptionItem(result, item);
            }
        } else {
            String str = String.valueOf(raw).trim();
            if (!str.isEmpty()) {
                for (String part : str.split(",")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) addOptionItem(result, trimmed);
                }
            }
        }
        return result;
    }

    private static void addOptionItem(List<String[]> out, Object item) {
        while (item instanceof V v) item = v.get();
        if (item == null) return;
        String text = String.valueOf(item).trim();
        if (text.isEmpty()) return;
        int colon = text.indexOf(':');
        if (colon > 0 && colon < text.length() - 1) {
            out.add(new String[]{text.substring(0, colon).trim(), text.substring(colon + 1).trim()});
        } else {
            out.add(new String[]{text, text});
        }
    }

    @Override
    public AloftElementActions[] elementActions() {
        return new AloftElementActions[]{AloftElementActions.FOCUS, AloftElementActions.BLUR, AloftElementActions.SET_VALUE, AloftElementActions.CLEAR, AloftElementActions.ENABLE, AloftElementActions.DISABLE};
    }

    @Override
    public AloftElementListeners[] elementListeners() {
        return new AloftElementListeners[]{AloftElementListeners.ON_CHANGE, AloftElementListeners.ON_FOCUS, AloftElementListeners.ON_BLUR};
    }

    @Override protected String name() { return "__dropdown__"; }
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
        props.put("name", T.string());
        props.put("label", T.string());
        props.put("placeholder", T.string());
        props.put("options", T.dynamic());
        props.put("value", T.string());
        props.put("helpText", T.string());
        props.put("help-text", T.string());
        props.put("mode", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("align", T.string());
        props.put("position", T.string());
        props.put("required", T.bool());
        props.put("disabled", T.bool());
        props.put("bind", T.string());
        props.put("onChange", T.string());
        props.put("children", T.dynamic());
        return props;
    }
}
