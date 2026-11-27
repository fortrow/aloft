package io.extendedweb.aloft.lib.lang.structure.elements.types;

import io.extendedweb.aloft.lib.html.elements.HtmlElement;
import io.extendedweb.aloft.lib.html.elements.types.Content;
import io.extendedweb.aloft.lib.lang.base.ElementMapper;
import io.extendedweb.aloft.lib.lang.structure.AloftTheme;
import io.extendedweb.aloft.lib.lang.structure.components.AloftComponent;
import io.extendedweb.aloft.lib.lang.structure.components.AloftObjectProperties;
import io.extendedweb.aloft.lib.lang.structure.elements.base.AloftElement;
import io.extendedweb.aloft.lib.lang.types.base.T;
import io.extendedweb.aloft.lib.lang.types.base.V;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public class TableAloftElement extends AloftElement {

    public TableAloftElement() { super(); init(); }

    @Override
    public HtmlElement create(AloftTheme theme, ElementMapper mapper) {
        HtmlElement wrapper = createElement("div");
        applyStyle("wrapper", TableAloftElement.class, wrapper, theme);
        applyIdPropIfPresent(wrapper);

        HtmlElement table = createElement("table");
        applyVariantProps("variant", "size");
        applyStyle("table", TableAloftElement.class, table, theme);

        Object captionVal = var("caption");
        if (captionVal != null && !String.valueOf(captionVal).isBlank()) {
            HtmlElement caption = createElement("caption");
            caption.addChild(new Content(String.valueOf(captionVal)));
            table.addChild("caption", caption);
        }

        List<Object> headers = unwrapList(var("headers"));
        if (!headers.isEmpty()) {
            HtmlElement thead = createElement("thead");
            applyStyle("head", TableAloftElement.class, thead, theme);
            HtmlElement tr = createElement("tr");
            for (Object h : headers) {
                HtmlElement th = createElement("th");
                appendCellContent(th, h, theme, mapper);
                tr.addChild(th);
            }
            thead.addChild(tr);
            table.addChild("head", thead);
        }

        HtmlElement tbody = createElement("tbody");
        List<Object> rows = unwrapList(var("rows"));
        for (Object rowObj : rows) {
            HtmlElement tr = createElement("tr");
            applyStyle("row", TableAloftElement.class, tr, theme);
            List<Object> cells = unwrapRow(rowObj);
            for (Object cellVal : cells) {
                HtmlElement td = createElement("td");
                applyStyle("cell", TableAloftElement.class, td, theme);
                appendCellContent(td, cellVal, theme, mapper);
                tr.addChild(td);
            }
            tbody.addChild(tr);
        }

        for (AloftComponent child : children) {
            HtmlElement rendered = child.html(theme, mapper);
            if (rendered != null) tbody.addChild(rendered);
        }

        table.addChild("body", tbody);
        wrapper.addChild("table", table);
        return wrapper;
    }

    private static void appendCellContent(HtmlElement cell, Object value, AloftTheme theme, ElementMapper mapper) {
        while (value instanceof V v) value = v.get();
        if (value instanceof AloftComponent comp) {
            HtmlElement rendered = comp.html(theme, mapper);
            if (rendered != null) cell.addChild(rendered);
        } else if (value != null) {
            cell.addChild(new Content(String.valueOf(value)));
        }
    }

    private static List<Object> unwrapList(Object raw) {
        List<Object> out = new ArrayList<>();
        while (raw instanceof V v) raw = v.get();
        if (raw == null) return out;
        if (raw instanceof Collection<?> col) {
            for (Object item : col) {
                while (item instanceof V v) item = v.get();
                out.add(item);
            }
        } else if (raw instanceof Object[] arr) {
            for (Object item : arr) {
                while (item instanceof V v) item = v.get();
                out.add(item);
            }
        } else {
            String s = String.valueOf(raw).trim();
            if (!s.isEmpty()) {
                for (String part : s.split(",")) {
                    String trimmed = part.trim();
                    if (!trimmed.isEmpty()) out.add(trimmed);
                }
            }
        }
        return out;
    }

    private static List<Object> unwrapRow(Object rowObj) {
        while (rowObj instanceof V v) rowObj = v.get();
        if (rowObj instanceof Collection<?> || rowObj instanceof Object[]) {
            return unwrapList(rowObj);
        }
        List<Object> cells = new ArrayList<>();
        if (rowObj == null) return cells;
        String s = String.valueOf(rowObj).trim();
        if (s.contains("|")) {
            for (String p : s.split("\\|")) cells.add(p.trim());
        } else if (s.contains(",")) {
            for (String p : s.split(",")) cells.add(p.trim());
        } else {
            cells.add(s);
        }
        return cells;
    }

    @Override protected String name() { return "__table__"; }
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
        props.put("headers", T.dynamic());
        props.put("rows", T.dynamic());
        props.put("caption", T.string());
        props.put("variant", T.string());
        props.put("size", T.string());
        props.put("children", T.dynamic());
        return props;
    }
}
