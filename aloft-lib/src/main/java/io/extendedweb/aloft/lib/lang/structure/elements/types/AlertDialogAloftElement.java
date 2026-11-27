package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/** Radix AlertDialog / WinUI 3 destructive ContentDialog confirmation modal composite. */
public class AlertDialogAloftElement extends AloftElement {
    public AlertDialogAloftElement() { super(); init(); }
    @Override public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement backdrop = createElement("div");
        backdrop.addAttribute("role", "alertdialog"); backdrop.addAttribute("aria-modal", "true");
        boolean open = var("open") instanceof Boolean b && b;
        if (!open) addSubclass("closed");
        applyStyle("backdrop", AlertDialogAloftElement.class, backdrop, theme);
        applyIdPropIfPresent(backdrop);

        HtmlElement box = createElement("div");
        applyStyle("root", AlertDialogAloftElement.class, box, theme);
        Object title = var("title");
        if (title != null && !String.valueOf(title).isBlank()) {
            HtmlElement h = createElement("h3"); applyStyle("title", AlertDialogAloftElement.class, h, theme);
            h.addChild(new Content(String.valueOf(title))); box.addChild(h);
        }
        Object text = var("text");
        if (text != null && !String.valueOf(text).isBlank()) {
            HtmlElement p = createElement("p"); applyStyle("text", AlertDialogAloftElement.class, p, theme);
            p.addChild(new Content(String.valueOf(text))); box.addChild(p);
        }
        HtmlElement actions = createElement("div");
        applyStyle("actions", AlertDialogAloftElement.class, actions, theme);

        HtmlElement cancel = createElement("button");
        cancel.addAttribute("type", "button"); cancel.addAttribute("data-aloft-action", "close-overlay");
        applyStyle("cancel", AlertDialogAloftElement.class, cancel, theme);
        cancel.addChild(new Content(var("cancelText") != null ? String.valueOf((Object) var("cancelText")) : "Cancel"));

        boolean destructive = var("destructive") instanceof Boolean b && b;
        HtmlElement confirm = createElement("button");
        confirm.addAttribute("type", "button");
        applyStyle(destructive ? "confirm-destructive" : "confirm", AlertDialogAloftElement.class, confirm, theme);
        confirm.addChild(new Content(var("confirmText") != null ? String.valueOf((Object) var("confirmText")) : "Confirm"));

        actions.addChild(cancel); actions.addChild(confirm);
        box.addChild(actions);
        backdrop.addChild(box);
        return backdrop;
    }
    @Override protected String name() { return "__alert_dialog__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }
    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("title", T.string()); p.put("text", T.string()); p.put("confirmText", T.string());
        p.put("cancelText", T.string()); p.put("destructive", T.bool()); p.put("open", T.bool());
        p.put("onConfirm", T.string()); p.put("id", T.string());
        return p;
    }
}
