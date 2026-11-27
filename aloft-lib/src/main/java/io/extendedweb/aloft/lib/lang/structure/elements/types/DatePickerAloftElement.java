package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Radix UI + WinUI 3 CalendarDatePicker / SwiftUI DatePicker composite with custom Radix calendar popover. */
public class DatePickerAloftElement extends AloftElement {
    private static final DateTimeFormatter DISPLAY_FMT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US);

    public DatePickerAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrap = createElement("div");
        String mode = var("mode") != null ? String.valueOf((Object) var("mode")).toLowerCase() : "date";
        boolean customCalendar = !"time".equals(mode) && !"datetime".equals(mode);

        applyStyle(customCalendar ? "popover-wrapper" : "wrapper", DatePickerAloftElement.class, wrap, theme);
        if (customCalendar) {
            wrap.addAttribute("data-aloft-datepicker", "true");
        }

        Object lbl = var("label");
        if (lbl != null && !String.valueOf(lbl).isBlank()) {
            HtmlElement l = createElement("label");
            applyStyle("label", DatePickerAloftElement.class, l, theme);
            l.addChild(new Content(String.valueOf(lbl)));
            wrap.addChild(l);
        }

        String rawVal = var("value") != null ? String.valueOf((Object) var("value")).trim() : "";

        if (!customCalendar) {
            HtmlElement inp = createElement("input");
            inp.addAttribute("type", "time".equals(mode) ? "time" : "datetime-local");
            if (!rawVal.isEmpty()) inp.addAttribute("value", rawVal);
            if (var("min") != null) inp.addAttribute("min", String.valueOf((Object) var("min")));
            if (var("max") != null) inp.addAttribute("max", String.valueOf((Object) var("max")));
            applyStyle("input", DatePickerAloftElement.class, inp, theme);
            applyIdPropIfPresent(inp);
            wrap.addChild(inp);
            return wrap;
        }

        HtmlElement hidden = createElement("input");
        hidden.addAttribute("type", "hidden");
        hidden.addAttribute("data-aloft-datepicker-value", "true");
        if (!rawVal.isEmpty()) hidden.addAttribute("value", rawVal);
        if (var("min") != null) hidden.addAttribute("min", String.valueOf((Object) var("min")));
        if (var("max") != null) hidden.addAttribute("max", String.valueOf((Object) var("max")));
        applyIdPropIfPresent(hidden);
        wrap.addChild(hidden);

        HtmlElement trigger = createElement("button");
        trigger.addAttribute("type", "button");
        trigger.addAttribute("data-aloft-action", "toggle-datepicker");
        trigger.addAttribute("aria-haspopup", "dialog");
        trigger.addAttribute("aria-expanded", "false");
        applyStyle("trigger", DatePickerAloftElement.class, trigger, theme);

        HtmlElement valueSpan = createElement("span");
        valueSpan.addAttribute("data-aloft-datepicker-label", "true");
        applyStyle(rawVal.isEmpty() ? "placeholder" : "value", DatePickerAloftElement.class, valueSpan, theme);
        valueSpan.addChild(new Content(formatDisplayDate(rawVal)));
        trigger.addChild(valueSpan);

        HtmlElement icon = createElement("svg");
        icon.addAttribute("viewBox", "0 0 16 16");
        icon.addAttribute("width", "16");
        icon.addAttribute("height", "16");
        icon.addAttribute("fill", "none");
        icon.addAttribute("stroke", "currentColor");
        icon.addAttribute("stroke-width", "1.5");
        icon.addAttribute("aria-hidden", "true");
        applyStyle("icon", DatePickerAloftElement.class, icon, theme);
        HtmlElement rect = createElement("rect");
        rect.addAttribute("x", "2"); rect.addAttribute("y", "3"); rect.addAttribute("width", "12"); rect.addAttribute("height", "11"); rect.addAttribute("rx", "2");
        HtmlElement l1 = createElement("line");
        l1.addAttribute("x1", "5"); l1.addAttribute("y1", "1.5"); l1.addAttribute("x2", "5"); l1.addAttribute("y2", "4");
        HtmlElement l2 = createElement("line");
        l2.addAttribute("x1", "11"); l2.addAttribute("y1", "1.5"); l2.addAttribute("x2", "11"); l2.addAttribute("y2", "4");
        HtmlElement l3 = createElement("line");
        l3.addAttribute("x1", "2"); l3.addAttribute("y1", "6.5"); l3.addAttribute("x2", "14"); l3.addAttribute("y2", "6.5");
        icon.addChild(rect); icon.addChild(l1); icon.addChild(l2); icon.addChild(l3);
        trigger.addChild(icon);
        wrap.addChild(trigger);

        HtmlElement panel = createElement("div");
        panel.addAttribute("role", "dialog");
        panel.addAttribute("aria-label", "Choose date");
        panel.addAttribute("data-aloft-datepicker-panel", "true");
        applyStyle("panel", DatePickerAloftElement.class, panel, theme);
        wrap.addChild(panel);
        return wrap;
    }

    private static String formatDisplayDate(String iso) {
        if (iso == null || iso.isBlank()) return "Select date...";
        try {
            return LocalDate.parse(iso).format(DISPLAY_FMT);
        } catch (Exception ignored) {
            return iso;
        }
    }

    @Override protected String name() { return "__date_picker__"; }
    @Override protected boolean acceptsIterator() { return false; }
    @Override protected boolean acceptsBuilder() { return false; }
    @Override protected boolean requiresBuilder() { return false; }
    @Override protected boolean isExtensible() { return false; }
    @Override protected boolean acceptsChild() { return false; }
    @Override protected void setupProperties(AloftObjectProperties vars) { }
    @Override public AloftObjectProperties getProperties() { return properties(); }

    public static AloftObjectProperties properties() {
        AloftObjectProperties p = new AloftObjectProperties();
        p.put("label", T.string()); p.put("value", T.string()); p.put("mode", T.string());
        p.put("min", T.string()); p.put("max", T.string()); p.put("onChange", T.string()); p.put("id", T.string());
        return p;
    }
}
