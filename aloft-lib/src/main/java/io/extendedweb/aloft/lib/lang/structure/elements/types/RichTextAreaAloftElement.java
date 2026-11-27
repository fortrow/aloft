package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

/** OS-style RichTextArea (WinUI RichEditBox + macOS/Web formatted editor) with interactive formatting toolbar. */
public class RichTextAreaAloftElement extends AloftElement {
    public RichTextAreaAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        applyStyle("wrapper", RichTextAreaAloftElement.class, wrap, theme);

        Object lbl = var("label");
        if (lbl != null && !String.valueOf(lbl).isBlank()) {
            HtmlElement label = createElement("label");
            applyStyle("label", RichTextAreaAloftElement.class, label, theme);
            label.addChild(new Content(String.valueOf(lbl)));
            wrap.addChild(label);
        }

        HtmlElement box = createElement("div");
        applyVariantProps("variant");
        applyStyle("root", RichTextAreaAloftElement.class, box, theme);
        applyIdPropIfPresent(box);

        HtmlElement toolbar = createElement("div");
        toolbar.addAttribute("role", "toolbar");
        toolbar.addAttribute("aria-label", "Text formatting");
        applyStyle("toolbar", RichTextAreaAloftElement.class, toolbar, theme);
        addCmdBtn(toolbar, "B", "bold", "Bold", theme);
        addCmdBtn(toolbar, "I", "italic", "Italic", theme);
        addCmdBtn(toolbar, "U", "underline", "Underline", theme);
        addCmdBtn(toolbar, "</>", "code", "Inline code", theme);
        addCmdBtn(toolbar, "• List", "insertUnorderedList", "Bulleted list", theme);
        addCmdBtn(toolbar, "Clear", "removeFormat", "Clear formatting", theme);
        box.addChild(toolbar);

        HtmlElement editor = createElement("div");
        editor.addAttribute("contenteditable", "true");
        editor.addAttribute("role", "textbox");
        editor.addAttribute("aria-multiline", "true");
        editor.addAttribute("data-aloft-richtext-editor", "true");
        Object ph = var("placeholder");
        if (ph != null && !String.valueOf(ph).isBlank()) {
            editor.addAttribute("data-placeholder", String.valueOf(ph));
        }
        applyStyle("editor", RichTextAreaAloftElement.class, editor, theme);
        Object val = var("value");
        if (val != null && !String.valueOf(val).isBlank()) {
            editor.addChild(new Content(String.valueOf(val)));
        }
        box.addChild(editor);
        wrap.addChild(box);

        Object help = var("helpText");
        if (help != null && !String.valueOf(help).isBlank()) {
            HtmlElement p = createElement("p");
            applyStyle("help", RichTextAreaAloftElement.class, p, theme);
            p.addChild(new Content(String.valueOf(help)));
            wrap.addChild(p);
        }
        return wrap;
    }

    private void addCmdBtn(HtmlElement toolbar, String label, String cmd, String title, AloftTheme theme) {
        HtmlElement btn = createElement("button");
        btn.addAttribute("type", "button");
        btn.addAttribute("title", title);
        btn.addAttribute("data-aloft-richtext-cmd", cmd);
        applyStyle("btn", RichTextAreaAloftElement.class, btn, theme);
        btn.addChild(new Content(label));
        toolbar.addChild(btn);
    }

    @Override protected String name() { return "__rich_text_area__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }

    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string());
        p.put("placeholder", T.string());
        p.put("value", T.string());
        p.put("helpText", T.string());
        p.put("variant", T.string());
        p.put("onInput", T.string());
        p.put("id", T.string());
        return p;
    }
}
